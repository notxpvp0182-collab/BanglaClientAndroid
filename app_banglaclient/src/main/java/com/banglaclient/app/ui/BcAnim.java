package com.banglaclient.app.ui;

import android.view.Choreographer;
import android.view.MotionEvent;
import android.view.View;

/**
 * Frame-clock animations. They do not use the system animator scale, so they keep
 * running when the phone has animations turned off or reduced.
 */
public final class BcAnim {
    public static final int RISE = 0, SCALE = 1, FROM_RIGHT = 2, FROM_LEFT = 3, DROP = 4, FADE = 5;

    public interface Step {
        void at(float t);
    }

    public static void run(long ms, long delay, Step step, Runnable end) {
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            long start;

            @Override
            public void doFrame(long nanos) {
                if (start == 0) start = nanos + delay * 1000000;
                float x = Math.max(0, Math.min(1, (nanos - start) / (ms * 1000000f)));
                step.at(1 - (1 - x) * (1 - x) * (1 - x));
                if (x < 1) Choreographer.getInstance().postFrameCallback(this);
                else if (end != null) end.run();
            }
        });
    }

    public static void enter(View v, int style, long delay) {
        if (!BcStyle.prefs().getBoolean("bc_motion", true)) return;
        float d = 48 * v.getResources().getDisplayMetrics().density;
        v.setAlpha(0);
        run(380, delay, t -> {
            float rest = 1 - t;
            v.setAlpha(t);
            if (style == RISE) v.setTranslationY(d * rest);
            else if (style == DROP) v.setTranslationY(-d * rest);
            else if (style == FROM_RIGHT) v.setTranslationX(d * 2 * rest);
            else if (style == FROM_LEFT) v.setTranslationX(-d * 2 * rest);
            else if (style == SCALE) {
                v.setScaleX(1 - .12f * rest);
                v.setScaleY(1 - .12f * rest);
            }
        }, null);
    }

    /** Small shrink while a finger is on the view. */
    public static void press(View v) {
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) run(90, 0, t -> scale(view, 1 - .06f * t), null);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                run(180, 0, t -> scale(view, .94f + .06f * t), null);
            return false;
        });
    }

    private static void scale(View v, float s) {
        v.setScaleX(s);
        v.setScaleY(s);
    }
}
