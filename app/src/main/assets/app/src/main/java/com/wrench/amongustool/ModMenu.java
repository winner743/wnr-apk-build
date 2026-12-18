package com.wrench.amongustool;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

/**
 * In-game floating menu: a draggable bubble that opens/closes a draggable panel.
 * Started from the patched launcher activity's onCreate (see tools/patch_apk.py).
 * No lambdas on purpose: keeps the dex free of synthetic classes outside this package.
 */
public final class ModMenu {
    static {
        System.loadLibrary("wrenchmod");
    }

    static native void nativeSetSpeed(boolean on);
    static native void nativeSetNoKillCooldown(boolean on);
    static native void nativeRequestReveal();
    static native String nativeGetStatus();
    static native String nativeGetReveal();

    private static boolean started;

    public static void start(final Activity activity) {
        if (started) return;
        started = true;
        // Unity sets its own content view during onCreate; attach after that has happened.
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                new ModMenu(activity).attach();
            }
        }, 2500);
    }

    private final Activity activity;
    private final float density;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private FrameLayout root;
    private TextView bubble;
    private LinearLayout panel;
    private TextView statusView;
    private TextView revealView;

    private ModMenu(Activity activity) {
        this.activity = activity;
        this.density = activity.getResources().getDisplayMetrics().density;
    }

    private int dp(int v) {
        return Math.round(v * density);
    }

    private void attach() {
        root = new FrameLayout(activity); // not clickable: touches outside our views fall through to the game

        bubble = new TextView(activity);
        bubble.setText("W");
        bubble.setTextColor(Color.WHITE);
        bubble.setTextSize(20);
        bubble.setTypeface(Typeface.DEFAULT_BOLD);
        bubble.setGravity(Gravity.CENTER);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(Color.parseColor("#B08CE8"));
        bubble.setBackground(circle);
        root.addView(bubble, new FrameLayout.LayoutParams(dp(52), dp(52)));
        bubble.setX(dp(16));
        bubble.setY(dp(120));

        buildPanel();
        root.addView(panel, new FrameLayout.LayoutParams(dp(270), FrameLayout.LayoutParams.WRAP_CONTENT));
        panel.setVisibility(View.GONE);

        bubble.setOnTouchListener(new Dragger(bubble, new Runnable() {
            @Override
            public void run() {
                togglePanel();
            }
        }));

        activity.addContentView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        handler.post(poll);
    }

    private void buildPanel() {
        panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#EE161620"));
        bg.setCornerRadius(dp(12));
        panel.setBackground(bg);
        panel.setPadding(dp(10), dp(8), dp(10), dp(10));

        // Title row = drag handle + close button
        LinearLayout titleRow = new LinearLayout(activity);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(activity);
        title.setText("Among Us Tool");
        title.setTextColor(Color.WHITE);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView close = new TextView(activity);
        close.setText("X");
        close.setTextColor(Color.WHITE);
        close.setTextSize(16);
        close.setPadding(dp(12), dp(4), dp(4), dp(4));
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePanel();
            }
        });
        titleRow.addView(close);
        titleRow.setOnTouchListener(new Dragger(panel, null));
        panel.addView(titleRow);

        panel.addView(makeSwitch("Speed", new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                nativeSetSpeed(on);
            }
        }));
        panel.addView(makeSwitch("No kill cooldown", new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean on) {
                nativeSetNoKillCooldown(on);
            }
        }));

        Button reveal = new Button(activity);
        reveal.setText("List impostors");
        reveal.setAllCaps(false);
        reveal.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nativeRequestReveal();
            }
        });
        panel.addView(reveal);

        revealView = smallText("#FFD27F");
        panel.addView(revealView);
        statusView = smallText("#B4BED7");
        panel.addView(statusView);
    }

    private Switch makeSwitch(String label, CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(activity);
        s.setText(label);
        s.setTextColor(Color.WHITE);
        s.setPadding(dp(4), dp(6), dp(4), dp(6));
        s.setOnCheckedChangeListener(l);
        return s;
    }

    private TextView smallText(String color) {
        TextView t = new TextView(activity);
        t.setTextColor(Color.parseColor(color));
        t.setTextSize(10);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(dp(2), dp(4), dp(2), 0);
        return t;
    }

    private boolean panelPlaced;

    private void togglePanel() {
        if (panel.getVisibility() == View.VISIBLE) {
            panel.setVisibility(View.GONE);
            return;
        }
        if (!panelPlaced) {
            panelPlaced = true;
            panel.setX(Math.max(dp(8), bubble.getX() + dp(60)));
            panel.setY(Math.max(dp(8), bubble.getY()));
        }
        panel.setVisibility(View.VISIBLE);
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            if (panel.getVisibility() == View.VISIBLE) {
                statusView.setText(nativeGetStatus());
                String r = nativeGetReveal();
                revealView.setText(r == null || r.length() == 0 ? "" : r);
            }
            handler.postDelayed(this, 500);
        }
    };

    /** Drags {@code target} by touching the view this listener is attached to; a tap runs onTap. */
    private static final class Dragger implements View.OnTouchListener {
        private final View target;
        private final Runnable onTap;
        private float downX, downY, startX, startY;
        private boolean moved;

        Dragger(View target, Runnable onTap) {
            this.target = target;
            this.onTap = onTap;
        }

        @Override
        public boolean onTouch(View v, MotionEvent e) {
            final int slop = ViewConfiguration.get(v.getContext()).getScaledTouchSlop();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX = e.getRawX();
                    downY = e.getRawY();
                    startX = target.getX();
                    startY = target.getY();
                    moved = false;
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (!moved && Math.hypot(dx, dy) > slop) moved = true;
                    if (moved) {
                        View parent = (View) target.getParent();
                        float nx = startX + dx;
                        float ny = startY + dy;
                        if (parent != null && parent.getWidth() > 0) {
                            nx = Math.max(0, Math.min(nx, parent.getWidth() - target.getWidth()));
                            ny = Math.max(0, Math.min(ny, parent.getHeight() - target.getHeight()));
                        }
                        target.setX(nx);
                        target.setY(ny);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    if (!moved && onTap != null) onTap.run();
                    return true;
                default:
                    return true;
            }
        }
    }
}
