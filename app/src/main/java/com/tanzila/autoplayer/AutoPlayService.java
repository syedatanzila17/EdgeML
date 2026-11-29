package com.tanzila.autoplayer;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The "player". It shows a floating control panel and draggable markers over any app,
 * then performs taps and swipes at the marker positions in a loop.
 */
public class AutoPlayService extends AccessibilityService {

    static AutoPlayService instance;

    /** One action: a tap (one marker) or a swipe (start and end markers). */
    private static class Step {
        final boolean swipe;
        final TextView a, b; // b is null for taps
        final WindowManager.LayoutParams la, lb;
        Step(boolean swipe, TextView a, WindowManager.LayoutParams la, TextView b, WindowManager.LayoutParams lb) {
            this.swipe = swipe; this.a = a; this.la = la; this.b = b; this.lb = lb;
        }
    }

    private WindowManager wm;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final List<Step> steps = new ArrayList<>();
    private LinearLayout panel;
    private WindowManager.LayoutParams panelLp;
    private TextView playBtn;
    private boolean playing;
    private int stepIndex, round;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) { }
    @Override public void onInterrupt() { stop(); }

    @Override
    public void onDestroy() {
        stop();
        hideOverlay();
        instance = null;
        super.onDestroy();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private SharedPreferences prefs() { return getSharedPreferences(MainActivity.PREFS, MODE_PRIVATE); }

    // ---------- Overlay ----------

    void showOverlay() {
        if (panel != null) return;
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#E6202124"));
        bg.setCornerRadius(dp(14));
        panel.setBackground(bg);
        panel.setPadding(dp(4), dp(4), dp(4), dp(4));

        TextView grip = panelButton("⋮⋮");
        playBtn = panelButton("▶");
        TextView addTap = panelButton("+T");
        TextView addSwipe = panelButton("+S");
        TextView remove = panelButton("−");
        TextView close = panelButton("✕");
        for (TextView t : new TextView[]{grip, playBtn, addTap, addSwipe, remove, close}) panel.addView(t);

        panelLp = overlayParams(WindowManager.LayoutParams.WRAP_CONTENT);
        panelLp.gravity = Gravity.TOP | Gravity.START;
        panelLp.x = 0;
        panelLp.y = dp(120);
        makeDraggable(grip, panel, panelLp);

        playBtn.setOnClickListener(v -> { if (playing) stop(); else play(); });
        addTap.setOnClickListener(v -> { if (!playing) { addStep(false, -1, -1, -1, -1); saveSteps(); } });
        addSwipe.setOnClickListener(v -> { if (!playing) { addStep(true, -1, -1, -1, -1); saveSteps(); } });
        remove.setOnClickListener(v -> { if (!playing) removeLast(); });
        close.setOnClickListener(v -> { stop(); hideOverlay(); });

        wm.addView(panel, panelLp);
        loadSteps();
    }

    void hideOverlay() {
        saveSteps();
        for (Step s : steps) {
            safeRemove(s.a);
            if (s.b != null) safeRemove(s.b);
        }
        steps.clear();
        if (panel != null) safeRemove(panel);
        panel = null;
    }

    private void safeRemove(View v) {
        try { wm.removeView(v); } catch (Exception ignored) { }
    }

    private WindowManager.LayoutParams overlayParams(int size) {
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                size, size,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        return lp;
    }

    private TextView panelButton(String label) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(18);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(48), dp(46)));
        return t;
    }

    private TextView marker(String label, int color) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(Color.WHITE);
        t.setTextSize(14);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        g.setStroke(dp(2), Color.WHITE);
        t.setBackground(g);
        return t;
    }

    private void makeDraggable(View handle, View window, WindowManager.LayoutParams lp) {
        handle.setOnTouchListener(new View.OnTouchListener() {
            float sx, sy; int ox, oy;
            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX(); sy = e.getRawY(); ox = lp.x; oy = lp.y; return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = ox + Math.round(e.getRawX() - sx);
                        lp.y = oy + Math.round(e.getRawY() - sy);
                        try { wm.updateViewLayout(window, lp); } catch (Exception ignored) { }
                        return true;
                    case MotionEvent.ACTION_UP:
                        saveSteps();
                        if (Math.abs(e.getRawX() - sx) < 10 && Math.abs(e.getRawY() - sy) < 10) v.performClick();
                        return true;
                }
                return false;
            }
        });
    }

    // ---------- Steps ----------

    private void addStep(boolean swipe, int x1, int y1, int x2, int y2) {
        int size = dp(44);
        int w = getResources().getDisplayMetrics().widthPixels;
        int h = getResources().getDisplayMetrics().heightPixels;
        int n = steps.size() + 1;
        int defX = w / 2 - size / 2 + (n % 4) * dp(20) - dp(30);
        int defY = h / 3 + (n % 6) * dp(30);

        TextView a = marker(swipe ? n + "S" : String.valueOf(n),
                swipe ? Color.parseColor("#E61565C0") : Color.parseColor("#E6C62828"));
        WindowManager.LayoutParams la = overlayParams(size);
        la.x = x1 >= 0 ? x1 : defX;
        la.y = y1 >= 0 ? y1 : defY;
        wm.addView(a, la);
        makeDraggable(a, a, la);

        TextView b = null;
        WindowManager.LayoutParams lb = null;
        if (swipe) {
            b = marker(n + "E", Color.parseColor("#E62E7D32"));
            lb = overlayParams(size);
            lb.x = x2 >= 0 ? x2 : la.x;
            lb.y = y2 >= 0 ? y2 : la.y + dp(160);
            wm.addView(b, lb);
            makeDraggable(b, b, lb);
        }
        steps.add(new Step(swipe, a, la, b, lb));
    }

    private void removeLast() {
        if (steps.isEmpty()) return;
        Step s = steps.remove(steps.size() - 1);
        safeRemove(s.a);
        if (s.b != null) safeRemove(s.b);
        saveSteps();
    }

    private void saveSteps() {
        if (panel == null) return;
        StringBuilder sb = new StringBuilder();
        for (Step s : steps) {
            if (sb.length() > 0) sb.append(';');
            if (s.swipe) sb.append("s,").append(s.la.x).append(',').append(s.la.y).append(',').append(s.lb.x).append(',').append(s.lb.y);
            else sb.append("t,").append(s.la.x).append(',').append(s.la.y);
        }
        prefs().edit().putString(MainActivity.K_STEPS, sb.toString()).apply();
    }

    private void loadSteps() {
        String raw = prefs().getString(MainActivity.K_STEPS, "");
        if (raw.isEmpty()) return;
        for (String part : raw.split(";")) {
            try {
                String[] f = part.split(",");
                if (f[0].equals("s")) addStep(true, Integer.parseInt(f[1]), Integer.parseInt(f[2]), Integer.parseInt(f[3]), Integer.parseInt(f[4]));
                else addStep(false, Integer.parseInt(f[1]), Integer.parseInt(f[2]), -1, -1);
            } catch (Exception ignored) { }
        }
    }

    /** While playing, markers fade and let touches pass through so they don't block the game. */
    private void setMarkersPassThrough(boolean through) {
        for (Step s : steps) {
            applyPassThrough(s.a, s.la, through);
            if (s.b != null) applyPassThrough(s.b, s.lb, through);
        }
    }

    private void applyPassThrough(View v, WindowManager.LayoutParams lp, boolean through) {
        if (through) lp.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        else lp.flags &= ~WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        v.setAlpha(through ? 0.35f : 1f);
        try { wm.updateViewLayout(v, lp); } catch (Exception ignored) { }
    }

    // ---------- Playing ----------

    private void play() {
        if (steps.isEmpty()) {
            Toast.makeText(this, "Add a point first with +T or +S", Toast.LENGTH_SHORT).show();
            return;
        }
        playing = true;
        stepIndex = 0;
        round = 0;
        playBtn.setText("■");
        playBtn.setTextColor(Color.parseColor("#FF8A80"));
        setMarkersPassThrough(true);
        handler.postDelayed(this::nextStep, 400);
    }

    private void stop() {
        playing = false;
        handler.removeCallbacksAndMessages(null);
        if (playBtn != null) {
            playBtn.setText("▶");
            playBtn.setTextColor(Color.WHITE);
        }
        setMarkersPassThrough(false);
    }

    private void nextStep() {
        if (!playing) return;
        SharedPreferences p = prefs();
        int loops = p.getInt(MainActivity.K_LOOPS, 0);
        if (stepIndex >= steps.size()) {
            stepIndex = 0;
            round++;
            if (loops > 0 && round >= loops) {
                stop();
                Toast.makeText(this, "AutoPlayer finished " + loops + " rounds", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Step s = steps.get(stepIndex++);
        boolean human = p.getBoolean(MainActivity.K_HUMAN, true);
        int half = dp(22); // marker centre
        int j = human ? dp(6) : 0;

        Path path = new Path();
        long duration;
        float x1 = s.la.x + half + jitter(j), y1 = s.la.y + half + jitter(j);
        path.moveTo(Math.max(0, x1), Math.max(0, y1));
        if (s.swipe) {
            path.lineTo(Math.max(0, s.lb.x + half + jitter(j)), Math.max(0, s.lb.y + half + jitter(j)));
            duration = human ? 250 + rnd.nextInt(150) : 300;
        } else {
            duration = human ? 40 + rnd.nextInt(60) : 60;
        }

        GestureDescription g = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, duration))
                .build();
        dispatchGesture(g, new GestureResultCallback() {
            @Override public void onCompleted(GestureDescription d) { scheduleNext(); }
            @Override public void onCancelled(GestureDescription d) { scheduleNext(); }
        }, null);
    }

    private void scheduleNext() {
        if (!playing) return;
        SharedPreferences p = prefs();
        int interval = p.getInt(MainActivity.K_INTERVAL, 500);
        boolean human = p.getBoolean(MainActivity.K_HUMAN, true);
        int delay = human ? Math.max(20, interval + (int) (interval * 0.25 * (rnd.nextDouble() * 2 - 1))) : interval;
        handler.postDelayed(this::nextStep, delay);
    }

    private float jitter(int range) {
        return range == 0 ? 0 : (rnd.nextFloat() * 2 - 1) * range;
    }
}
