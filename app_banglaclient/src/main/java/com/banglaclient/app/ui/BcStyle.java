package com.banglaclient.app.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;

import com.banglaclient.app.Tools;
import com.banglaclient.app.prefs.LauncherPreferences;

import java.io.File;

/** The player's look settings: glass strength, corner size, accent, background and cursor. */
public final class BcStyle {
    public static final int[] ACCENTS = {0xFFE02B32, 0xFF22B35E, 0xFF3D7BFF, 0xFF9B5CF6, 0xFFF08C1A, 0xFF15B5C9};

    public static SharedPreferences prefs() {
        return LauncherPreferences.DEFAULT_PREF;
    }

    public static int glass() { return prefs().getInt("bc_glass", 60); }
    public static int radius() { return prefs().getInt("bc_radius", 16); }
    public static int dim() { return prefs().getInt("bc_dim", 35); }
    public static int blur() { return prefs().getInt("bc_blur", 0); }
    public static int accent() { return prefs().getInt("bc_accent", ACCENTS[0]); }
    public static String background() { return prefs().getString("bc_background", "asset:overworld"); }

    public static File cursorFile() {
        return new File(Tools.DIR_DATA, "bc_cursor.png");
    }

    public static GradientDrawable panel(Context c, boolean selected) {
        float density = c.getResources().getDisplayMetrics().density;
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{
                alpha(0x2A2D3A, glass()), alpha(0x0E0F15, Math.min(100, glass() + 12))});
        d.setCornerRadius(radius() * density);
        d.setStroke(Math.round((selected ? 2 : 1) * density), selected ? accent() : 0x33FFFFFF);
        return d;
    }

    private static int alpha(int rgb, int percent) {
        return (percent * 255 / 100) << 24 | rgb;
    }
}
