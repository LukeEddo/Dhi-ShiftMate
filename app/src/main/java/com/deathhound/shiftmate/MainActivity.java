package com.deathhound.shiftmate;

import android.app.Activity;
import android.app.AlertDialog;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Calendar;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String PREFS = "shiftmate_state";
    private static final String KEY_SHIFT_START = "shift_start";
    private static final String KEY_BREAK_START = "break_start";
    private static final String KEY_UNPAID_BREAK = "unpaid_break_millis";
    private static final String KEY_BREAK_PAID = "break_paid";
    private static final String KEY_BREAK_POLICY_SET = "break_policy_set";
    private static final String KEY_BASE_CENTS = "base_rate_cents";
    private static final String KEY_PERIOD_ANCHOR = "period_anchor";
    private static final String KEY_PERIOD_DAYS = "period_days";
    private static final String KEY_LAST_ROSTER_UPDATE = "last_roster_update";

    private static final int NAVY = Color.rgb(9, 20, 43);
    private static final int PANEL = Color.rgb(16, 31, 59);
    private static final int ORANGE = Color.rgb(255, 139, 0);
    private static final int WHITE = Color.WHITE;
    private static final int MUTED = Color.rgb(205, 210, 220);
    private static final int GREEN = Color.rgb(34, 157, 85);
    private static final int RED = Color.rgb(190, 57, 48);
    private static final int GREY = Color.rgb(95, 95, 95);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private ShiftStore store;
    private long shiftStart;
    private long breakStart;
    private long unpaidBreakMillis;
    private boolean breakPaid;
    private boolean breakPolicySet;
    private boolean forgottenWarningShown;

    private TextView statusView;
    private TextView timerView;
    private TextView todayRosterView;
    private TextView fortnightHoursView;
    private TextView grossPayView;
    private TextView nextPaydayView;
    private TextView rosterStatusView;
    private Button startButton;
    private Button breakButton;
    private Button endButton;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedState) {
        super.onCreate(savedState);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(NAVY);
        store = new ShiftStore(this);
        loadState();
        buildScreen();
        refresh();
        warnIfForgottenClockOff();
    }

    @Override
    protected void onResume() {
        super.onResume();
        forgottenWarningShown = false;
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        saveState();
        super.onPause();
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(NAVY);

        LinearLayout page = column(16);
        page.setPadding(dp(12), dp(16), dp(12), dp(12));

        TextView masthead = text("DHI  SHIFTMATE", 28, ORANGE, true);
        masthead.setGravity(Gravity.CENTER);
        page.addView(masthead);

        TextView motto = text(
                "\"I'm not here coz I want to be, I'm here coz I need money to live.\"",
                14, WHITE, false);
        motto.setGravity(Gravity.CENTER);
        page.addView(motto, margins(MATCH_PARENT, WRAP_CONTENT, 0, 4, 0, 12));

        todayRosterView = text("TODAY'S ROSTER\nNo shift recorded", 17, WHITE, true);
        page.addView(card(todayRosterView, 78), margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 10));

        LinearLayout statusCard = column(4);
        statusCard.setPadding(dp(14), dp(12), dp(14), dp(12));
        statusCard.setBackgroundColor(PANEL);
        statusCard.setMinimumHeight(dp(150));

        statusView = text("SHIFT STATUS", 17, MUTED, true);
        statusView.setGravity(Gravity.CENTER);
        statusCard.addView(statusView);
        timerView = text("00:00:00", 46, WHITE, true);
        timerView.setGravity(Gravity.CENTER);
        statusCard.addView(timerView);
        TextView paidLabel = text("PAID SHIFT TIME", 16, MUTED, true);
        paidLabel.setGravity(Gravity.CENTER);
        statusCard.addView(paidLabel);

        statusCard.setBackgroundResource(android.R.drawable.dialog_holo_dark_frame);
        page.addView(statusCard, margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 12));

        LinearLayout actionRow = row();
        startButton = actionButton("START", GREEN);
        breakButton = actionButton("☕ BREAK", ORANGE);
        endButton = actionButton("END", RED);
        startButton.setOnClickListener(v -> toggleShift());
        breakButton.setOnClickListener(v -> toggleBreak());
        endButton.setOnClickListener(v -> confirmClockOut());
        actionRow.addView(startButton, margins(0, dp(68), 0, 0, dp(6), 0));
        actionRow.addView(breakButton, margins(0, dp(68), dp(3), 0, dp(3), 0));
        actionRow.addView(endButton, margins(0, dp(68), dp(6), 0, 0, 0));
        page.addView(actionRow, margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 12));

        LinearLayout metricsRow = row();
        fortnightHoursView = text("0.00\nFORTNIGHT HOURS", 16, WHITE, true);
        grossPayView = text("$0.00\nEST. GROSS PAY", 16, WHITE, true);
        metricsRow.addView(metricCard(fortnightHoursView), margins(0, WRAP_CONTENT, 0, 0, dp(6), 0));
        metricsRow.addView(metricCard(grossPayView), margins(0, WRAP_CONTENT, dp(6), 0, 0, 0));
        page.addView(metricsRow, margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 10));

        nextPaydayView = text("NEXT PAYDAY\n" + paydayText(), 17, WHITE, true);
        page.addView(card(nextPaydayView, 68), margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 10));

        rosterStatusView = text(
                "ROSTER INTELLIGENCE\nBob Wolf - Roster import / status",
                15, WHITE, true);
        page.addView(card(rosterStatusView, 82), margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 12));

        page.addView(bottomNav(), margins(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 8));

        TextView approval = text("FAT THUMB APPROVED", 24, ORANGE, true);
        approval.setGravity(Gravity.CENTER);
        page.addView(approval);

        scroll.addView(page);
        setContentView(scroll);
    }

    private LinearLayout card(TextView content, int heightDp) {
        LinearLayout card = column(4);
        card.setMinimumHeight(dp(heightDp));
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(16), dp(10), dp(16), dp(10));
        card.setBackgroundResource(android.R.drawable.dialog_holo_dark_frame);
        card.addView(content);
        return card;
    }

    private LinearLayout metricCard(TextView content) {
        LinearLayout card = column(4);
        card.setMinimumHeight(dp(78));
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        card.setBackgroundResource(android.R.drawable.dialog_holo_dark_frame);
        card.addView(content);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, WRAP_CONTENT, 1);
        card.setLayoutParams(params);
        content.setGravity(Gravity.CENTER);
        return card;
    }

    private void toggleShift() {
        long now = System.currentTimeMillis();
        if (shiftStart == 0) {
            shiftStart = now;
            unpaidBreakMillis = 0;
            breakStart = 0;
            breakPaid = false;
            saveState();
            refresh();
        }
    }

    private void toggleBreak() {
        if (shiftStart == 0) {
            Toast.makeText(this, "START a shift before taking a break.", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!breakPolicySet) {
            askBreakPolicy();
            return;
        }
        long now = System.currentTimeMillis();
        if (breakStart == 0) {
            breakStart = now;
        } else {
            if (!breakPaid) {
                unpaidBreakMillis += now - breakStart;
            }
            breakStart = 0;
        }
        saveState();
        refresh();
    }

    private void askBreakPolicy() {
        new AlertDialog.Builder(this)
                .setTitle("Break type")
                .setMessage("Are breaks paid or unpaid?")
                .setCancelable(true)
                .setPositiveButton("PAID", (dialog, which) -> setBreakPolicy(true))
                .setNegativeButton("UNPAID", (dialog, which) -> setBreakPolicy(false))
                .setNeutralButton("NOT YET", null)
                .show();
    }

    private void setBreakPolicy(boolean paid) {
        breakPaid = paid;
        breakPolicySet = true;
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putBoolean(KEY_BREAK_PAID, paid)
                .putBoolean(KEY_BREAK_POLICY_SET, true)
                .apply();
        toggleBreak();
    }

    private void confirmClockOut() {
        if (shiftStart == 0) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("End shift?")
                .setMessage("Clock off and save this shift?")
                .setPositiveButton("YES", (dialog, which) -> endShift())
                .setNegativeButton("NOT YET", null)
                .show();
    }

    private void endShift() {
        if (shiftStart == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        long unpaid = unpaidBreakMillis;
        if (breakStart != 0 && !breakPaid) {
            unpaid += now - breakStart;
        }
        long paid = Math.max(0, now - shiftStart - unpaid);
        store.saveShift(shiftStart, now, unpaid, paid);

        shiftStart = 0;
        breakStart = 0;
        unpaidBreakMillis = 0;
        breakPaid = false;
        saveState();
        refresh();
        Toast.makeText(this,
                "Fuck this, I'm going home! So long, suckers!",
                Toast.LENGTH_LONG).show();
    }

    private void refresh() {
        boolean running = shiftStart != 0;
        boolean onBreak = breakStart != 0;

        statusView.setText(onBreak ? "ON BREAK" : (running ? "SHIFT IN PROGRESS" : "NOT CLOCKED IN"));
        timerView.setText(formatDuration(running
                ? paidElapsed(System.currentTimeMillis())
                : 0));

        startButton.setText(running ? "STARTED" : "START");
        startButton.setEnabled(!running);
        startButton.setAlpha(running ? 0.55f : 1f);

        breakButton.setEnabled(running);
        breakButton.setText(onBreak ? "RESUME" : "☕ BREAK");
        breakButton.setAlpha(running ? 1f : 0.55f);

        endButton.setEnabled(running);
        endButton.setBackgroundColor(running ? RED : GREY);
        endButton.setAlpha(running ? 1f : 0.55f);

        long[] period = currentPeriod();
        long paidMillis = store.paidMillisInRange(period[0], period[1]);
        if (shiftStart != 0 && shiftStart < period[1]) {
            paidMillis += paidElapsed(System.currentTimeMillis());
        }
        double hours = paidMillis / 3600000d;
        fortnightHoursView.setText(String.format(Locale.getDefault(),
                "%.2f\nFORTNIGHT HOURS", hours));

        int cents = baseRateCents();
        long centsAmount = BigDecimal.valueOf(paidMillis)
                .divide(BigDecimal.valueOf(3600000), 10, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(cents))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        grossPayView.setText(String.format(Locale.US,
                "$%.2f EST.\nEST. GROSS PAY", centsAmount / 100d));

        nextPaydayView.setText("NEXT PAYDAY\n" + paydayText());
        String update = getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_LAST_ROSTER_UPDATE, "Awaiting Bob Wolf roster update");
        rosterStatusView.setText("ROSTER INTELLIGENCE\nBob Wolf - Roster import / status\n" + update);
        todayRosterView.setText(running
                ? "TODAY'S ROSTER\nShift active"
                : "TODAY'S ROSTER\nNo shift recorded");
    }

    private void warnIfForgottenClockOff() {
        if (forgottenWarningShown || shiftStart == 0) {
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
            forgottenWarningShown = true;
            new AlertDialog.Builder(this)
                    .setTitle("Forgot to clock off?")
                    .setMessage("This shift is still running from yesterday. Continue it or end and edit the time.")
                    .setPositiveButton("CONTINUE", null)
                    .setNegativeButton("END NOW", (dialog, which) -> confirmClockOut())
                    .show();
        }
    }

    private void showSetup() {
        LinearLayout layout = column(8);
        layout.setPadding(dp(20), dp(12), dp(20), dp(12));

        EditText rate = editText("Base hourly rate, for example 30.00");
        int cents = baseRateCents();
        rate.setText(cents == 0 ? "" : String.format(Locale.US, "%.2f", cents / 100d));

        EditText periodDays = editText("Fortnight length in days");
        periodDays.setInputType(InputType.TYPE_CLASS_NUMBER);
        periodDays.setText(String.valueOf(getSharedPreferences(PREFS, MODE_PRIVATE)
                .getInt(KEY_PERIOD_DAYS, 14)));

        layout.addView(rate);
        layout.addView(periodDays);

        new AlertDialog.Builder(this)
                .setTitle("SETUP")
                .setView(layout)
                .setPositiveButton("SAVE", (dialog, which) -> {
                    try {
                        BigDecimal dollars = new BigDecimal(rate.getText().toString().trim());
                        int centsValue = dollars.movePointRight(2)
                                .setScale(0, RoundingMode.HALF_UP).intValue();
                        int days = Integer.parseInt(periodDays.getText().toString().trim());
                        if (centsValue < 0 || days < 1) {
                            throw new NumberFormatException();
                        }
                        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                                .putInt(KEY_BASE_CENTS, centsValue)
                                .putInt(KEY_PERIOD_DAYS, days)
                                .apply();
                        refresh();
                    } catch (Exception exception) {
                        Toast.makeText(this, "Enter a valid rate and period.", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("CANCEL", null)
                .show();
    }

    private LinearLayout bottomNav() {
        LinearLayout nav = row();
        String[] labels = {"HOME", "ROSTER", "HOURS", "PAY", "SETUP"};
        for (String label : labels) {
            Button button = new Button(this);
            button.setText(label);
            button.setTextSize(11);
            button.setTextColor(label.equals("HOME") ? ORANGE : WHITE);
            button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            button.setAllCaps(true);
            button.setBackgroundColor(PANEL);
            button.setOnClickListener(v -> {
                if (label.equals("SETUP")) {
                    showSetup();
                } else if (!label.equals("HOME")) {
                    Toast.makeText(this, label + " screen: ready for SDJ layout", Toast.LENGTH_SHORT).show();
                }
            });
            nav.addView(button, margins(0, dp(62), dp(2), 0, dp(2), 0));
        }
        return nav;
    }

    private long paidElapsed(long now) {
        long excluded = unpaidBreakMillis
                + (breakStart != 0 && !breakPaid ? now - breakStart : 0);
        return Math.max(0, now - shiftStart - excluded);
    }

    private int baseRateCents() {
        return getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_BASE_CENTS, 0);
    }

    private long[] currentPeriod() {
        int days = getSharedPreferences(PREFS, MODE_PRIVATE).getInt(KEY_PERIOD_DAYS, 14);
        Calendar now = Calendar.getInstance();
        now.set(Calendar.HOUR_OF_DAY, 0);
        now.set(Calendar.MINUTE, 0);
        now.set(Calendar.SECOND, 0);
        now.set(Calendar.MILLISECOND, 0);

        while (now.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY) {
            now.add(Calendar.DATE, -1);
        }
        long end = now.getTimeInMillis();
        long start = now.getTimeInMillis();
        now.setTimeInMillis(end);
        now.add(Calendar.DATE, -days);
        start = now.getTimeInMillis();
        return new long[]{start, end};
    }

    private String paydayText() {
        Calendar date = Calendar.getInstance();
        date.set(Calendar.HOUR_OF_DAY, 0);
        date.set(Calendar.MINUTE, 0);
        date.set(Calendar.SECOND, 0);
        date.set(Calendar.MILLISECOND, 0);
        while (date.get(Calendar.DAY_OF_WEEK) != Calendar.WEDNESDAY
                || date.getTimeInMillis() <= System.currentTimeMillis()) {
            date.add(Calendar.DATE, 1);
        }
        return String.format(Locale.getDefault(), "%02d/%02d/%04d",
                date.get(Calendar.DATE), date.get(Calendar.MONTH) + 1,
                date.get(Calendar.YEAR));
    }

    private void loadState() {
        android.content.SharedPreferences prefs =
                getSharedPreferences(PREFS, MODE_PRIVATE);
        shiftStart = prefs.getLong(KEY_SHIFT_START, 0);
        breakStart = prefs.getLong(KEY_BREAK_START, 0);
        unpaidBreakMillis = prefs.getLong(KEY_UNPAID_BREAK, 0);
        breakPaid = prefs.getBoolean(KEY_BREAK_PAID, false);
        breakPolicySet = prefs.getBoolean(KEY_BREAK_POLICY_SET, false);
    }

    private void saveState() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putLong(KEY_SHIFT_START, shiftStart)
                .putLong(KEY_BREAK_START, breakStart)
                .putLong(KEY_UNPAID_BREAK, unpaidBreakMillis)
                .apply();
    }

    private String formatDuration(long millis) {
        long seconds = millis / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long remaining = seconds % 60;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
                hours, minutes, remaining);
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        view.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return view;
    }

    private EditText editText(String hint) {
        EditText view = new EditText(this);
        view.setHint(hint);
        view.setTextSize(18);
        view.setTextColor(WHITE);
        view.setHintTextColor(MUTED);
        view.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        return view;
    }

    private Button actionButton(String label, int color) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(20);
        button.setTextColor(WHITE);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setAllCaps(true);
        button.setBackgroundColor(color);
        LinearLayout.LayoutParams params =
                new LinearLayout.LayoutParams(0, dp(68), 1);
        button.setLayoutParams(params);
        return button;
    }

    private LinearLayout row() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.HORIZONTAL);
        layout.setWeightSum(3);
        return layout;
    }

    private LinearLayout column(int weightSum) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setWeightSum(weightSum);
        return layout;
    }

    private LinearLayout.LayoutParams margins(
            int width, int height, int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(width, height);
        params.setMargins(dp(left), dp(top), dp(right), dp(bottom));
        return params;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static final int MATCH_PARENT = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP_CONTENT = LinearLayout.LayoutParams.WRAP_CONTENT;

    private static class ShiftStore extends SQLiteOpenHelper {
        private static final String DATABASE = "shiftmate.db";
        private static final int VERSION = 1;

        ShiftStore(Activity context) {
            super(context, DATABASE, null, VERSION);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE shifts ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "start_millis INTEGER NOT NULL,"
                    + "end_millis INTEGER NOT NULL,"
                    + "unpaid_millis INTEGER NOT NULL,"
                    + "paid_millis INTEGER NOT NULL)");
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        }

        void saveShift(long start, long end, long unpaid, long paid) {
            SQLiteDatabase db = getWritableDatabase();
            db.execSQL("INSERT INTO shifts(start_millis,end_millis,unpaid_millis,paid_millis)"
                            + " VALUES(?,?,?,?)",
                    new Object[]{start, end, unpaid, paid});
        }

        long paidMillisInRange(long start, long end) {
            SQLiteDatabase db = getReadableDatabase();
            long total = 0;
            try (Cursor cursor = db.rawQuery(
                    "SELECT start_millis,end_millis,paid_millis FROM shifts "
                            + "WHERE start_millis < ? AND end_millis > ?",
                    new String[]{String.valueOf(end), String.valueOf(start)})) {
                while (cursor.moveToNext()) {
                    long shiftStart = cursor.getLong(0);
                    long shiftEnd = cursor.getLong(1);
                    long paid = cursor.getLong(2);
                    long overlapStart = Math.max(start, shiftStart);
                    long overlapEnd = Math.min(end, shiftEnd);
                    if (overlapEnd > overlapStart) {
                        long wallClock = shiftEnd - shiftStart;
                        if (wallClock > 0) {
                            total += paid * (overlapEnd - overlapStart) / wallClock;
                        }
                    }
                }
            }
            return total;
        }
    }
}
