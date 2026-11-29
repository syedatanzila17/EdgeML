package com.tanzila.autoplayer;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/** Settings screen. All controls are built in code, so no layout files are needed. */
public class MainActivity extends Activity {

    static final String PREFS = "autoplayer";
    static final String K_INTERVAL = "interval_ms";
    static final String K_LOOPS = "loops";
    static final String K_HUMAN = "humanize";
    static final String K_STEPS = "steps";

    private TextView status;
    private EditText interval, loops;
    private CheckBox humanize;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        int pad = dp(20);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);
        root.setBackgroundColor(Color.parseColor("#F5F3EE"));

        TextView title = text("AutoPlayer", 30, true);
        root.addView(title);
        root.addView(text("Plays your games for you: place tap or swipe points over any game and AutoPlayer repeats them in a loop.", 15, false));

        status = text("", 15, true);
        status.setPadding(0, dp(16), 0, dp(8));
        root.addView(status);

        Button enable = button("1. Turn on AutoPlayer (Accessibility)");
        enable.setOnClickListener(v -> {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            Toast.makeText(this, "Open 'Installed apps' or 'Downloaded apps' > AutoPlayer > turn ON", Toast.LENGTH_LONG).show();
        });
        root.addView(enable);

        root.addView(label("Delay between actions (milliseconds)"));
        interval = number(String.valueOf(p.getInt(K_INTERVAL, 500)));
        root.addView(interval);

        root.addView(label("How many rounds (0 = keep playing until you stop)"));
        loops = number(String.valueOf(p.getInt(K_LOOPS, 0)));
        root.addView(loops);

        humanize = new CheckBox(this);
        humanize.setText("Play like a human (small random changes in position and timing)");
        humanize.setTextSize(15);
        humanize.setChecked(p.getBoolean(K_HUMAN, true));
        humanize.setPadding(0, dp(8), 0, dp(8));
        root.addView(humanize);

        Button start = button("2. Show floating controls");
        start.setOnClickListener(v -> {
            save();
            AutoPlayService s = AutoPlayService.instance;
            if (s == null) {
                Toast.makeText(this, "First turn on AutoPlayer in Accessibility (step 1).", Toast.LENGTH_LONG).show();
                return;
            }
            s.showOverlay();
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
            Toast.makeText(this, "Now open your game and use the floating panel.", Toast.LENGTH_LONG).show();
        });
        root.addView(start);

        TextView help = text(
                "How to use\n" +
                "• Open your game.\n" +
                "• Tap  +T  to add a tap point. Drag the numbered circle to where the game needs a tap.\n" +
                "• Tap  +S  to add a swipe. Drag the S (start) and E (end) circles.\n" +
                "• Points play in number order, again and again.\n" +
                "• Tap  ▶  to start playing,  ■  to stop.  −  removes the last point,  ✕  hides the panel.\n" +
                "• Your points are saved for next time.\n\n" +
                "Note: some online games ban accounts that use auto-play tools. Use it on offline or casual games if you're unsure.",
                14, false);
        help.setPadding(0, dp(20), 0, 0);
        root.addView(help);

        ScrollView sv = new ScrollView(this);
        sv.addView(root);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        boolean on = AutoPlayService.instance != null;
        status.setText(on ? "✔ AutoPlayer is ON" : "✘ AutoPlayer is OFF: do step 1");
        status.setTextColor(on ? Color.parseColor("#1B7F3B") : Color.parseColor("#B3261E"));
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    private void save() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt(K_INTERVAL, clamp(parse(interval, 500), 30, 600000))
                .putInt(K_LOOPS, clamp(parse(loops, 0), 0, 1000000))
                .putBoolean(K_HUMAN, humanize.isChecked())
                .apply();
    }

    private static int parse(EditText e, int def) {
        try { return Integer.parseInt(e.getText().toString().trim()); } catch (Exception ex) { return def; }
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private TextView text(String s, int size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(Color.parseColor("#1F1F1F"));
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView label(String s) {
        TextView t = text(s, 14, false);
        t.setPadding(0, dp(14), 0, 0);
        return t;
    }

    private EditText number(String v) {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setText(v);
        return e;
    }

    private Button button(String s) {
        Button btn = new Button(this);
        btn.setText(s);
        btn.setAllCaps(false);
        btn.setTextSize(16);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        btn.setLayoutParams(lp);
        btn.setGravity(Gravity.CENTER);
        return btn;
    }
}
