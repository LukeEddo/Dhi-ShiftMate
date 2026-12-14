package com.deathhound.shiftmate;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final String PREFERENCES = "shiftmate_state";
    private static final String KEY_SHIFT_START = "shift_start";
    private static final String KEY_BREAK_START = "break_start";
    private static final String KEY_UNPAID_BREAK_MILLIS = "unpaid_break_millis";
    private static final String KEY_BREAK_IS_PAID = "break_is_paid";
    private static final String KEY_LAST_SHIFT_MILLIS = "last_shift_millis";

    private static final int BLACK = Color.rgb(14, 14, 14);
    private static final int PANEL = Color.rgb(32, 32, 32);
    private static final int ORANGE = Color.rgb(255, 139, 0);
    private static final int WHITE = Color.WHITE;
    private static final int MUTED = Color.rgb(185, 185, 185);

    private final Handler handler = new Handler(Looper.getMainLooper());
    private long shiftStart;
    private long breakStart;
    private long unpaidBreakMillis;
    private long lastShiftMillis;
    private boolean breakIsPaid;

    private TextView statusView;
    private TextView timerView;
    private TextView breakView;
    private TextView lastShiftView;
    private Button shiftButton;
    private Button breakButton;
    private Button paidBreakButton;

    private final Runnable timer = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(BLACK);
        getWindow().setNavigationBarColor(BLACK);
        loadState();
        buildScreen();
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(timer);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(timer);
        super.onPause();
    }

    private void buildScreen() {
        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        scrollView.setBackgroundColor(BLACK);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(28), dp(24), dp(28));
        scrollView.addView(content);

        TextView title = text("DHI SHIFTMATE", 30, ORANGE, true);
        content.addView(title);
        content.addView(text("Your roster. Your hours. Your money.", 16, MUTED, false),
                marginParams(WRAP_CONTENT, WRAP_CONTENT, 0, 4, 0, 22));

        LinearLayout statusCard = new LinearLayout(this);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(dp(20), dp(20), dp(20), dp(20));
        statusCard.setBackgroundColor(PANEL);
        content.addView(statusCard, marginParams(MATCH_PARENT, WRAP_CONTENT, 0, 0, 0, 18));

        statusView = text("", 18, ORANGE, true);
        statusCard.addView(statusView);
        timerView = text("00:00:00", 42, WHITE, true);
        timerView.setGravity(Gravity.CENTER_HORIZONTAL);
        statusCard.addView(timerView, marginParams(MATCH_PARENT, WRAP_CONTENT, 0, 10, 0, 0));
        breakView = text("", 14, MUTED, false);
        breakView.setGravity(Gravity.CENTER_HORIZONTAL);
        statusCard.addView(breakView, marginParams(MATCH_PARENT, WRAP_CONTENT, 0, 8, 0, 0));

        shiftButton = button("");
        shiftButton.setOnClickListener(v -> toggleShift());
        content.addView(shiftButton, marginParams(MATCH_PARENT, dp(68), 0, 0, 0, 12));

        breakButton = button("");
        breakButton.setOnClickListener(v -> toggleBreak());
        content.addView(breakButton, marginParams(MATCH_PARENT, dp(60), 0, 0, 0, 8));

        paidBreakButton = button("");
        paidBreakButton.setTextSize(15);
        paidBreakButton.setBackgroundColor(PANEL);
        paidBreakButton.setOnClickListener(v -> {
            if (breakStart == 0) {
                breakIsPaid = !breakIsPaid;
                saveState();
                refresh();
            }
        });
        content.addView(paidBreakButton, marginParams(MATCH_PARENT, dp(54), 0, 0, 0, 22));

        TextView lastShiftHeading = text("LAST COMPLETED SHIFT", 14, ORANGE, true);
        content.addView(lastShiftHeading);
        lastShiftView = text("", 16, WHITE, false);
        content.addView(lastShiftView, marginParams(MATCH_PARENT, WRAP_CONTENT, 0, 8, 0, 26));

        TextView motto = text(
                "\"I'm not here coz I want to be, I'm here coz I need money to live.\"",
                14, MUTED, false);
        motto.setGravity(Gravity.CENTER);
        content.addView(motto);

        setContentView(scrollView);
    }

    private void toggleShift() {
        long now = System.currentTimeMillis();
        boolean clockingOut = shiftStart != 0;
        if (!clockingOut) {
            shiftStart = now;
            unpaidBreakMillis = 0;
            breakStart = 0;
        } else {
            if (breakStart != 0 && !breakIsPaid) {
                unpaidBreakMillis += now - breakStart;
            }
            lastShiftMillis = Math.max(0, now - shiftStart - unpaidBreakMillis);
            shiftStart = 0;
            breakStart = 0;
            breakIsPaid = false;
        }
        saveState();
        refresh();
        if (clockingOut) {
            Toast.makeText(this, "Fuck this, I'm going home! So long, suckers!",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void toggleBreak() {
        if (shiftStart == 0) {
            return;
        }
        long now = System.currentTimeMillis();
        if (breakStart == 0) {
            breakStart = now;
        } else {
            if (!breakIsPaid) {
                unpaidBreakMillis += now - breakStart;
            }
            breakStart = 0;
        }
        saveState();
        refresh();
    }

    private void refresh() {
        boolean onShift = shiftStart != 0;
        boolean onBreak = breakStart != 0;
        statusView.setText(onShift ? (onBreak ? "ON BREAK" : "SHIFT IN PROGRESS") : "NOT CLOCKED IN");
        shiftButton.setText(onShift ? "CLOCK OUT" : "CLOCK IN");
        shiftButton.setBackgroundColor(onShift ? Color.rgb(177, 52, 35) : ORANGE);
        breakButton.setText(onBreak ? "END BREAK" : "START BREAK");
        breakButton.setEnabled(onShift);
        breakButton.setAlpha(onShift ? 1f : 0.45f);
        paidBreakButton.setText("Break type: " + (breakIsPaid ? "PAID" : "UNPAID")
                + (onBreak ? "  |  locked during break" : "  |  tap to change"));
        paidBreakButton.setTextColor(breakIsPaid ? ORANGE : WHITE);
        paidBreakButton.setEnabled(!onBreak);

        if (onShift) {
            long elapsed = System.currentTimeMillis() - shiftStart - currentUnpaidBreakMillis();
            timerView.setText(formatDuration(Math.max(0, elapsed)));
            breakView.setText(onBreak
                    ? (breakIsPaid ? "Paid break in progress" : "Unpaid break in progress")
                    : "Elapsed time excludes unpaid breaks");
        } else {
            timerView.setText("00:00:00");
            breakView.setText("Clock in when your shift starts");
        }

        lastShiftView.setText(lastShiftMillis == 0
                ? "No completed shifts yet"
                : formatDuration(lastShiftMillis) + " paid working time");
    }

    private long currentUnpaidBreakMillis() {
        return unpaidBreakMillis + (breakStart != 0 && !breakIsPaid
                ? System.currentTimeMillis() - breakStart : 0);
    }

    private void loadState() {
        android.content.SharedPreferences preferences =
                getSharedPreferences(PREFERENCES, MODE_PRIVATE);
        shiftStart = preferences.getLong(KEY_SHIFT_START, 0);
        breakStart = preferences.getLong(KEY_BREAK_START, 0);
        unpaidBreakMillis = preferences.getLong(KEY_UNPAID_BREAK_MILLIS, 0);
        breakIsPaid = preferences.getBoolean(KEY_BREAK_IS_PAID, false);
        lastShiftMillis = preferences.getLong(KEY_LAST_SHIFT_MILLIS, 0);
    }

    private void saveState() {
        getSharedPreferences(PREFERENCES, MODE_PRIVATE).edit()
                .putLong(KEY_SHIFT_START, shiftStart)
                .putLong(KEY_BREAK_START, breakStart)
                .putLong(KEY_UNPAID_BREAK_MILLIS, unpaidBreakMillis)
                .putBoolean(KEY_BREAK_IS_PAID, breakIsPaid)
                .putLong(KEY_LAST_SHIFT_MILLIS, lastShiftMillis)
                .apply();
    }

    private String formatDuration(long millis) {
        long seconds = millis / 1000;
        long hours = seconds / 3600;
        long minutes = (seconds % 3600) / 60;
        long remainingSeconds = seconds % 60;
        return String.format(Locale.getDefault(), "%02d:%02d:%02d",
                hours, minutes, remainingSeconds);
    }

    private TextView text(String value, int sizeSp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextSize(18);
        button.setTextColor(WHITE);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return button;
    }

    private LinearLayout.LayoutParams marginParams(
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
}
