package com.carlauncher.home.core;

import android.graphics.Color;

/** Meeru theme palette: 7 color themes x (dark night / light day) surfaces. */
public class Theme {
    public final String name;
    public final int index;
    public final boolean night;

    public final int accent;      // primary accent
    public final int accentGlow;  // brighter accent for glows/edges
    public final int accentDeep;  // dark accent tint for badge fills
    public final int bg0, bg1;    // screen background gradient
    public final int card, card2; // card surfaces
    public final int cardStroke, divider;
    public final int text, textDim, textFaint;
    public final int ok, warn, danger, info;
    public final int dock;

    public static final String[] NAMES = {
            "Racing Red", "Ice Blue", "Amber", "Violet", "Ember", "Green", "Classic"
    };
    public static final String[] TAGLINES = {
            "Track-bred crimson glow", "Glacier cyan clarity", "Warm golden instrument light",
            "Royal midnight amethyst", "Sunset copper fire", "Emerald electric calm", "Monochrome OEM silver"
    };
    private static final int[] ACCENTS = {
            0xFFFF3B4E, 0xFF39B8FF, 0xFFFFB020, 0xFFA56BFF, 0xFFFF6A2B, 0xFF2EE68A, 0xFFC9CED6
    };
    private static final int[] GLOWS = {
            0xFFFF7A88, 0xFF7DD8FF, 0xFFFFD166, 0xFFC9A2FF, 0xFFFF9B5C, 0xFF72F5B4, 0xFFF2F5FA
    };
    private static final int[] DEEPS = {
            0xFF2A0A0F, 0xFF081C2E, 0xFF2B1B04, 0xFF1B0F33, 0xFF2A1105, 0xFF06281A, 0xFF12161D
    };

    private Theme(int index, boolean night) {
        this.index = index;
        this.name = NAMES[index];
        this.night = night;
        int rawAccent = ACCENTS[index];
        this.accentGlow = GLOWS[index];
        this.accentDeep = DEEPS[index];
        if (night) {
            this.accent = rawAccent;
            this.bg0 = 0xFF070A0F;
            this.bg1 = 0xFF0D131C;
            this.card = 0xFF111823;
            this.card2 = 0xFF16202E;
            this.cardStroke = 0xFF1F2B3C;
            this.divider = 0xFF1A2432;
            this.text = 0xFFF2F5FA;
            this.textDim = 0xFF9BA8BA;
            this.textFaint = 0xFF5F6C7F;
            this.ok = 0xFF2EE68A;
            this.warn = 0xFFFFB020;
            this.danger = 0xFFFF4658;
            this.info = 0xFF39B8FF;
            this.dock = 0xFF0A0F17;
        } else {
            this.accent = darken(rawAccent, 0.18f);
            this.bg0 = 0xFFEDF1F6;
            this.bg1 = 0xFFE1E8F1;
            this.card = 0xFFFFFFFF;
            this.card2 = 0xFFF3F6FA;
            this.cardStroke = 0xFFD5DEE9;
            this.divider = 0xFFE2E8F0;
            this.text = 0xFF101722;
            this.textDim = 0xFF5B687A;
            this.textFaint = 0xFF8C98A9;
            this.ok = 0xFF10A35A;
            this.warn = 0xFFC47A00;
            this.danger = 0xFFD32B3C;
            this.info = 0xFF1D77C6;
            this.dock = 0xFFF7F9FC;
        }
    }

    public static Theme of(int index, boolean night) {
        if (index < 0 || index >= NAMES.length) index = 0;
        return new Theme(index, night);
    }

    public int accentAlpha(int alpha) {
        return (accent & 0x00FFFFFF) | (clamp(alpha) << 24);
    }

    public int glowAlpha(int alpha) {
        return (accentGlow & 0x00FFFFFF) | (clamp(alpha) << 24);
    }

    public int textAlpha(int alpha) {
        return (text & 0x00FFFFFF) | (clamp(alpha) << 24);
    }

    private static int clamp(int a) {
        return Math.max(0, Math.min(255, a));
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (clamp(alpha) << 24);
    }

    public static int mix(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        int r = (int) (ar + (br - ar) * t);
        int g = (int) (ag + (bg - ag) * t);
        int bl = (int) (ab + (bb - ab) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    public static int lighten(int c, float f) {
        return mix(c, 0xFFFFFFFF, f);
    }

    public static int darken(int c, float f) {
        return mix(c, 0xFF000000, f);
    }
}
