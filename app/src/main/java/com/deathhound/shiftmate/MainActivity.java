package com.deathhound.shiftmate;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.Context;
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
import java.text.DateFormat;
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

    private static final int WIDTH = 953;
    private static final int HEIGHT = 1650;
    private static final int WHITE = Color.WHITE;
    private static final int ORANGE = Color.rgb(255, 139, 0);
    private static final int GREEN = Color.rgb(0, 205, 60);
    private static final int GOLD = Color.rgb(255, 190, 0);
    private static final int GREY = Color.rgb(145, 145, 145);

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

    private void onHomeTap(float x, float y) {
        if (y >= 713 && y <= 837) {
            if (x >= 14 && x <= 324) {
                startShift();
            } else if (x >= 334 && x <= 624) {
                toggleBreak();
            } else if (x >= 633 && x <= 939) {
                confirmClockOut();
            }
            return;
        }
        if (y >= 1290 && y <= 1460) {
            if (x < 190) {
                home.invalidate();
            } else if (x < 382) {
                showRosterEditor();
            } else if (x < 580) {
                showShiftHistory();
            } else if (x < 770) {
                showPaySetup();
            } else {
                showSetup();
            }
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
        new AlertDialog.Builder(this)
                .setTitle("Break pay rule")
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
                .show();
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
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("End shift?")
                .setMessage("Clock off and save this shift?")
                .setPositiveButton("YES", (ignored, which) -> endShift())
                .setNegativeButton("NOT YET", null)
                .show();
        enlargeDialogButtons(dialog);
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
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Forgot to clock off?")
                    .setMessage("Your shift from yesterday is still running. Check the finish time in HOURS after ending it.")
                    .setPositiveButton("KEEP RUNNING", null)
                    .setNegativeButton("END SHIFT", (ignored, which) -> confirmClockOut())
                    .show();
            enlargeDialogButtons(dialog);
        }
    }

    private void showRosterEditor() {
        LinearLayout form = dialogForm();
        EditText site = input("Work site");
        EditText start = input("Roster start (e.g. 09:00)");
        EditText finish = input("Roster finish (e.g. 17:00)");
        EditText update = input("Roster update status / date");
        site.setText(rosterSite);
        start.setText(rosterStart);
        finish.setText(rosterFinish);
        update.setText(rosterUpdate);
        CheckBox rest = new CheckBox(this);
        rest.setText("REST DAY - NO SHIFT");
        rest.setTextColor(WHITE);
        rest.setTextSize(18);
        rest.setChecked(rosterRestDay);
        form.addView(site);
        form.addView(start);
        form.addView(finish);
        form.addView(rest);
        form.addView(update);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("TODAY'S ROSTER")
                .setView(form)
                .setPositiveButton("SAVE", (ignored, which) -> {
                    rosterSite = site.getText().toString().trim();
                    rosterStart = start.getText().toString().trim();
                    rosterFinish = finish.getText().toString().trim();
                    rosterRestDay = rest.isChecked();
                    rosterUpdate = update.getText().toString().trim();
                    rosterDate = LocalDate.now().toString();
                    saveRoster();
                    home.invalidate();
                })
                .setNegativeButton("CANCEL", null)
                .show();
        enlargeDialogButtons(dialog);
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
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("HOURS - tap a shift to edit")
                .setItems(labels, (ignored, index) -> showShiftOptions(shifts.get(index)))
                .setNegativeButton("CLOSE", null)
                .show();
        enlargeDialogButtons(dialog);
    }

    private void showShiftOptions(ShiftRecord shift) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Saved shift")
                .setItems(new String[]{"EDIT TIMES", "DELETE SHIFT"}, (ignored, choice) -> {
                    if (choice == 0) {
                        editShift(shift);
                    } else {
                        confirmDeleteShift(shift);
                    }
                })
                .setNegativeButton("CANCEL", null)
                .show();
        enlargeDialogButtons(dialog);
    }

    private void confirmDeleteShift(ShiftRecord shift) {
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Delete saved shift?")
                .setMessage("This permanently removes the shift and its break records.")
                .setPositiveButton("DELETE", (ignored, which) -> {
                    if (store.deleteShift(shift.id)) {
                        home.invalidate();
                        toast("Shift deleted.");
                    }
                })
                .setNegativeButton("KEEP", null)
                .show();
        enlargeDialogButtons(dialog);
    }

    private void editShift(ShiftRecord shift) {
        Calendar originalStart = Calendar.getInstance();
        originalStart.setTimeInMillis(shift.start);
        Calendar originalEnd = Calendar.getInstance();
        originalEnd.setTimeInMillis(shift.end);
        boolean use24Hour = DateFormat.is24HourFormat(this);

        TimePickerDialog startDialog = new TimePickerDialog(this,
                (TimePicker view, int hour, int minute) -> {
                    Calendar correctedStart = Calendar.getInstance();
                    correctedStart.setTimeInMillis(shift.start);
                    correctedStart.set(Calendar.HOUR_OF_DAY, hour);
                    correctedStart.set(Calendar.MINUTE, minute);
                    correctedStart.set(Calendar.SECOND, 0);
                    correctedStart.set(Calendar.MILLISECOND, 0);
                    TimePickerDialog finishDialog = new TimePickerDialog(this,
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
                    finishDialog.show();
                }, originalStart.get(Calendar.HOUR_OF_DAY),
                originalStart.get(Calendar.MINUTE), use24Hour);
        startDialog.setTitle("Correct start time");
        startDialog.show();
    }

    private void showPaySetup() {
        showSetup();
    }

    private void showSetup() {
        LinearLayout form = dialogForm();

        EditText rate = input("Base hourly rate (e.g. 30.00)");
        rate.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        int cents = getPreferences().getInt(KEY_BASE_CENTS, 0);
        if (cents > 0) {
            rate.setText(String.format(Locale.US, "%.2f", cents / 100d));
        }

        EditText anchor = input("Pay period start date (YYYY-MM-DD)");
        anchor.setInputType(InputType.TYPE_CLASS_DATETIME | InputType.TYPE_DATETIME_VARIATION_DATE);
        anchor.setText(getPreferences().getString(KEY_PERIOD_ANCHOR, ""));

        EditText days = input("Pay period length in days");
        days.setInputType(InputType.TYPE_CLASS_NUMBER);
        int savedDays = getPreferences().getInt(KEY_PERIOD_DAYS, 0);
        if (savedDays > 0) {
            days.setText(String.valueOf(savedDays));
        }

        Spinner breakPolicy = spinner(new String[]{
                "Break pay rule: not set", "Breaks are paid", "Breaks are unpaid"
        });
        if (breakPolicySet) {
            breakPolicy.setSelection(breaksPaid ? 1 : 2);
        }

        Spinner payMode = spinner(new String[]{
                "Estimate method: not set",
                "Base-rate-only estimate",
                "Penalty / overtime rates (not configured)"
        });
        String mode = getPreferences().getString(KEY_PAY_MODE, "");
        if ("BASE_ONLY".equals(mode)) {
            payMode.setSelection(1);
        } else if ("PENALTIES".equals(mode)) {
            payMode.setSelection(2);
        }

        TextView note = new TextView(this);
        note.setText("Penalty, overtime and weekend rates are not implemented. Select base-rate-only estimate only if approved.");
        note.setTextColor(MUTED);
        note.setTextSize(15);

        form.addView(rate);
        form.addView(anchor);
        form.addView(days);
        form.addView(breakPolicy);
        form.addView(payMode);
        form.addView(note);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("SETUP")
                .setView(form)
                .setPositiveButton("SAVE", null)
                .setNegativeButton("CANCEL", null)
                .create();
        dialog.setOnShowListener(ignored -> {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                try {
                    int rateCents = 0;
                    String rateValue = rate.getText().toString().trim();
                    if (!rateValue.isEmpty()) {
                        rateCents = new BigDecimal(rateValue).movePointRight(2)
                                .setScale(0, RoundingMode.HALF_UP).intValueExact();
                        if (rateCents < 0) {
                            throw new IllegalArgumentException();
                        }
                    }
                    String anchorValue = anchor.getText().toString().trim();
                    int periodDays = 0;
                    if (!anchorValue.isEmpty() || !days.getText().toString().trim().isEmpty()) {
                        LocalDate.parse(anchorValue);
                        periodDays = Integer.parseInt(days.getText().toString().trim());
                        if (periodDays < 1) {
                            throw new IllegalArgumentException();
                        }
                    }

                    String payModeValue = "";
                    if (payMode.getSelectedItemPosition() == 1) {
                        payModeValue = "BASE_ONLY";
                    } else if (payMode.getSelectedItemPosition() == 2) {
                        payModeValue = "PENALTIES";
                    }

                    android.content.SharedPreferences.Editor editor =
                            getPreferences().edit().putInt(KEY_BASE_CENTS, rateCents)
                                    .putString(KEY_PAY_MODE, payModeValue);
                    if (anchorValue.isEmpty() && periodDays == 0) {
                        editor.remove(KEY_PERIOD_ANCHOR).remove(KEY_PERIOD_DAYS);
                    } else {
                        editor.putString(KEY_PERIOD_ANCHOR, anchorValue)
                                .putInt(KEY_PERIOD_DAYS, periodDays);
                    }
                    editor.apply();

                    int breakSelection = breakPolicy.getSelectedItemPosition();
                    if (breakSelection > 0) {
                        setBreakPolicy(breakSelection == 1);
                    } else {
                        breakPolicySet = false;
                        breaksPaid = false;
                        getPreferences().edit()
                                .putBoolean(KEY_BREAK_POLICY_SET, false)
                                .remove(KEY_BREAK_PAID)
                                .apply();
                    }
                    home.invalidate();
                    dialog.dismiss();
                } catch (Exception exception) {
                    toast("Check the rate, period start date, and period length.");
                }
            });
        });
        dialog.show();
        enlargeDialogButtons(dialog);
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
        do {
            date.add(Calendar.DATE, 1);
        } while (date.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY);
        return new SimpleDateFormat("EEE d MMM yyyy", Locale.getDefault())
                .format(date.getTime());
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

    private LinearLayout dialogForm() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = dp(18);
        form.setPadding(padding, dp(8), padding, dp(8));
        return form;
    }

    private EditText input(String hint) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setTextSize(18);
        field.setSingleLine(true);
        return field;
    }

    private Spinner spinner(String[] options) {
        Spinner spinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, options);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(dp(54));
        return spinner;
    }

    private void enlargeDialogButtons(AlertDialog dialog) {
        for (int which : new int[]{AlertDialog.BUTTON_POSITIVE,
                AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL}) {
            android.widget.Button button = dialog.getButton(which);
            if (button != null) {
                button.setTextSize(18);
                button.setMinHeight(dp(56));
            }
        }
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

    private final class HomeCanvas extends View {
        private final Bitmap artwork;
        private final Paint imagePaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shapePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float scale = 1f;
        private float offsetX;
        private float offsetY;
        private int downTarget;

        HomeCanvas(Context context) {
            super(context);
            Bitmap decoded;
            try (java.io.InputStream input = getAssets().open("ShiftMate_HomeScreen.png")) {
                BitmapFactory.Options options = new BitmapFactory.Options();
                options.inScaled = false;
                decoded = BitmapFactory.decodeStream(input, null, options);
            } catch (java.io.IOException exception) {
                throw new IllegalStateException("Unable to load ShiftMate home artwork", exception);
            }
            if (decoded == null || decoded.getWidth() != WIDTH || decoded.getHeight() != HEIGHT) {
                throw new IllegalStateException("ShiftMate home artwork has unexpected dimensions");
            }
            artwork = decoded;
            setFocusable(true);
            setContentDescription("ShiftMate home. Tap Start, Break or End, or use the bottom navigation.");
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
            canvas.drawBitmap(artwork, 0, 0, imagePaint);
            drawLiveText(canvas);
            canvas.restore();
        }

        private void drawLiveText(Canvas canvas) {
            drawFit(canvas, "TODAY'S ROSTER", 202, 337, 38, 730, WHITE, true, false);
            drawFit(canvas, rosterLine(), 202, 385, 27, 716, WHITE, false, false);

            boolean running = shiftStart != 0;
            boolean onBreak = breakStart != 0;
            int statusColor = !running ? GREY : (onBreak ? GOLD : GREEN);
            shapePaint.setColor(statusColor);
            shapePaint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(319, 483, 16, shapePaint);
            shapePaint.setColor(WHITE);
            shapePaint.setStyle(Paint.Style.STROKE);
            shapePaint.setStrokeWidth(4);
            canvas.drawCircle(319, 483, 20, shapePaint);
            shapePaint.setStyle(Paint.Style.FILL);
            drawFit(canvas, onBreak ? "ON BREAK" : (running ? "SHIFT STATUS" : "NOT CLOCKED IN"),
                    367, 500, 35, 510, WHITE, true, false);
            drawFit(canvas, "SHIFT TIMER", 476, 542, 25, 500, WHITE, true, true);
            long elapsed = running
                    ? Math.max(0, System.currentTimeMillis() - shiftStart
                    - unpaidBreakMillis
                    - (breakStart != 0 && !activeBreakPaid
                    ? System.currentTimeMillis() - breakStart : 0))
                    : 0;
            drawFit(canvas, formatDuration(elapsed), 476, 600, 78, 650, WHITE, true, true);
            drawFit(canvas, "PAID SHIFT TIME", 476, 655, 34, 540, WHITE, true, true);

            if (!running) {
                shapePaint.setColor(Color.argb(150, 100, 100, 100));
                canvas.drawRoundRect(new RectF(635, 714, 937, 834),
                        20, 20, shapePaint);
            }

            long[] period = currentPeriod();
            long periodMillis = period == null ? 0
                    : store.paidMillisInRange(period[0], period[1]);
            if (period != null && running) {
                periodMillis += activePaidMillis(period[0], period[1],
                        System.currentTimeMillis());
            }

            drawFit(canvas, "FORTNIGHT HOURS", 168, 908, 31, 295, WHITE, true, false);
            String hours = period == null ? "SET PERIOD IN SETUP"
                    : String.format(Locale.getDefault(), "%.2f hours", periodMillis / 3600000d);
            drawFit(canvas, hours, 168, 959, period == null ? 20 : 29,
                    292, period == null ? MUTED : WHITE, true, false);

            drawFit(canvas, "EST. GROSS PAY", 649, 908, 31, 275, WHITE, true, false);
            int rateCents = getPreferences().getInt(KEY_BASE_CENTS, 0);
            String payMode = getPreferences().getString(KEY_PAY_MODE, "");
            String gross;
            int grossColor = WHITE;
            if (period == null) {
                gross = "SET PAY PERIOD";
                grossColor = MUTED;
            } else if (rateCents <= 0) {
                gross = "SET BASE RATE";
                grossColor = MUTED;
            } else if (!"BASE_ONLY".equals(payMode)) {
                gross = "ESTIMATE NOT CONFIGURED";
                grossColor = MUTED;
            } else {
                long cents = BigDecimal.valueOf(periodMillis)
                        .multiply(BigDecimal.valueOf(rateCents))
                        .divide(BigDecimal.valueOf(3600000), 0, RoundingMode.HALF_UP)
                        .longValue();
                gross = String.format(Locale.US, "$%.2f EST.", cents / 100d);
            }
            drawFit(canvas, gross, 649, 959, 28, 275, grossColor, true, false);

            drawFit(canvas, "NEXT PAYDAY", 228, 1053, 35, 670, WHITE, true, false);
            drawFit(canvas, paydayText(), 228, 1095, 28, 670, WHITE, false, false);

            drawFit(canvas, "ROSTER INTELLIGENCE", 229, 1191, 34, 670, WHITE, true, false);
            drawFit(canvas, "Bob Wolf \u2022 Roster import / status",
                    229, 1235, 27, 680, WHITE, false, false);
            String update = rosterUpdate.isEmpty()
                    ? "Awaiting roster update" : rosterUpdate;
            drawFit(canvas, update, 229, 1260, 20, 675, MUTED, false, false);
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
                    onHomeTap(imageX, imageY);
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
            if (y >= 713 && y <= 837) {
                if (x >= 14 && x <= 324) {
                    return 1;
                }
                if (x >= 334 && x <= 624 && shiftStart != 0) {
                    return 2;
                }
                if (x >= 633 && x <= 939 && shiftStart != 0) {
                    return 3;
                }
            }
            if (y >= 1290 && y <= 1460 && x >= 16 && x <= 937) {
                return 4;
            }
            return 0;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            return true;
        }
    }

    private final class ShiftStore extends SQLiteOpenHelper {
        private static final String DATABASE = "shiftmate.db";
        private static final int VERSION = 2;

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
        }

        private void createShiftTables(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE shifts ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "start_millis INTEGER NOT NULL,"
                    + "end_millis INTEGER NOT NULL,"
                    + "unpaid_millis INTEGER NOT NULL,"
                    + "paid_millis INTEGER NOT NULL)");
            createBreakTable(db);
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

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
