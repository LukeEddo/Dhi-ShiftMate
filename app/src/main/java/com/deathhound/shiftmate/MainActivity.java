package com.deathhound.shiftmate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ScrollView;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String PREFS = "shiftmate_state";
    private static final String KEY_SHIFT_START = "shift_start";
    private static final String KEY_BREAK_START = "break_start";
    private static final String KEY_ACTIVE_BREAK_PAID = "active_break_paid";
    private static final String KEY_UNPAID_BREAK = "unpaid_break_millis";
    private static final String KEY_BREAK_PAID = "break_paid";
    private static final String KEY_BREAK_POLICY_SET = "break_policy_set";
    private static final String KEY_BREAKS = "break_periods";
    private static final String KEY_BASE_CENTS = "base_rate_cents";
    private static final String KEY_PERIOD_ANCHOR = "period_anchor";
    private static final String KEY_PERIOD_DAYS = "period_days";
    private static final String KEY_PAY_MODE = "pay_mode";
    private static final String KEY_ROSTER_DATE = "roster_date";
    private static final String KEY_ROSTER_SITE = "roster_site";
    private static final String KEY_ROSTER_START = "roster_start";
    private static final String KEY_ROSTER_FINISH = "roster_finish";
    private static final String KEY_ROSTER_REST = "roster_rest";
    private static final String KEY_ROSTER_UPDATE = "roster_update";
    private static final String KEY_EMPLOYER = "employer";
    private static final String KEY_ROLE = "role";
    private static final String KEY_PAY_FREQUENCY = "pay_frequency";
    private static final String KEY_PAYDAY_DAY = "payday_day";
    private static final String KEY_OVERTIME_CENTS = "overtime_cents";
    private static final String KEY_DOUBLE_CENTS = "double_cents";
    private static final String KEY_SATURDAY_CENTS = "saturday_cents";
    private static final String KEY_SUNDAY_CENTS = "sunday_cents";
    private static final String KEY_HOLIDAY_CENTS = "holiday_cents";
    private static final String KEY_STANDARD_HOURS = "standard_hours";
    private static final String KEY_DEFAULT_BREAK_MINUTES = "default_break_minutes";
    private static final String KEY_OT_AFTER = "ot_after";
    private static final String KEY_OT_DAILY = "ot_daily"; // Retained for legacy settings.
    private static final String KEY_DOUBLE_AFTER_OT = "double_after_ot_hours";
    private static final String KEY_OT_WEEKLY = "ot_weekly";
    private static final String KEY_SHOW_GROSS = "show_gross";
    private static final String KEY_SHOW_WAGE_PER_SHIFT = "show_wage_per_shift";
    private static final String KEY_ACTUAL_GROSS = "actual_gross";
    private static final String KEY_ACTUAL_NET = "actual_net";
    private static final String KEY_TAX_PERCENT = "estimated_tax_percent";
    private static final String KEY_ROSTER_WEEK_OFFSET = "roster_week_offset";

    private static final int WIDTH = 941;
    private static final int HEIGHT = 1672;
    private static final int SCREEN_HOME = 0;
    private static final int SCREEN_ROSTER = 1;
    private static final int SCREEN_HOURS = 2;
    private static final int SCREEN_PAY = 3;
    private static final int SCREEN_SETUP = 4;
    private static final int WHITE = Color.WHITE;
    private static final int ORANGE = Color.rgb(255, 139, 0);
    private static final int GREEN = Color.rgb(0, 205, 60);
    private static final int GOLD = Color.rgb(255, 190, 0);
    private static final int GREY = Color.rgb(145, 145, 145);
    private static final int MUTED = Color.rgb(205, 210, 220);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<BreakPeriod> breakPeriods = new ArrayList<>();
    private ShiftStore store;
    private HomeCanvas home;
    private long shiftStart;
    private long breakStart;
    private long unpaidBreakMillis;
    private boolean breaksPaid;
    private boolean activeBreakPaid;
    private boolean breakPolicySet;
    private boolean rosterRestDay;
    private long lastActionAt;
    private int screen = SCREEN_HOME;
    private int periodOffset;
    private int rosterWeekOffset;
    private String rosterDate = "";
    private String rosterSite = "";
    private String rosterStart = "";
    private String rosterFinish = "";
    private String rosterUpdate = "";

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (home != null) {
                home.invalidate();
            }
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        store = new ShiftStore(this);
        loadState();
        home = new HomeCanvas(this);
        setContentView(home);
        warnIfForgottenClockOff();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        saveState();
        super.onPause();
    }

    private void onScreenTap(float x, float y) {
        if (y >= 1370 && y <= 1555) {
            if (x < 190) {
                switchScreen(SCREEN_HOME);
            } else if (x < 382) {
                switchScreen(SCREEN_ROSTER);
            } else if (x < 580) {
                switchScreen(SCREEN_HOURS);
            } else if (x < 770) {
                switchScreen(SCREEN_PAY);
            } else {
                switchScreen(SCREEN_SETUP);
            }
            return;
        }

        switch (screen) {
            case SCREEN_HOME:
                if (y >= 710 && y <= 850) {
                    if (x < 325) {
                        startShift();
                    } else if (x < 625 && shiftStart != 0) {
                        toggleBreak();
                    } else if (x >= 630 && shiftStart != 0) {
                        confirmClockOut();
                    }
                } else if (y >= 285 && y <= 425) {
                    showRosterEditor(LocalDate.now());
                }
                break;
            case SCREEN_ROSTER:
                if (y >= 400 && y <= 490) {
                    if (x < 165) {
                        rosterWeekOffset--;
                        home.invalidate();
                    } else if (x > 805) {
                        rosterWeekOffset++;
                        home.invalidate();
                    }
                } else if (y >= 535 && y <= 955) {
                    int day = Math.max(0, Math.min(6, (int) ((y - 538) / 60)));
                    showRosterEditor(rosterWeekStart().plusDays(day));
                } else if (y >= 1005 && y <= 1118) {
                    if (x < WIDTH / 2f) {
                        showRosterImportInfo();
                    } else {
                        showRosterEditor(rosterWeekStart().plusDays(6));
                    }
                }
                break;
            case SCREEN_HOURS:
                if (y >= 318 && y <= 410) {
                    if (x < 165) {
                        periodOffset--;
                        home.invalidate();
                    } else if (x > 805) {
                        periodOffset++;
                        home.invalidate();
                    }
                } else if (y >= 875 && y <= 1165) {
                    int row = Math.max(0, Math.min(5, (int) ((y - 878) / 48)));
                    openShiftAtRow(row);
                } else if (y >= 1180 && y <= 1295) {
                    if (x < WIDTH / 2f) {
                        showShiftHistory();
                    } else {
                        showManualShiftEntry();
                    }
                } else if (y >= 1295 && y <= 1395) {
                    showShiftHistory();
                }
                break;
            case SCREEN_PAY:
                if (y >= 315 && y <= 410) {
                    if (x < 165) {
                        periodOffset--;
                        home.invalidate();
                    } else if (x > 805) {
                        periodOffset++;
                        home.invalidate();
                    }
                } else if (y >= 1240 && y <= 1365) {
                    if (x < WIDTH / 2f) {
                        showPayslipEntry();
                    } else {
                        switchScreen(SCREEN_SETUP);
                    }
                } else if (y >= 700 && y <= 795 && x >= 10 && x < WIDTH / 2f) {
                    editTaxRate();
                } else if (y >= 420 && y <= 790) {
                    switchScreen(SCREEN_SETUP);
                }
                break;
            case SCREEN_SETUP:
                handleSetupTap(x, y);
                break;
            default:
                break;
        }
    }

    private void switchScreen(int target) {
        screen = target;
        home.invalidate();
        if (target == SCREEN_ROSTER) {
            rosterWeekOffset = getPreferences().getInt(KEY_ROSTER_WEEK_OFFSET, 0);
        }
    }

    private boolean acceptTap() {
        long now = SystemClock.elapsedRealtime();
        if (now - lastActionAt < 500) {
            return false;
        }
        lastActionAt = now;
        return true;
    }

    private void startShift() {
        if (!acceptTap() || shiftStart != 0) {
            return;
        }
        shiftStart = System.currentTimeMillis();
        unpaidBreakMillis = 0;
        breakStart = 0;
        breakPeriods.clear();
        saveState();
        home.invalidate();
        home.announceForAccessibility("Shift started");
    }

    private void toggleBreak() {
        if (!acceptTap()) {
            return;
        }
        if (shiftStart == 0) {
            toast("Start a shift before taking a break.");
            return;
        }
        if (!breakPolicySet) {
            chooseBreakPolicy(true);
            return;
        }
        toggleBreakState();
    }

    private void chooseBreakPolicy(boolean beginBreakAfterChoice) {
        showDhiDialog(dhiDialog("Break pay rule")
                .setMessage("Are breaks paid or unpaid? Set this now or later in SETUP.")
                .setPositiveButton("PAID", (dialog, which) -> {
                    setBreakPolicy(true);
                    if (beginBreakAfterChoice) {
                        toggleBreakState();
                    }
                })
                .setNegativeButton("UNPAID", (dialog, which) -> {
                    setBreakPolicy(false);
                    if (beginBreakAfterChoice) {
                        toggleBreakState();
                    }
                })
                .setNeutralButton("NOT YET", null)
                .create());
    }

    private void setBreakPolicy(boolean paid) {
        breaksPaid = paid;
        breakPolicySet = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_BREAK_PAID, paid)
                .putBoolean(KEY_BREAK_POLICY_SET, true)
                .apply();
    }

    private void toggleBreakState() {
        long now = System.currentTimeMillis();
        if (breakStart == 0) {
            breakStart = now;
            activeBreakPaid = breaksPaid;
        } else {
            closeCurrentBreak(now);
        }
        saveState();
        home.invalidate();
        home.announceForAccessibility(breakStart == 0 ? "Break ended" : "Break started");
    }

    private void closeCurrentBreak(long end) {
        if (breakStart == 0) {
            return;
        }
        BreakPeriod period = new BreakPeriod(breakStart, end, activeBreakPaid);
        breakPeriods.add(period);
        if (!period.paid) {
            unpaidBreakMillis += Math.max(0, end - period.start);
        }
        breakStart = 0;
        activeBreakPaid = false;
    }

    private void confirmClockOut() {
        if (shiftStart == 0 || !acceptTap()) {
            return;
        }
        AlertDialog dialog = showDhiDialog(dhiDialog("End shift?")
                .setMessage("Clock off and save this shift?")
                .setPositiveButton("YES", (ignored, which) -> endShift())
                .setNegativeButton("NOT YET", null)
                .create());
    }

    private void endShift() {
        if (shiftStart == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (breakStart != 0) {
            closeCurrentBreak(now);
        }
        long paid = Math.max(0, now - shiftStart - unpaidBreakMillis);
        store.saveShift(shiftStart, now, unpaidBreakMillis, paid, breakPeriods);
        shiftStart = 0;
        breakStart = 0;
        unpaidBreakMillis = 0;
        breakPeriods.clear();
        saveState();
        home.invalidate();
        home.announceForAccessibility("Shift ended");
        Toast.makeText(this, "Fuck this, I'm going home! So long, suckers!",
                Toast.LENGTH_LONG).show();
    }

    private void warnIfForgottenClockOff() {
        if (shiftStart == 0) {
            return;
        }
        Calendar nextMorning = Calendar.getInstance();
        nextMorning.setTimeInMillis(shiftStart);
        nextMorning.add(Calendar.DATE, 1);
        nextMorning.set(Calendar.HOUR_OF_DAY, 6);
        nextMorning.set(Calendar.MINUTE, 0);
        nextMorning.set(Calendar.SECOND, 0);
        nextMorning.set(Calendar.MILLISECOND, 0);
        if (System.currentTimeMillis() > nextMorning.getTimeInMillis()) {
            AlertDialog dialog = showDhiDialog(dhiDialog("Forgot to clock off?")
                    .setMessage("Your shift from yesterday is still running. Check the finish time in HOURS after ending it.")
                    .setPositiveButton("KEEP RUNNING", null)
                    .setNegativeButton("END SHIFT", (ignored, which) -> confirmClockOut())
                    .create());
        }
    }

    private void showRosterEditor(LocalDate selectedDate) {
        RosterEntry existing = store.rosterFor(selectedDate);
        LinearLayout form = dialogForm();
        EditText site = input("Work site");
        EditText start = input("Roster start (e.g. 09:00)");
        EditText finish = input("Roster finish (e.g. 17:00)");
        EditText update = input("Roster update status / date");
        if (existing != null) {
            site.setText(existing.site);
            start.setText(existing.startTime);
            finish.setText(existing.finishTime);
        }
        update.setText(rosterUpdate);
        CheckBox rest = new CheckBox(dialogContext());
        rest.setText("REST DAY - NO SHIFT");
        rest.setTextColor(WHITE);
        rest.setTextSize(18);
        rest.setChecked(existing != null && existing.rest);
        form.addView(site);
        form.addView(start);
        form.addView(finish);
        form.addView(rest);
        form.addView(update);
        AlertDialog dialog = showDhiDialog(dhiDialog(selectedDate.equals(LocalDate.now())
                        ? "TODAY'S ROSTER" : "ROSTER - " + selectedDate)
                .setView(scrollForm(form))
                .setPositiveButton("SAVE", (ignored, which) -> {
                    rosterUpdate = update.getText().toString().trim();
                    store.saveRoster(selectedDate,
                            site.getText().toString().trim(),
                            start.getText().toString().trim(),
                            finish.getText().toString().trim(),
                            rest.isChecked());
                    if (selectedDate.equals(LocalDate.now())) {
                        rosterSite = site.getText().toString().trim();
                        rosterStart = start.getText().toString().trim();
                        rosterFinish = finish.getText().toString().trim();
                        rosterRestDay = rest.isChecked();
                        rosterDate = selectedDate.toString();
                    }
                    getPreferences().edit().putString(KEY_ROSTER_UPDATE, rosterUpdate).apply();
                    home.invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void showRosterImportInfo() {
        AlertDialog dialog = showDhiDialog(dhiDialog("Import roster")
                .setMessage("Automatic Facebook roster import is not connected. Enter Bob's roster with ADD SHIFT or tap a day.")
                .setPositiveButton("OK", null)
                .create());
    }

    private LocalDate rosterWeekStart() {
        return LocalDate.now().with(java.time.DayOfWeek.MONDAY)
                .plusWeeks(rosterWeekOffset);
    }

    private RosterEntry findRoster(List<RosterEntry> entries, LocalDate date) {
        for (RosterEntry entry : entries) {
            if (entry.date.equals(date)) {
                return entry;
            }
        }
        return null;
    }

    private String joinRoster(String site, String start, String finish) {
        String times = start.isEmpty() && finish.isEmpty() ? "" : start + " - " + finish;
        if (site.isEmpty()) {
            return times;
        }
        return times.isEmpty() ? site : site + "  " + times;
    }

    private void showShiftHistory() {
        List<ShiftRecord> shifts = store.getShifts();
        if (shifts.isEmpty()) {
            toast("No completed shifts yet.");
            return;
        }
        String[] labels = new String[shifts.size()];
        SimpleDateFormat format = new SimpleDateFormat("EEE d MMM, HH:mm", Locale.getDefault());
        for (int i = 0; i < shifts.size(); i++) {
            ShiftRecord shift = shifts.get(i);
            labels[i] = format.format(new Date(shift.start)) + " - "
                    + format.format(new Date(shift.end)) + "  "
                    + formatDuration(shift.paidMillis);
        }
        AlertDialog dialog = showDhiDialog(dhiDialog("HOURS - tap a shift to edit")
                .setItems(labels, (ignored, index) -> showShiftOptions(shifts.get(index)))
                .setNegativeButton("CLOSE", null)
                .create());
    }

    private void openShiftAtRow(int row) {
        PeriodSummary summary = periodSummary(System.currentTimeMillis());
        if (!summary.configured) {
            toast("Set the pay period first.");
            return;
        }
        List<ShiftRecord> shifts = store.getShiftsBetween(summary.start, summary.end);
        if (row >= 0 && row < shifts.size()) {
            showShiftOptions(shifts.get(row));
        }
    }

    private void showManualShiftEntry() {
        LinearLayout form = dialogForm();
        EditText date = input("Shift date (YYYY-MM-DD)");
        date.setText(LocalDate.now().toString());
        EditText start = input("Start time (HH:mm)");
        EditText finish = input("Finish time (HH:mm)");
        EditText unpaid = input("Unpaid break minutes");
        unpaid.setInputType(InputType.TYPE_CLASS_NUMBER);
        form.addView(date);
        form.addView(start);
        form.addView(finish);
        form.addView(unpaid);

        AlertDialog dialog = dhiDialog("ADD SHIFT")
                .setView(scrollForm(form))
                .setPositiveButton("SAVE", null)
                .setNegativeButton("CANCEL", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        LocalDate day = LocalDate.parse(date.getText().toString().trim());
                        String[] startParts = start.getText().toString().trim().split(":");
                        String[] finishParts = finish.getText().toString().trim().split(":");
                        Calendar startTime = Calendar.getInstance();
                        startTime.set(day.getYear(), day.getMonthValue() - 1,
                                day.getDayOfMonth(),
                                Integer.parseInt(startParts[0]), Integer.parseInt(startParts[1]),
                                0);
                        startTime.set(Calendar.MILLISECOND, 0);
                        Calendar endTime = (Calendar) startTime.clone();
                        endTime.set(Calendar.HOUR_OF_DAY, Integer.parseInt(finishParts[0]));
                        endTime.set(Calendar.MINUTE, Integer.parseInt(finishParts[1]));
                        if (endTime.getTimeInMillis() <= startTime.getTimeInMillis()) {
                            endTime.add(Calendar.DATE, 1);
                        }
                        long unpaidMillis = Integer.parseInt(
                                unpaid.getText().toString().trim().isEmpty()
                                        ? "0" : unpaid.getText().toString().trim()) * 60000L;
                        long paidMillis = Math.max(0,
                                endTime.getTimeInMillis() - startTime.getTimeInMillis()
                                        - unpaidMillis);
                        store.saveShift(startTime.getTimeInMillis(),
                                endTime.getTimeInMillis(), unpaidMillis, paidMillis,
                                new ArrayList<>());
                        home.invalidate();
                        dialog.dismiss();
                    } catch (Exception exception) {
                        toast("Enter a valid date and HH:mm times.");
                    }
                }));
        showDhiDialog(dialog);
    }

    private void showPayslipEntry() {
        LinearLayout form = dialogForm();
        EditText gross = input("Actual gross pay");
        gross.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        EditText net = input("Actual take-home pay");
        net.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        gross.setText(getPreferences().getString(KEY_ACTUAL_GROSS, ""));
        net.setText(getPreferences().getString(KEY_ACTUAL_NET, ""));
        form.addView(gross);
        form.addView(net);
        showDhiDialog(dhiDialog("PAYSLIP COMPARISON")
                .setView(scrollForm(form))
                .setPositiveButton("SAVE", (dialog, which) -> {
                    getPreferences().edit()
                            .putString(KEY_ACTUAL_GROSS,
                                    gross.getText().toString().trim())
                            .putString(KEY_ACTUAL_NET,
                                    net.getText().toString().trim())
                            .apply();
                    home.invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void showShiftOptions(ShiftRecord shift) {
        AlertDialog dialog = showDhiDialog(dhiDialog("Saved shift")
                .setItems(new String[]{"EDIT TIMES", "DELETE SHIFT"}, (ignored, choice) -> {
                    if (choice == 0) {
                        editShift(shift);
                    } else {
                        confirmDeleteShift(shift);
                    }
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void confirmDeleteShift(ShiftRecord shift) {
        AlertDialog dialog = showDhiDialog(dhiDialog("Delete saved shift?")
                .setMessage("This permanently removes the shift and its break records.")
                .setPositiveButton("DELETE", (ignored, which) -> {
                    if (store.deleteShift(shift.id)) {
                        home.invalidate();
                        toast("Shift deleted.");
                    }
                })
                .setNegativeButton("KEEP", null)
                .create());
    }

    private void editShift(ShiftRecord shift) {
        Calendar originalStart = Calendar.getInstance();
        originalStart.setTimeInMillis(shift.start);
        Calendar originalEnd = Calendar.getInstance();
        originalEnd.setTimeInMillis(shift.end);
        boolean use24Hour = DateFormat.is24HourFormat(this);

        TimePickerDialog startDialog = new TimePickerDialog(this, R.style.DhiDialogTheme,
                (TimePicker view, int hour, int minute) -> {
                    Calendar correctedStart = Calendar.getInstance();
                    correctedStart.setTimeInMillis(shift.start);
                    correctedStart.set(Calendar.HOUR_OF_DAY, hour);
                    correctedStart.set(Calendar.MINUTE, minute);
                    correctedStart.set(Calendar.SECOND, 0);
                    correctedStart.set(Calendar.MILLISECOND, 0);
                    TimePickerDialog finishDialog = new TimePickerDialog(this, R.style.DhiDialogTheme,
                            (finishView, finishHour, finishMinute) -> {
                                Calendar correctedEnd = Calendar.getInstance();
                                correctedEnd.setTimeInMillis(shift.end);
                                correctedEnd.set(Calendar.HOUR_OF_DAY, finishHour);
                                correctedEnd.set(Calendar.MINUTE, finishMinute);
                                correctedEnd.set(Calendar.SECOND, 0);
                                correctedEnd.set(Calendar.MILLISECOND, 0);
                                if (correctedEnd.getTimeInMillis()
                                        <= correctedStart.getTimeInMillis()) {
                                    correctedEnd.add(Calendar.DATE, 1);
                                }
                                if (store.updateShift(shift.id,
                                        correctedStart.getTimeInMillis(),
                                        correctedEnd.getTimeInMillis())) {
                                    home.invalidate();
                                    toast("Shift times updated.");
                                }
                            }, originalEnd.get(Calendar.HOUR_OF_DAY),
                            originalEnd.get(Calendar.MINUTE), use24Hour);
                    finishDialog.setTitle("Correct finish time");
                    showDhiDialog(finishDialog);
                }, originalStart.get(Calendar.HOUR_OF_DAY),
                originalStart.get(Calendar.MINUTE), use24Hour);
        startDialog.setTitle("Correct start time");
        showDhiDialog(startDialog);
    }

    private void showPaySetup() {
        switchScreen(SCREEN_SETUP);
    }

    private void showSetup() {
        switchScreen(SCREEN_SETUP);
    }

    private void handleSetupTap(float x, float y) {
        if (y >= 1285 && y <= 1380) {
            if (x < 310) {
                resetSetup();
            } else if (x < 615) {
                toast("Settings import is not available yet.");
            } else if (x <= 935) {
                // Settings are applied by their editors; commit waits for pending writes.
                new Thread(() -> {
                    boolean saved = getPreferences().edit().commit();
                    runOnUiThread(() -> toast(saved ? "Settings saved."
                            : "Unable to save settings. Please try again."));
                }, "shiftmate-save-settings").start();
            }
            return;
        }
        if (x < 470) {
            if (y >= 380 && y < 430) {
                editTextSetting("Employer name", KEY_EMPLOYER, "");
            } else if (y < 475 && y >= 430) {
                editTextSetting("Site / location", KEY_ROSTER_SITE, "");
            } else if (y < 530 && y >= 475) {
                editTextSetting("Role / position", KEY_ROLE, "");
            } else if (y >= 625 && y < 680) {
                editRateSetting("Ordinary hourly rate", KEY_BASE_CENTS);
            } else if (y < 725 && y >= 680) {
                editRateSetting("Overtime hourly rate (not applied)", KEY_OVERTIME_CENTS);
            } else if (y < 775 && y >= 725) {
                editRateSetting("Double-time hourly rate (not applied)", KEY_DOUBLE_CENTS);
            } else if (y >= 870 && y < 920) {
                editTextSetting("Standard shift hours", KEY_STANDARD_HOURS, "0");
            } else if (y < 965 && y >= 920) {
                editTextSetting("Default break minutes", KEY_DEFAULT_BREAK_MINUTES, "0");
            } else if (y >= 1110 && y < 1160) {
                editTextSetting("Daily overtime after (hrs)", KEY_OT_AFTER, "0");
            } else if (y < 1200 && y >= 1160) {
                editTextSetting("Double time after (OT hrs)", KEY_DOUBLE_AFTER_OT, "0");
            } else if (y < 1245 && y >= 1200) {
                editTextSetting("Weekly overtime after (hrs)", KEY_OT_WEEKLY, "0");
            }
            return;
        }
        if (x >= 470 && y < 530 && y >= 375) {
            if (y < 435) {
                chooseSetting("Pay frequency", KEY_PAY_FREQUENCY,
                        new String[]{"Not set", "Weekly", "Fortnightly", "Monthly"});
            } else if (y < 480) {
                chooseSetting("Payday", KEY_PAYDAY_DAY,
                        new String[]{"Not set", "Monday", "Tuesday", "Wednesday",
                                "Thursday", "Friday", "Saturday", "Sunday"});
            } else {
                editPeriodSetup();
            }
            return;
        }
        if (x >= 470 && y >= 625 && y < 780) {
            if (y < 680) {
                editRateSetting("Saturday hourly rate (not applied)", KEY_SATURDAY_CENTS);
            } else if (y < 730) {
                editRateSetting("Sunday hourly rate (not applied)", KEY_SUNDAY_CENTS);
            } else {
                editRateSetting("Public holiday hourly rate (not applied)", KEY_HOLIDAY_CENTS);
            }
            return;
        }
        if (x >= 470 && y >= 850 && y < 1010) {
            if (y < 900) {
                chooseBreakPolicy(false);
            } else if (y < 945) {
                chooseBreakPolicy(false);
            } else if (y < 990) {
                toast("Manual break times are recorded with BREAK.");
            } else {
                toast("Break reminders are not enabled.");
            }
            return;
        }
        if (x >= 470 && y >= 1100 && y < 1250) {
            if (y < 1165) {
                togglePreference("24_hour", "24-hour time");
            } else if (y < 1205) {
                togglePreference(KEY_SHOW_GROSS, "Show estimated gross pay");
            } else {
                togglePreference(KEY_SHOW_WAGE_PER_SHIFT, "Show wage per shift");
            }
        }
    }

    private void editPeriodSetup() {
        LinearLayout form = dialogForm();
        EditText anchor = input("Period start date YYYY-MM-DD");
        anchor.setText(getPreferences().getString(KEY_PERIOD_ANCHOR, ""));
        EditText length = input("Period length in days");
        length.setInputType(InputType.TYPE_CLASS_NUMBER);
        int days = getPreferences().getInt(KEY_PERIOD_DAYS, 0);
        if (days > 0) {
            length.setText(String.valueOf(days));
        }
        Spinner payMode = spinner(new String[]{"Estimate method: not set",
                "Base-rate-only estimate"});
        if ("BASE_ONLY".equals(getPreferences().getString(KEY_PAY_MODE, ""))) {
            payMode.setSelection(1);
        }
        TextView notice = new TextView(this);
        notice.setText("Set an approved period start and length. Gross estimates stay off until base-rate-only is explicitly selected.");
        notice.setTextColor(MUTED);
        form.addView(anchor);
        form.addView(length);
        form.addView(payMode);
        EditText tax = addTaxField(form);
        form.addView(notice);
        AlertDialog dialog = dhiDialog("PAY PERIOD")
                .setView(scrollForm(form))
                .setPositiveButton("SAVE", null)
                .setNegativeButton("CANCEL", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    try {
                        String date = anchor.getText().toString().trim();
                        String daysText = length.getText().toString().trim();
                        int periodDays = 0;
                        if (!date.isEmpty() || !daysText.isEmpty()) {
                            LocalDate.parse(date);
                            periodDays = Integer.parseInt(daysText);
                            if (periodDays < 1) {
                                throw new IllegalArgumentException();
                            }
                        }
                        android.content.SharedPreferences.Editor editor = getPreferences().edit();
                        if (!readTaxField(tax, editor)) {
                            return;
                        }
                        if (date.isEmpty() && periodDays == 0) {
                            editor.remove(KEY_PERIOD_ANCHOR).remove(KEY_PERIOD_DAYS);
                        } else {
                            editor.putString(KEY_PERIOD_ANCHOR, date)
                                    .putInt(KEY_PERIOD_DAYS, periodDays);
                        }
                        editor.putString(KEY_PAY_MODE,
                                payMode.getSelectedItemPosition() == 1 ? "BASE_ONLY" : "");
                        editor.apply();
                        periodOffset = 0;
                        home.invalidate();
                        dialog.dismiss();
                    } catch (Exception exception) {
                        toast("Enter a valid period start and length.");
                    }
                }));
        showDhiDialog(dialog);
    }

    private BigDecimal taxPercent() {
        try {
            String value = getPreferences().getString(KEY_TAX_PERCENT, "");
            if (value.isEmpty()) {
                return null;
            }
            BigDecimal percent = new BigDecimal(value);
            return percent.compareTo(BigDecimal.ZERO) >= 0
                    && percent.compareTo(BigDecimal.valueOf(100)) <= 0 ? percent : null;
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private EditText addTaxField(LinearLayout form) {
        TextView label = new TextView(dialogContext());
        label.setText("Estimated tax rate (%)");
        label.setTextColor(WHITE);
        label.setTextSize(16);
        form.addView(label);
        EditText tax = input("e.g. 20");
        tax.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        BigDecimal saved = taxPercent();
        if (saved != null) {
            tax.setText(saved.stripTrailingZeros().toPlainString());
        }
        form.addView(tax);
        TextView note = new TextView(dialogContext());
        note.setText("Optional flat percentage of gross pay. Estimate only; not ATO withholding. Leave blank to disable take-home estimates.");
        note.setTextColor(MUTED);
        note.setTextSize(14);
        form.addView(note);
        return tax;
    }

    private boolean readTaxField(EditText tax, android.content.SharedPreferences.Editor editor) {
        String value = tax.getText().toString().trim();
        if (value.isEmpty()) {
            editor.remove(KEY_TAX_PERCENT);
            return true;
        }
        try {
            BigDecimal percent = new BigDecimal(value).stripTrailingZeros();
            if (percent.compareTo(BigDecimal.ZERO) < 0
                    || percent.compareTo(BigDecimal.valueOf(100)) > 0
                    || percent.scale() > 2) {
                throw new IllegalArgumentException();
            }
            editor.putString(KEY_TAX_PERCENT, percent.toPlainString());
            return true;
        } catch (RuntimeException exception) {
            tax.setError("Enter 0 to 100, with up to 2 decimal places.");
            tax.requestFocus();
            return false;
        }
    }

    private void editTaxRate() {
        LinearLayout form = dialogForm();
        EditText tax = addTaxField(form);
        AlertDialog dialog = dhiDialog("TAX RATE")
                .setView(scrollForm(form))
                .setPositiveButton("SAVE", null)
                .setNegativeButton("CANCEL", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    android.content.SharedPreferences.Editor editor = getPreferences().edit();
                    if (readTaxField(tax, editor)) {
                        editor.apply();
                        home.invalidate();
                        dialog.dismiss();
                    }
                }));
        showDhiDialog(dialog);
    }

    private String takeHomeEstimate(PeriodSummary summary) {
        BigDecimal percent = taxPercent();
        if (percent == null) {
            return "TAP TO SET TAX %";
        }
        if (!summary.configured || getPreferences().getInt(KEY_BASE_CENTS, 0) <= 0
                || !"BASE_ONLY".equals(getPreferences().getString(KEY_PAY_MODE, ""))) {
            return "SET PAY PERIOD / RATE";
        }
        long netCents = BigDecimal.valueOf(summary.grossCents)
                .multiply(BigDecimal.valueOf(100).subtract(percent))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValue();
        return money(netCents) + " EST.";
    }

    private void editRateSetting(String title, String key) {
        EditText rate = input("Dollars per hour");
        rate.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        int current = rateCentsSetting(key);
        if (current > 0) {
            rate.setText(String.format(Locale.US, "%.2f", current / 100d));
        }
        showDhiDialog(dhiDialog(title)
                .setView(scrollForm(singleFieldForm(rate)))
                .setPositiveButton("SAVE", (dialog, which) -> {
                    try {
                        String value = rate.getText().toString().trim();
                        int cents = value.isEmpty() ? 0
                                : new BigDecimal(value).movePointRight(2)
                                .setScale(0, RoundingMode.HALF_UP).intValueExact();
                        if (cents < 0) {
                            throw new IllegalArgumentException();
                        }
                        getPreferences().edit().putInt(key, cents).apply();
                        home.invalidate();
                    } catch (Exception exception) {
                        toast("Enter a valid hourly rate.");
                    }
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void editTextSetting(String title, String key, String defaultValue) {
        EditText value = input(title);
        value.setText(setting(key));
        showDhiDialog(dhiDialog(title)
                .setView(scrollForm(singleFieldForm(value)))
                .setPositiveButton("SAVE", (dialog, which) -> {
                    getPreferences().edit()
                            .putString(key, value.getText().toString().trim())
                            .apply();
                    home.invalidate();
                })
                .setNeutralButton("CLEAR", (dialog, which) -> {
                    getPreferences().edit().remove(key).apply();
                    home.invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void chooseSetting(String title, String key, String[] choices) {
        String current = setting(key);
        int selected = 0;
        for (int i = 0; i < choices.length; i++) {
            if (choices[i].equalsIgnoreCase(current)) {
                selected = i;
            }
        }
        showDhiDialog(dhiDialog(title)
                .setSingleChoiceItems(choices, selected, (dialog, which) -> {
                    getPreferences().edit().putString(key, choices[which]).apply();
                    home.invalidate();
                    dialog.dismiss();
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private void togglePreference(String key, String label) {
        boolean enabled = booleanSetting(key);
        getPreferences().edit().putBoolean(key, !enabled).apply();
        toast(label + (!enabled ? " enabled." : " disabled."));
        home.invalidate();
    }

    private void resetSetup() {
        showDhiDialog(dhiDialog("Reset settings?")
                .setMessage("This clears pay and setup preferences but keeps saved shifts and rosters.")
                .setPositiveButton("RESET", (dialog, which) -> {
                    getPreferences().edit().clear().apply();
                    loadState();
                    home.invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .create());
    }

    private long[] currentPeriod() {
        String anchorText = getPreferences().getString(KEY_PERIOD_ANCHOR, "");
        int days = getPreferences().getInt(KEY_PERIOD_DAYS, 0);
        if (anchorText.isEmpty() || days < 1) {
            return null;
        }
        try {
            LocalDate anchor = LocalDate.parse(anchorText);
            LocalDate today = LocalDate.now();
            long sinceAnchor = ChronoUnit.DAYS.between(anchor, today);
            if (sinceAnchor < 0) {
                return null;
            }
            long periodIndex = sinceAnchor / days;
            LocalDate start = anchor.plusDays(periodIndex * days);
            start = start.plusDays((long) periodOffset * days);
            LocalDate end = start.plusDays(days);
            ZoneId zone = ZoneId.systemDefault();
            return new long[]{
                    start.atStartOfDay(zone).toInstant().toEpochMilli(),
                    end.atStartOfDay(zone).toInstant().toEpochMilli()
            };
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private long activePaidMillis(long rangeStart, long rangeEnd, long now) {
        long activeEnd = Math.min(now, rangeEnd);
        long activeStart = Math.max(shiftStart, rangeStart);
        if (activeEnd <= activeStart) {
            return 0;
        }
        long unpaid = overlapOfUnpaidBreaks(activeStart, activeEnd, now);
        return Math.max(0, activeEnd - activeStart - unpaid);
    }

    private long overlapOfUnpaidBreaks(long rangeStart, long rangeEnd, long now) {
        long total = 0;
        for (BreakPeriod period : breakPeriods) {
            if (!period.paid) {
                total += overlap(rangeStart, rangeEnd, period.start, period.end);
            }
        }
        if (breakStart != 0 && !activeBreakPaid) {
            total += overlap(rangeStart, rangeEnd, breakStart, Math.min(now, rangeEnd));
        }
        return total;
    }

    private long overlap(long startA, long endA, long startB, long endB) {
        return Math.max(0, Math.min(endA, endB) - Math.max(startA, startB));
    }

    private String rosterLine() {
        RosterEntry today = store.rosterFor(LocalDate.now());
        if (today != null) {
            if (today.rest) {
                return "REST DAY - NO SHIFT";
            }
            String saved = joinRoster(today.site, today.startTime, today.finishTime);
            if (!saved.isEmpty()) {
                return saved;
            }
        }
        if (!LocalDate.now().toString().equals(rosterDate)) {
            return "NO ROSTER ENTERED - SET TODAY'S ROSTER";
        }
        if (rosterRestDay) {
            return "REST DAY - NO SHIFT";
        }
        String time = (rosterStart.isEmpty() && rosterFinish.isEmpty())
                ? "" : rosterStart + " - " + rosterFinish;
        if (!rosterSite.isEmpty() && !time.isEmpty()) {
            return rosterSite + "  |  " + time;
        }
        if (!rosterSite.isEmpty()) {
            return rosterSite;
        }
        if (!time.isEmpty()) {
            return time;
        }
        return "NO ROSTER ENTERED - SET TODAY'S ROSTER";
    }

    private String paydayText() {
        Calendar date = Calendar.getInstance();
        date.set(Calendar.HOUR_OF_DAY, 0);
        date.set(Calendar.MINUTE, 0);
        date.set(Calendar.SECOND, 0);
        date.set(Calendar.MILLISECOND, 0);
        String payday = getPreferences().getString(KEY_PAYDAY_DAY, "Wednesday");
        int dayOfWeek = weekdayNumber(payday);
        do {
            date.add(Calendar.DATE, 1);
        } while (date.get(Calendar.DAY_OF_WEEK) != dayOfWeek);
        return new SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault())
                .format(date.getTime());
    }

    private int weekdayNumber(String day) {
        String[] names = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday",
                "Friday", "Saturday"};
        for (int i = 0; i < names.length; i++) {
            if (names[i].equalsIgnoreCase(day)) {
                return i + 1;
            }
        }
        return Calendar.WEDNESDAY;
    }

    private PeriodSummary periodSummary(long now) {
        long[] range = currentPeriod();
        if (range == null) {
            return PeriodSummary.unconfigured();
        }
        long paid = store.paidMillisInRange(range[0], range[1]);
        long breaks = store.breakMillisInRange(range[0], range[1]);
        if (shiftStart != 0) {
            paid += activePaidMillis(range[0], range[1], now);
            breaks += activeBreakMillis(range[0], range[1], now);
        }
        int rate = getPreferences().getInt(KEY_BASE_CENTS, 0);
        long grossCents = BigDecimal.valueOf(paid)
                .multiply(BigDecimal.valueOf(rate))
                .divide(BigDecimal.valueOf(3600000), 0, RoundingMode.HALF_UP)
                .longValue();
        return new PeriodSummary(range[0], range[1], paid, breaks, grossCents, true);
    }

    private long activeBreakMillis(long rangeStart, long rangeEnd, long now) {
        long total = 0;
        for (BreakPeriod period : breakPeriods) {
            total += overlap(rangeStart, rangeEnd, period.start, period.end);
        }
        if (breakStart != 0) {
            total += overlap(rangeStart, rangeEnd, breakStart, Math.min(now, rangeEnd));
        }
        return total;
    }

    private String hoursString(long millis) {
        return String.format(Locale.getDefault(), "%.2f h", millis / 3600000d);
    }

    private String money(long cents) {
        return String.format(Locale.US, "$%.2f", cents / 100d);
    }

    private String setting(String key) {
        Object value = getPreferences().getAll().get(key);
        return value instanceof String ? (String) value : "";
    }

    private boolean booleanSetting(String key) {
        Object value = getPreferences().getAll().get(key);
        if (value instanceof Boolean) {
            return (Boolean) value;
        }
        return value instanceof String && Boolean.parseBoolean(((String) value).trim());
    }

    private int rateCentsSetting(String key) {
        Object value = getPreferences().getAll().get(key);
        return value instanceof Integer ? (Integer) value : 0;
    }

    private String rateSetting(String key) {
        int cents = rateCentsSetting(key);
        return cents <= 0 ? "" : String.format(Locale.US, "%.2f", cents / 100d);
    }

    private String breakPolicyText() {
        if (!breakPolicySet) {
            return "Not set";
        }
        return breaksPaid ? "Paid" : "Unpaid";
    }

    private String formatDuration(long millis) {
        long seconds = millis / 1000;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
                seconds / 3600, (seconds % 3600) / 60, seconds % 60);
    }

    private String timeText(long millis) {
        return new SimpleDateFormat("HH:mm", Locale.getDefault())
                .format(new Date(millis));
    }

    private void loadState() {
        android.content.SharedPreferences prefs = getPreferences();
        shiftStart = prefs.getLong(KEY_SHIFT_START, 0);
        breakStart = prefs.getLong(KEY_BREAK_START, 0);
        unpaidBreakMillis = prefs.getLong(KEY_UNPAID_BREAK, 0);
        breaksPaid = prefs.getBoolean(KEY_BREAK_PAID, false);
        breakPolicySet = prefs.getBoolean(KEY_BREAK_POLICY_SET, false);
        activeBreakPaid = prefs.getBoolean(KEY_ACTIVE_BREAK_PAID,
                breakStart != 0 && breaksPaid);
        rosterDate = prefs.getString(KEY_ROSTER_DATE, "");
        rosterSite = prefs.getString(KEY_ROSTER_SITE, "");
        rosterStart = prefs.getString(KEY_ROSTER_START, "");
        rosterFinish = prefs.getString(KEY_ROSTER_FINISH, "");
        rosterRestDay = prefs.getBoolean(KEY_ROSTER_REST, false);
        rosterUpdate = prefs.getString(KEY_ROSTER_UPDATE, "");
        breakPeriods.clear();
        String serialized = prefs.getString(KEY_BREAKS, "[]");
        try {
            org.json.JSONArray saved = new org.json.JSONArray(serialized);
            for (int i = 0; i < saved.length(); i++) {
                org.json.JSONObject item = saved.getJSONObject(i);
                breakPeriods.add(new BreakPeriod(item.getLong("start"),
                        item.getLong("end"), item.getBoolean("paid")));
            }
        } catch (org.json.JSONException exception) {
            breakPeriods.clear();
        }
    }

    private void saveState() {
        org.json.JSONArray saved = new org.json.JSONArray();
        for (BreakPeriod period : breakPeriods) {
            org.json.JSONObject item = new org.json.JSONObject();
            try {
                item.put("start", period.start);
                item.put("end", period.end);
                item.put("paid", period.paid);
                saved.put(item);
            } catch (org.json.JSONException exception) {
                throw new IllegalStateException("Could not save break time", exception);
            }
        }
        getPreferences().edit()
                .putLong(KEY_SHIFT_START, shiftStart)
                .putLong(KEY_BREAK_START, breakStart)
                .putBoolean(KEY_ACTIVE_BREAK_PAID, activeBreakPaid)
                .putLong(KEY_UNPAID_BREAK, unpaidBreakMillis)
                .putString(KEY_BREAKS, saved.toString())
                .apply();
    }

    private void saveRoster() {
        getPreferences().edit()
                .putString(KEY_ROSTER_DATE, rosterDate)
                .putString(KEY_ROSTER_SITE, rosterSite)
                .putString(KEY_ROSTER_START, rosterStart)
                .putString(KEY_ROSTER_FINISH, rosterFinish)
                .putBoolean(KEY_ROSTER_REST, rosterRestDay)
                .putString(KEY_ROSTER_UPDATE, rosterUpdate)
                .apply();
    }

    private android.content.SharedPreferences getPreferences() {
        return getSharedPreferences(PREFS, MODE_PRIVATE);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    // Shared DHI dialog skin; form values and actions remain native Android controls.
    private Context dialogContext() {
        return new ContextThemeWrapper(this, R.style.DhiDialogTheme);
    }

    private GradientDrawable dialogShape(int fill, int border, int strokeDp, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(strokeDp), border);
        return shape;
    }

    private AlertDialog.Builder dhiDialog(CharSequence title) {
        Context context = dialogContext();
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setGravity(Gravity.CENTER_HORIZONTAL);
        header.setPadding(dp(18), dp(22), dp(18), dp(12));
        TextView heading = new TextView(context);
        heading.setText(title);
        heading.setAllCaps(true);
        heading.setTextColor(WHITE);
        heading.setTextSize(25);
        heading.setGravity(Gravity.CENTER);
        heading.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            heading.setAccessibilityHeading(true);
        }
        header.addView(heading, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if ("ADD SHIFT".contentEquals(title)) {
            TextView subtitle = new TextView(context);
            subtitle.setText("Manual shift entry");
            subtitle.setTextColor(MUTED);
            subtitle.setTextSize(16);
            subtitle.setGravity(Gravity.CENTER);
            subtitle.setTypeface(Typeface.create("sans-serif", Typeface.ITALIC));
            header.addView(subtitle);
        }
        return new AlertDialog.Builder(this, R.style.DhiDialogTheme)
                .setTitle(title).setCustomTitle(header);
    }

    private LinearLayout dialogForm() {
        LinearLayout form = new LinearLayout(dialogContext());
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(18), dp(4), dp(18), dp(8));
        form.setFocusableInTouchMode(true);
        return form;
    }

    private LinearLayout singleFieldForm(EditText field) {
        LinearLayout form = dialogForm();
        form.addView(field);
        return form;
    }

    private ScrollView scrollForm(LinearLayout form) {
        ScrollView scroll = new ScrollView(dialogContext());
        scroll.setClipToPadding(false);
        scroll.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private EditText input(String hint) {
        EditText field = new EditText(dialogContext());
        field.setHint(hint);
        field.setTextSize(18);
        field.setTextColor(WHITE);
        field.setHintTextColor(MUTED);
        field.setSingleLine(true);
        field.setMinHeight(dp(54));
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setBackgroundTintList(null);
        field.setBackground(dialogShape(Color.rgb(12, 12, 12), ORANGE, 2, 10));
        field.setPadding(dp(12), dp(8), dp(12), dp(8));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(0, dp(5), 0, dp(5));
        field.setLayoutParams(params);
        return field;
    }

    private Spinner spinner(String[] options) {
        Context context = dialogContext();
        Spinner spinner = new Spinner(context);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(dp(54));
        spinner.setBackgroundTintList(ColorStateList.valueOf(ORANGE));
        return spinner;
    }

    private AlertDialog showDhiDialog(AlertDialog dialog) {
        // Existing on-show SAVE listeners run first and stay attached.
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new InsetDrawable(
                    dialogShape(Color.rgb(9, 9, 9), ORANGE, 3, 16), dp(6)));
            int width = Math.min(dp(520), getResources().getDisplayMetrics().widthPixels - dp(16));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        if (dialog.getListView() != null) {
            dialog.getListView().setDivider(dialogShape(Color.rgb(55, 36, 12),
                    Color.rgb(55, 36, 12), 0, 0));
            dialog.getListView().setDividerHeight(dp(1));
        }
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            Button button = dialog.getButton(which);
            if (button == null) {
                continue;
            }
            boolean positive = which == AlertDialog.BUTTON_POSITIVE;
            button.setTextColor(positive ? Color.BLACK : WHITE);
            button.setTextSize(16);
            button.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
            button.setAllCaps(true);
            button.setMinHeight(dp(56));
            button.setMinimumHeight(dp(56));
            button.setMinWidth(dp(88));
            button.setPadding(dp(12), dp(8), dp(12), dp(8));
            button.setBackgroundTintList(null);
            button.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(positive ? 0x30000000 : 0x38FF8B00),
                    dialogShape(positive ? ORANGE : Color.rgb(12, 12, 12),
                            ORANGE, 2, 10), null));
            ViewGroup.LayoutParams raw = button.getLayoutParams();
            if (raw instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) raw;
                params.setMargins(dp(3), dp(4), dp(3), dp(4));
                button.setLayoutParams(params);
            }
        }
        return dialog;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final class BreakPeriod {
        final long start;
        final long end;
        final boolean paid;

        BreakPeriod(long start, long end, boolean paid) {
            this.start = start;
            this.end = end;
            this.paid = paid;
        }
    }

    private static final class ShiftRecord {
        final long id;
        final long start;
        final long end;
        final long unpaidMillis;
        final long paidMillis;

        ShiftRecord(long id, long start, long end, long unpaidMillis, long paidMillis) {
            this.id = id;
            this.start = start;
            this.end = end;
            this.unpaidMillis = unpaidMillis;
            this.paidMillis = paidMillis;
        }
    }

    private static final class RosterEntry {
        final LocalDate date;
        final String site;
        final String startTime;
        final String finishTime;
        final boolean rest;

        RosterEntry(LocalDate date, String site, String startTime,
                    String finishTime, boolean rest) {
            this.date = date;
            this.site = site;
            this.startTime = startTime;
            this.finishTime = finishTime;
            this.rest = rest;
        }
    }

    private static final class PeriodSummary {
        final long start;
        final long end;
        final long paidMillis;
        final long breakMillis;
        final long grossCents;
        final boolean configured;

        PeriodSummary(long start, long end, long paidMillis, long breakMillis,
                      long grossCents, boolean configured) {
            this.start = start;
            this.end = end;
            this.paidMillis = paidMillis;
            this.breakMillis = breakMillis;
            this.grossCents = grossCents;
            this.configured = configured;
        }

        static PeriodSummary unconfigured() {
            return new PeriodSummary(0, 0, 0, 0, 0, false);
        }

        String grossEstimate() {
            return configured ? String.format(Locale.US, "$%.2f EST.", grossCents / 100d)
                    : "NOT CONFIGURED";
        }

        boolean grossConfigured() {
            return configured;
        }
    }

    private final class HomeCanvas extends View {
        private final Bitmap[] artwork = new Bitmap[5];
        private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float scale = 1f;
        private float offsetX;
        private float offsetY;
        private int downTarget;

        HomeCanvas(Context context) {
            super(context);
            String[] files = {
                    "shiftmate_home.png",
                    "shiftmate_roster.png",
                    "shiftmate_hours.png",
                    "shiftmate_pay.png",
                    "shiftmate_setup.png"
            };
            for (int i = 0; i < files.length; i++) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inScaled = false;
                try (java.io.InputStream input = getAssets().open(files[i])) {
                    artwork[i] = BitmapFactory.decodeStream(input, null, options);
                } catch (java.io.IOException exception) {
                    throw new IllegalStateException("Unable to load " + files[i], exception);
                }
                if (artwork[i] == null || artwork[i].getWidth() != WIDTH
                        || artwork[i].getHeight() != HEIGHT) {
                    throw new IllegalStateException("ShiftMate screen artwork has unexpected dimensions");
                }
            }
            setFocusable(true);
            setContentDescription("ShiftMate. Use the bottom navigation to switch screens.");
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.drawColor(Color.BLACK);
            scale = Math.min(getWidth() / (float) WIDTH, getHeight() / (float) HEIGHT);
            offsetX = (getWidth() - WIDTH * scale) / 2f;
            offsetY = (getHeight() - HEIGHT * scale) / 2f;
            canvas.save();
            canvas.translate(offsetX, offsetY);
            canvas.scale(scale, scale);
            canvas.drawBitmap(artwork[screen], 0, 0, imagePaint);
            drawLiveText(canvas);
            canvas.restore();
        }

        private void drawLiveText(Canvas canvas) {
            switch (screen) {
                case SCREEN_HOME:
                    drawHome(canvas);
                    break;
                case SCREEN_ROSTER:
                    drawRoster(canvas);
                    break;
                case SCREEN_HOURS:
                    drawHours(canvas);
                    break;
                case SCREEN_PAY:
                    drawPay(canvas);
                    break;
                case SCREEN_SETUP:
                    drawSetup(canvas);
                    break;
                default:
                    break;
            }
        }

        private void drawHome(Canvas canvas) {
            long now = System.currentTimeMillis();
            boolean running = shiftStart != 0;
            boolean onBreak = breakStart != 0;
            drawFit(canvas, rosterLine(), 195, 366, 29, 715, WHITE, true, false);
            int statusColor = !running ? GREY : (onBreak ? GOLD : GREEN);
            shapePaint.setColor(statusColor);
            shapePaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(316, 489, 17, shapePaint);
            shapePaint.setColor(WHITE);
            shapePaint.setStyle(Paint.Style.STROKE);
            shapePaint.setStrokeWidth(4);
            canvas.drawCircle(316, 489, 21, shapePaint);
            shapePaint.setStyle(Paint.Style.FILL);
            drawFit(canvas, onBreak ? "ON BREAK" : (running ? "SHIFT STATUS" : "NOT CLOCKED IN"),
                    366, 502, 34, 495, WHITE, true, false);
            drawFit(canvas, "SHIFT TIMER", 470, 540, 25, 475, WHITE, true, true);
            long elapsed = running
                    ? Math.max(0, now - shiftStart - unpaidBreakMillis
                    - (breakStart != 0 && !activeBreakPaid
                    ? now - breakStart : 0))
                    : 0;
            drawFit(canvas, formatDuration(elapsed),
                    470, 604, 84, 650, WHITE, true, true);
            drawFit(canvas, "PAID SHIFT TIME", 470, 655, 34, 540, WHITE, true, true);

            if (!running) {
                shapePaint.setColor(Color.argb(165, 100, 100, 100));
                canvas.drawRoundRect(new RectF(628, 722, 932, 841), 24, 24, shapePaint);
            }

            PeriodSummary summary = periodSummary(now);
            drawFit(canvas, summary.configured ? hoursString(summary.paidMillis) : "SET PERIOD",
                    166, 953, 28, 287, summary.configured ? WHITE : MUTED, true, false);
            drawFit(canvas, summary.grossEstimate(), 638, 953, 25, 280,
                    summary.grossConfigured() ? WHITE : MUTED, true, false);
            drawFit(canvas, paydayText(), 203, 1085, 30, 690, WHITE, true, false);
            drawFit(canvas, rosterUpdate.isEmpty() ? "Awaiting roster update" : rosterUpdate,
                    220, 1253, 23, 690, WHITE, false, false);
        }

        private void drawRoster(Canvas canvas) {
            LocalDate monday = rosterWeekStart();
            LocalDate sunday = monday.plusDays(6);
            drawFit(canvas, monday.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))
                    + "  -  " + sunday.format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())),
                    470, 461, 30, 585, WHITE, true, true);
            List<RosterEntry> entries = store.rostersBetween(monday, sunday);
            for (int day = 0; day < 7; day++) {
                LocalDate date = monday.plusDays(day);
                RosterEntry entry = findRoster(entries, date);
                String value = entry == null ? "" : (entry.rest ? "REST DAY"
                        : joinRoster(entry.site, entry.startTime, entry.finishTime));
                drawFit(canvas, value, 164, 578 + day * 58, 25, 746, WHITE,
                        true, false);
            }
            String intel = rosterUpdate.isEmpty()
                    ? "Roster updates are entered manually" : rosterUpdate;
            drawFit(canvas, intel, 218, 1250, 24, 692, WHITE, false, false);
        }

        private void drawHours(Canvas canvas) {
            PeriodSummary summary = periodSummary(System.currentTimeMillis());
            drawPeriodLabel(canvas, summary);
            drawMetric(canvas, "SET PERIOD", 162, 475, summary.configured
                    ? hoursString(summary.paidMillis) : "--");
            drawMetric(canvas, "BREAK TIME", 628, 475,
                    summary.configured ? hoursString(summary.breakMillis) : "--");
            drawMetric(canvas, "OVERTIME", 162, 626,
                    "NOT CONFIGURED");
            drawMetric(canvas, "FORTNIGHT TOTAL", 628, 626,
                    summary.configured ? hoursString(summary.paidMillis) : "--");

            List<ShiftRecord> shifts = summary.configured
                    ? store.getShiftsBetween(summary.start, summary.end) : new ArrayList<>();
            for (int i = 0; i < 6; i++) {
                int baseline = 904 + i * 48;
                if (i >= shifts.size()) {
                    continue;
                }
                ShiftRecord shift = shifts.get(shifts.size() - 1 - i);
                drawFit(canvas, new SimpleDateFormat("dd/MM", Locale.getDefault())
                        .format(new Date(shift.start)), 92, baseline, 22, 100, WHITE, false, true);
                drawFit(canvas, timeText(shift.start) + "-" + timeText(shift.end),
                        280, baseline, 21, 166, WHITE, false, true);
                drawFit(canvas, hoursString(shift.paidMillis), 440, baseline, 20, 115,
                        WHITE, false, true);
                drawFit(canvas, hoursString(shift.unpaidMillis), 575, baseline, 20, 105,
                        WHITE, false, true);
                drawFit(canvas, "--", 715, baseline, 20, 80, MUTED, false, true);
                drawFit(canvas, hoursString(shift.paidMillis), 850, baseline, 20, 100,
                        WHITE, false, true);
            }
        }

        private void drawPay(Canvas canvas) {
            PeriodSummary summary = periodSummary(System.currentTimeMillis());
            drawPeriodLabel(canvas, summary);
            int rate = getPreferences().getInt(KEY_BASE_CENTS, 0);
            String ordinary = summary.configured && rate > 0
                    && "BASE_ONLY".equals(getPreferences().getString(KEY_PAY_MODE, ""))
                    ? money(summary.grossCents) : "NOT CONFIGURED";
            drawMetric(canvas, "ORDINARY PAY", 160, 476, ordinary);
            drawMetric(canvas, "OVERTIME PAY", 622, 476, "NOT CONFIGURED");
            drawMetric(canvas, "ALLOWANCES / PENALTIES", 160, 607, "NOT CONFIGURED");
            drawMetric(canvas, "EST. GROSS PAY", 622, 607, summary.grossEstimate());
            String takeHome = takeHomeEstimate(summary);
            drawMetric(canvas, "EST. TAKE-HOME PAY", 160, 738, takeHome);
            BigDecimal tax = taxPercent();
            if (tax != null) {
                drawFit(canvas, "TAX " + tax.stripTrailingZeros().toPlainString() + "% - TAP TO EDIT",
                        160, 795, 17, 280, MUTED, false, false);
            }
            drawMetric(canvas, "NEXT PAYDAY", 622, 738, paydayText());

            drawFit(canvas, "Gross estimate", 34, 978, 20, 288, WHITE, false, false);
            drawFit(canvas, summary.grossEstimate(), 480, 978, 20, 280, WHITE, false, true);
            drawFit(canvas, getPreferences().getString(KEY_ACTUAL_GROSS, "NOT ENTERED"),
                    782, 978, 20, 270, WHITE, false, true);
            drawFit(canvas, "Take-home", 34, 1024, 20, 288, WHITE, false, false);
            drawFit(canvas, takeHome, 480, 1024, 19, 280, WHITE, false, true);
            drawFit(canvas, getPreferences().getString(KEY_ACTUAL_NET, "NOT ENTERED"),
                    782, 1024, 20, 270, WHITE, false, true);
            drawFit(canvas, "Hours", 34, 1070, 20, 288, WHITE, false, false);
            drawFit(canvas, summary.configured ? hoursString(summary.paidMillis) : "--",
                    480, 1070, 20, 280, WHITE, false, true);
            drawFit(canvas, "From payslip", 782, 1070, 20, 270, WHITE, false, true);
        }

        private void drawSetup(Canvas canvas) {
            drawFit(canvas, setting(KEY_EMPLOYER), 210, 418, 22, 236, WHITE, false, false);
            drawFit(canvas, setting(KEY_ROSTER_SITE),
                    210, 462, 22, 236, WHITE, false, false);
            drawFit(canvas, setting(KEY_ROLE), 210, 505, 22, 236, WHITE, false, false);
            drawFit(canvas, setting(KEY_PAY_FREQUENCY), 688, 419, 21, 205, WHITE, false, false);
            drawFit(canvas, setting(KEY_PAYDAY_DAY), 688, 464, 21, 205, WHITE, false, false);
            drawFit(canvas, setting(KEY_PERIOD_ANCHOR), 688, 507, 19, 180, WHITE, false, false);

            drawFit(canvas, rateSetting(KEY_BASE_CENTS), 250, 660, 21, 194, WHITE, false, false);
            drawFit(canvas, rateSetting(KEY_OVERTIME_CENTS), 250, 704, 21, 194, WHITE, false, false);
            drawFit(canvas, rateSetting(KEY_DOUBLE_CENTS), 250, 748, 21, 194, WHITE, false, false);
            drawFit(canvas, rateSetting(KEY_SATURDAY_CENTS), 710, 660, 21, 198, WHITE, false, false);
            drawFit(canvas, rateSetting(KEY_SUNDAY_CENTS), 710, 704, 21, 198, WHITE, false, false);
            drawFit(canvas, rateSetting(KEY_HOLIDAY_CENTS), 710, 748, 21, 198, WHITE, false, false);

            drawFit(canvas, setting(KEY_STANDARD_HOURS), 307, 900, 20, 132, WHITE, false, false);
            drawFit(canvas, setting(KEY_DEFAULT_BREAK_MINUTES), 307, 945, 20, 132, WHITE, false, false);
            drawFit(canvas, setting("auto_break"), 307, 986, 20, 132, WHITE, false, false);
            drawFit(canvas, breakPolicyText(), 520, 934, 18, 390, WHITE, false, false);

            // Overlay only the old overtime labels, retaining the approved PNG and input outlines.
            shapePaint.setStyle(Paint.Style.FILL);
            shapePaint.setColor(Color.BLACK);
            canvas.drawRect(22, 1110, 296, 1240, shapePaint);
            drawFit(canvas, "Daily overtime after (hrs):", 30, 1137, 25, 260, WHITE, true, false);
            drawFit(canvas, "Double time after (OT hrs):", 30, 1178, 25, 260, WHITE, true, false);
            drawFit(canvas, "Weekly overtime after (hrs):", 30, 1220, 25, 260, WHITE, true, false);
            drawFit(canvas, setting(KEY_OT_AFTER), 308, 1137, 20, 133, WHITE, false, false);
            drawFit(canvas, setting(KEY_DOUBLE_AFTER_OT), 308, 1178, 20, 133, WHITE, false, false);
            drawFit(canvas, setting(KEY_OT_WEEKLY), 308, 1220, 20, 133, WHITE, false, false);
            drawPreferenceCheck(canvas, "24_hour", 536, 1131);
            drawPreferenceCheck(canvas, KEY_SHOW_GROSS, 536, 1170);
            drawPreferenceCheck(canvas, KEY_SHOW_WAGE_PER_SHIFT, 536, 1209);
            // The right-hand SETUP button outline is part of the existing artwork.
            drawFit(canvas, "SAVE", 777, 1339, 28, 250, WHITE, true, true);
        }

        private void drawPreferenceCheck(Canvas canvas, String key, float x, float y) {
            if (!booleanSetting(key)) {
                return;
            }
            shapePaint.setColor(WHITE);
            shapePaint.setStrokeWidth(4f);
            shapePaint.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(x - 8, y, x - 2, y + 6, shapePaint);
            canvas.drawLine(x - 2, y + 6, x + 9, y - 8, shapePaint);
            shapePaint.setStrokeCap(Paint.Cap.BUTT);
        }

        private void drawMetric(Canvas canvas, String label, float x, float baseline, String value) {
            drawFit(canvas, value, x, baseline + 30, value.length() > 19 ? 17 : 23,
                    280, WHITE, true, false);
        }

        private void drawPeriodLabel(Canvas canvas, PeriodSummary summary) {
            String label = summary.configured
                    ? new SimpleDateFormat("d MMM", Locale.getDefault()).format(new Date(summary.start))
                    + " - " + new SimpleDateFormat("d MMM yyyy", Locale.getDefault())
                    .format(new Date(summary.end - 1))
                    : "SET PAY PERIOD IN SETUP";
            drawFit(canvas, label, WIDTH / 2f, 375, 28, 610,
                    summary.configured ? WHITE : MUTED, true, true);
        }

        private void drawFit(Canvas canvas, String value, float x, float baseline,
                             float size, float maxWidth, int color, boolean bold,
                             boolean centered) {
            textPaint.setColor(color);
            textPaint.setTextSize(size);
            textPaint.setTypeface(Typeface.create("sans-serif-condensed",
                    bold ? Typeface.BOLD : Typeface.NORMAL));
            textPaint.setTextAlign(centered ? Paint.Align.CENTER : Paint.Align.LEFT);
            if (textPaint.measureText(value) > maxWidth) {
                textPaint.setTextSize(size * maxWidth / textPaint.measureText(value));
            }
            canvas.drawText(value, x, baseline, textPaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            float imageX = (event.getX() - offsetX) / scale;
            float imageY = (event.getY() - offsetY) / scale;
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                downTarget = targetAt(imageX, imageY);
                return downTarget != 0;
            }
            if (event.getAction() == MotionEvent.ACTION_UP) {
                int target = targetAt(imageX, imageY);
                if (target != 0 && target == downTarget) {
                    performClick();
                    onScreenTap(imageX, imageY);
                }
                downTarget = 0;
                return true;
            }
            if (event.getAction() == MotionEvent.ACTION_CANCEL) {
                downTarget = 0;
                return true;
            }
            return true;
        }

        private int targetAt(float x, float y) {
            if (y >= 1370 && y <= 1555 && x >= 10 && x <= 935) {
                return 4;
            }
            switch (screen) {
                case SCREEN_HOME:
                    if (y >= 285 && y <= 430) {
                        return 1;
                    }
                    if (y >= 710 && y <= 850 && x >= 10 && x <= 935) {
                        if (x >= 630 && shiftStart == 0) {
                            return 0;
                        }
                        if (x >= 330 && x < 630 && shiftStart == 0) {
                            return 0;
                        }
                        return 1;
                    }
                    return 0;
                case SCREEN_ROSTER:
                    return (y >= 400 && y <= 490)
                            || (y >= 535 && y <= 960)
                            || (y >= 1005 && y <= 1120) ? 1 : 0;
                case SCREEN_HOURS:
                    return (y >= 318 && y <= 410)
                            || (y >= 875 && y <= 1168)
                            || (y >= 1180 && y <= 1395) ? 1 : 0;
                case SCREEN_PAY:
                    return (y >= 315 && y <= 410)
                            || (y >= 420 && y <= 795)
                            || (y >= 1240 && y <= 1367) ? 1 : 0;
                case SCREEN_SETUP:
                    return y >= 330 && y <= 1380 ? 1 : 0;
                default:
                    return 0;
            }
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private final class ShiftStore extends SQLiteOpenHelper {
        private static final String DATABASE = "shiftmate.db";
        private static final int VERSION = 3;

        ShiftStore(Context context) {
            super(context, DATABASE, null, VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            createShiftTables(db);
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 2) {
                createBreakTable(db);
            }
            if (oldVersion < 3) {
                createRosterTable(db);
            }
        }

        private void createShiftTables(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE shifts ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "start_millis INTEGER NOT NULL,"
                    + "end_millis INTEGER NOT NULL,"
                    + "unpaid_millis INTEGER NOT NULL,"
                    + "paid_millis INTEGER NOT NULL)");
            createBreakTable(db);
            createRosterTable(db);
        }

        private void createRosterTable(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE rosters ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "date TEXT NOT NULL UNIQUE,"
                    + "site TEXT NOT NULL,"
                    + "start_time TEXT NOT NULL,"
                    + "finish_time TEXT NOT NULL,"
                    + "rest INTEGER NOT NULL)");
        }

        private void createBreakTable(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE breaks ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "shift_id INTEGER NOT NULL,"
                    + "start_millis INTEGER NOT NULL,"
                    + "end_millis INTEGER NOT NULL,"
                    + "paid INTEGER NOT NULL)");
        }

        void saveShift(long start, long end, long unpaid, long paid,
                       List<BreakPeriod> breaks) {
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                android.content.ContentValues shift = new android.content.ContentValues();
                shift.put("start_millis", start);
                shift.put("end_millis", end);
                shift.put("unpaid_millis", unpaid);
                shift.put("paid_millis", paid);
                long id = db.insertOrThrow("shifts", null, shift);
                for (BreakPeriod period : breaks) {
                    android.content.ContentValues item = new android.content.ContentValues();
                    item.put("shift_id", id);
                    item.put("start_millis", period.start);
                    item.put("end_millis", period.end);
                    item.put("paid", period.paid ? 1 : 0);
                    db.insertOrThrow("breaks", null, item);
                }
                db.setTransactionSuccessful();
            } finally {
                db.endTransaction();
            }
        }

        long paidMillisInRange(long rangeStart, long rangeEnd) {
            SQLiteDatabase db = getReadableDatabase();
            long total = 0;
            try (Cursor cursor = db.rawQuery(
                    "SELECT id,start_millis,end_millis,unpaid_millis "
                            + "FROM shifts WHERE start_millis < ? AND end_millis > ?",
                    new String[]{String.valueOf(rangeEnd), String.valueOf(rangeStart)})) {
                while (cursor.moveToNext()) {
                    long id = cursor.getLong(0);
                    long start = cursor.getLong(1);
                    long end = cursor.getLong(2);
                    long overlapStart = Math.max(rangeStart, start);
                    long overlapEnd = Math.min(rangeEnd, end);
                    long unpaid = unpaidOverlap(id, overlapStart, overlapEnd,
                            cursor.getLong(3), start, end);
                    total += Math.max(0, overlapEnd - overlapStart - unpaid);
                }
            }
            return total;
        }

        private long unpaidOverlap(long shiftId, long rangeStart, long rangeEnd,
                                   long totalUnpaid, long shiftStart, long shiftEnd) {
            SQLiteDatabase db = getReadableDatabase();
            long result = 0;
            boolean hasBreakRows;
            try (Cursor cursor = db.rawQuery(
                    "SELECT COUNT(*) FROM breaks WHERE shift_id=?",
                    new String[]{String.valueOf(shiftId)})) {
                hasBreakRows = cursor.moveToFirst() && cursor.getLong(0) > 0;
            }
            try (Cursor cursor = db.rawQuery(
                    "SELECT start_millis,end_millis FROM breaks "
                            + "WHERE shift_id=? AND paid=0 AND start_millis < ? AND end_millis > ?",
                    new String[]{String.valueOf(shiftId), String.valueOf(rangeEnd),
                            String.valueOf(rangeStart)})) {
                while (cursor.moveToNext()) {
                    result += Math.max(0,
                            Math.min(rangeEnd, cursor.getLong(1))
                                    - Math.max(rangeStart, cursor.getLong(0)));
                }
            }
            if (!hasBreakRows && totalUnpaid > 0) {
                long wallTime = shiftEnd - shiftStart;
                if (wallTime > 0) {
                    result = totalUnpaid * (rangeEnd - rangeStart) / wallTime;
                }
            }
            return result;
        }

        List<ShiftRecord> getShifts() {
            ArrayList<ShiftRecord> results = new ArrayList<>();
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor cursor = db.rawQuery(
                    "SELECT id,start_millis,end_millis,unpaid_millis,paid_millis "
                            + "FROM shifts ORDER BY start_millis DESC", null)) {
                while (cursor.moveToNext()) {
                    results.add(new ShiftRecord(cursor.getLong(0), cursor.getLong(1),
                            cursor.getLong(2), cursor.getLong(3), cursor.getLong(4)));
                }
            }
            return results;
        }

        List<ShiftRecord> getShiftsBetween(long rangeStart, long rangeEnd) {
            ArrayList<ShiftRecord> results = new ArrayList<>();
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor cursor = db.rawQuery(
                    "SELECT id,start_millis,end_millis,unpaid_millis,paid_millis "
                            + "FROM shifts WHERE start_millis < ? AND end_millis > ? "
                            + "ORDER BY start_millis ASC",
                    new String[]{String.valueOf(rangeEnd), String.valueOf(rangeStart)})) {
                while (cursor.moveToNext()) {
                    results.add(new ShiftRecord(cursor.getLong(0), cursor.getLong(1),
                            cursor.getLong(2), cursor.getLong(3), cursor.getLong(4)));
                }
            }
            return results;
        }

        long breakMillisInRange(long rangeStart, long rangeEnd) {
            SQLiteDatabase db = getReadableDatabase();
            long total = 0;
            try (Cursor cursor = db.rawQuery(
                    "SELECT start_millis,end_millis FROM breaks "
                            + "WHERE start_millis < ? AND end_millis > ?",
                    new String[]{String.valueOf(rangeEnd), String.valueOf(rangeStart)})) {
                while (cursor.moveToNext()) {
                    total += overlap(rangeStart, rangeEnd,
                            cursor.getLong(0), cursor.getLong(1));
                }
            }
            return total;
        }

        void saveRoster(LocalDate date, String site, String startTime,
                        String finishTime, boolean rest) {
            SQLiteDatabase db = getWritableDatabase();
            android.content.ContentValues values = new android.content.ContentValues();
            values.put("date", date.toString());
            values.put("site", site);
            values.put("start_time", startTime);
            values.put("finish_time", finishTime);
            values.put("rest", rest ? 1 : 0);
            db.insertWithOnConflict("rosters", null, values,
                    SQLiteDatabase.CONFLICT_REPLACE);
        }

        RosterEntry rosterFor(LocalDate date) {
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor cursor = db.rawQuery(
                    "SELECT date,site,start_time,finish_time,rest "
                            + "FROM rosters WHERE date=?",
                    new String[]{date.toString()})) {
                if (cursor.moveToFirst()) {
                    return new RosterEntry(LocalDate.parse(cursor.getString(0)),
                            cursor.getString(1), cursor.getString(2),
                            cursor.getString(3), cursor.getInt(4) != 0);
                }
            }
            return null;
        }

        List<RosterEntry> rostersBetween(LocalDate start, LocalDate end) {
            ArrayList<RosterEntry> entries = new ArrayList<>();
            SQLiteDatabase db = getReadableDatabase();
            try (Cursor cursor = db.rawQuery(
                    "SELECT date,site,start_time,finish_time,rest "
                            + "FROM rosters WHERE date>=? AND date<=?",
                    new String[]{start.toString(), end.toString()})) {
                while (cursor.moveToNext()) {
                    entries.add(new RosterEntry(LocalDate.parse(cursor.getString(0)),
                            cursor.getString(1), cursor.getString(2),
                            cursor.getString(3), cursor.getInt(4) != 0));
                }
            }
            return entries;
        }

        boolean updateShift(long id, long start, long end) {
            if (end <= start) {
                return false;
            }
            SQLiteDatabase db = getWritableDatabase();
            long unpaid = 0;
            try (Cursor cursor = db.rawQuery(
                    "SELECT unpaid_millis FROM shifts WHERE id=?",
                    new String[]{String.valueOf(id)})) {
                if (!cursor.moveToFirst()) {
                    return false;
                }
                unpaid = cursor.getLong(0);
            }
            long detailedUnpaid = 0;
            boolean hasBreakRows = false;
            try (Cursor cursor = db.rawQuery(
                    "SELECT start_millis,end_millis,paid FROM breaks WHERE shift_id=?",
                    new String[]{String.valueOf(id)})) {
                while (cursor.moveToNext()) {
                    hasBreakRows = true;
                    if (cursor.getInt(2) == 0) {
                        detailedUnpaid += Math.max(0,
                                Math.min(end, cursor.getLong(1))
                                        - Math.max(start, cursor.getLong(0)));
                    }
                }
            }
            unpaid = hasBreakRows ? detailedUnpaid : Math.min(unpaid, end - start);
            android.content.ContentValues values = new android.content.ContentValues();
            values.put("start_millis", start);
            values.put("end_millis", end);
            values.put("unpaid_millis", unpaid);
            values.put("paid_millis", Math.max(0, end - start - unpaid));
            return db.update("shifts", values, "id=?",
                    new String[]{String.valueOf(id)}) == 1;
        }

        boolean deleteShift(long id) {
            SQLiteDatabase db = getWritableDatabase();
            db.beginTransaction();
            try {
                db.delete("breaks", "shift_id=?",
                        new String[]{String.valueOf(id)});
                int deleted = db.delete("shifts", "id=?",
                        new String[]{String.valueOf(id)});
                db.setTransactionSuccessful();
                return deleted == 1;
            } finally {
                db.endTransaction();
            }
        }
    }

}
