package com.banglaclient.app.ui;

import android.app.Activity;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.banglaclient.app.R;

/** Loading screen shown while the launcher builds its first page. */
public final class BcSplash {
    public static void show(Activity a) {
        float dp = a.getResources().getDisplayMetrics().density;
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFF07080B);
        box.setClickable(true);
        box.setElevation(100 * dp);
        ImageView logo = new ImageView(a);
        logo.setImageResource(R.drawable.bc_logo);
        box.addView(logo, new LinearLayout.LayoutParams((int) (110 * dp), (int) (110 * dp)));
        TextView title = new TextView(a);
        title.setText("Bangla Client");
        title.setTextSize(24);
        title.setTextColor(0xFFFFFFFF);
        title.setPadding(0, (int) (12 * dp), 0, (int) (12 * dp));
        box.addView(title);
        ProgressBar bar = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        box.addView(bar, new LinearLayout.LayoutParams((int) (220 * dp), (int) (8 * dp)));
        ViewGroup content = a.findViewById(android.R.id.content);
        content.addView(box, new ViewGroup.LayoutParams(-1, -1));
        BcAnim.enter(logo, BcAnim.SCALE, 0);
        BcAnim.enter(title, BcAnim.RISE, 150);
        BcAnim.run(1600, 0, t -> bar.setProgress((int) (t * 1000)),
                () -> BcAnim.run(300, 0, t -> box.setAlpha(1 - t), () -> content.removeView(box)));
    }
}
