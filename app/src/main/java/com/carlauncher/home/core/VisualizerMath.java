package com.carlauncher.home.core;

import java.util.Locale;

/** Pure sensitivity helpers for the music visualizer (0.25× to 3.00×, 0.25 steps). */
public class VisualizerMath {
    public static final float MIN = 0.25f;
    public static final float MAX = 3.00f;
    public static final float STEP = 0.25f;
    public static final float DEFAULT = 1.00f;

    private VisualizerMath() {}

    public static float clampSensitivity(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return DEFAULT;
        return Math.max(MIN, Math.min(MAX, v));
    }

    public static int maxProgress() {
        return Math.round((MAX - MIN) / STEP);
    }

    public static int toProgress(float sensitivity) {
        float v = clampSensitivity(sensitivity);
        return Math.max(0, Math.min(maxProgress(), Math.round((v - MIN) / STEP)));
    }

    public static float fromProgress(int progress) {
        int p = Math.max(0, Math.min(maxProgress(), progress));
        return MIN + p * STEP;
    }

    public static String label(float sensitivity) {
        return String.format(Locale.US, "%.2f×", clampSensitivity(sensitivity));
    }

    /** Applies the user's sensitivity to the pre-log energy of each FFT band. */
    public static float applyToEnergy(float energy, float sensitivity) {
        return Math.max(0f, energy) * clampSensitivity(sensitivity);
    }
}
