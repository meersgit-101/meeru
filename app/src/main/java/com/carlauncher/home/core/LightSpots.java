package com.carlauncher.home.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Headlight / taillight light-spot overlays for custom car photos.
 * Up to 2 white (headlight) and 2 red (taillight) spots, stored as normalised coordinates
 * (0..1 across the studio photo frame). Pure Java so it is unit-testable on the JVM.
 */
public class LightSpots {
    public static final int WHITE = 0;
    public static final int RED = 1;
    public static final int MAX_PER_KIND = 2;

    public static class Spot {
        public int kind; // WHITE or RED
        public float x;  // 0..1 across the photo frame
        public float y;  // 0..1 across the photo frame

        public Spot(int kind, float x, float y) {
            this.kind = kind == RED ? RED : WHITE;
            this.x = clamp01(x);
            this.y = clamp01(y);
        }
    }

    private LightSpots() {}

    public static float clamp01(float v) {
        if (Float.isNaN(v)) return 0.5f;
        return Math.max(0f, Math.min(1f, v));
    }

    public static int count(List<Spot> spots, int kind) {
        int n = 0;
        if (spots == null) return 0;
        for (Spot s : spots) if (s != null && s.kind == kind) n++;
        return n;
    }

    public static Spot defaultSpot(List<Spot> existing, int kind) {
        int n = count(existing, kind);
        if (kind == RED) {
            return new Spot(RED, n == 0 ? 0.24f : 0.36f, 0.60f);
        }
        return new Spot(WHITE, n == 0 ? 0.70f : 0.82f, 0.60f);
    }

    /** Append a spot if this kind still has room; returns a new list (never mutates the input). */
    public static List<Spot> add(List<Spot> spots, int kind, float x, float y) {
        List<Spot> out = copy(spots);
        if (count(out, kind) >= MAX_PER_KIND) return out;
        out.add(new Spot(kind, x, y));
        return out;
    }

    /** Remove the spot at index; returns a new list. Out-of-range index leaves the list unchanged. */
    public static List<Spot> remove(List<Spot> spots, int index) {
        List<Spot> out = copy(spots);
        if (index >= 0 && index < out.size()) out.remove(index);
        return out;
    }

    public static List<Spot> copy(List<Spot> spots) {
        List<Spot> out = new ArrayList<>();
        if (spots == null) return out;
        int white = 0, red = 0;
        for (Spot s : spots) {
            if (s == null) continue;
            if (s.kind == RED) {
                if (red >= MAX_PER_KIND) continue;
                red++;
            } else {
                if (white >= MAX_PER_KIND) continue;
                white++;
            }
            out.add(new Spot(s.kind, s.x, s.y));
        }
        return out;
    }

    /** Format: "white:x:y;red:x:y" using 4-decimal normalised coordinates. */
    public static String encode(List<Spot> spots) {
        StringBuilder sb = new StringBuilder();
        for (Spot s : copy(spots)) {
            if (sb.length() > 0) sb.append(';');
            sb.append(s.kind == RED ? "r" : "w").append(':')
                    .append(String.format(Locale.US, "%.4f", clamp01(s.x))).append(':')
                    .append(String.format(Locale.US, "%.4f", clamp01(s.y)));
        }
        return sb.toString();
    }

    public static List<Spot> parse(String encoded) {
        List<Spot> out = new ArrayList<>();
        if (encoded == null) return out;
        int white = 0, red = 0;
        for (String part : encoded.split(";")) {
            if (part == null) continue;
            String[] bits = part.trim().split(":");
            if (bits.length != 3) continue;
            String tag = bits[0].trim().toLowerCase(Locale.US);
            int kind;
            if (tag.equals("w") || tag.equals("white") || tag.equals("0")) kind = WHITE;
            else if (tag.equals("r") || tag.equals("red") || tag.equals("1")) kind = RED;
            else continue;
            float x, y;
            try {
                x = Float.parseFloat(bits[1].trim());
                y = Float.parseFloat(bits[2].trim());
            } catch (Exception e) {
                continue;
            }
            if (Float.isNaN(x) || Float.isNaN(y)) continue;
            if (kind == WHITE) {
                if (white >= MAX_PER_KIND) continue;
                white++;
            } else {
                if (red >= MAX_PER_KIND) continue;
                red++;
            }
            out.add(new Spot(kind, x, y));
        }
        return out;
    }

    /**
     * Light spots come on in night mode, or when the screen brightness has been lowered below 50%
     * (system brightness 0..255). brightness &lt; 0 means unknown/off.
     */
    public static boolean lightsOn(boolean night, int brightness0to255) {
        return night || (brightness0to255 >= 0 && brightness0to255 < 128);
    }
}
