package com.carlauncher.home.core;

import java.util.Locale;

/**
 * Pure text builders for the welcome / goodbye rituals and the minimal clock screen.
 * Shared by overlays, TTS and Settings previews; free of Android imports so it is unit-testable.
 */
public class RitualText {
    public static final String DEFAULT_OWNER = "Driver";
    public static final String DEFAULT_AIRLINE = "Honda Airlines";
    public static final String DEFAULT_TEMPLATE = "Welcome to {airline}, {name}";

    private RitualText() {}

    public static String effectiveOwner(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? DEFAULT_OWNER : t;
    }

    public static String effectiveAirline(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? DEFAULT_AIRLINE : t;
    }

    public static String effectiveTemplate(String s) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? DEFAULT_TEMPLATE : t;
    }

    /** Visual welcome line: supports {name}, {owner}, {airline}, {car} placeholders. */
    public static String welcomeLine(String template, String airline, String owner, String car) {
        String t = effectiveTemplate(template);
        return t.replace("{airline}", effectiveAirline(airline))
                .replace("{owner}", effectiveOwner(owner))
                .replace("{name}", effectiveOwner(owner))
                .replace("{car}", car == null ? "" : car.trim());
    }

    /** Spoken welcome sentence (always includes the custom owner name and airline). */
    public static String welcomeSpeech(String airline, String owner) {
        return "Welcome aboard " + effectiveAirline(airline) + ", " + effectiveOwner(owner)
                + ". Please fasten your seatbelt, we're ready for takeoff.";
    }

    public static String goodbyeLine(String owner) {
        return "Goodbye, " + effectiveOwner(owner);
    }

    public static String goodbyeSpeech(String owner) {
        return "Goodbye, " + effectiveOwner(owner) + ". Drive safely.";
    }

    /** Short greeting for the classic home top bar. */
    public static String timeOfDay(int hour) {
        if (hour < 5) return "Late night";
        if (hour < 12) return "Good morning";
        if (hour < 17) return "Good afternoon";
        return "Good evening";
    }

    /** Uppercase eyebrow line shown under the welcome animation. */
    public static String welcomeEyebrow(int hour) {
        return timeOfDay(hour).toUpperCase(Locale.US) + " · ALL SYSTEMS READY";
    }

    /**
     * Goodbye sub-line, e.g. "TODAY'S DRIVE · 4 MIN · 3.9 KM".
     * Distance shows "— KM" when no GPS distance is known (never fabricated).
     */
    public static String driveLine(long durationMs, double distanceKm, boolean distanceKnown) {
        long sec = Math.max(0L, durationMs / 1000L);
        String dur;
        if (sec < 60) {
            dur = "<1 MIN";
        } else {
            long mins = Math.max(1L, Math.round(sec / 60.0));
            dur = mins + " MIN";
        }
        String dist;
        if (distanceKnown || distanceKm > 0.05) {
            dist = String.format(Locale.US, "%.1f KM", Math.max(0.0, distanceKm));
        } else {
            dist = "— KM";
        }
        return "TODAY'S DRIVE · " + dur + " · " + dist;
    }

    /** Minimal clock screen sub line, e.g. "Islamabad · 28°". */
    public static String placeTemp(String city, Float tempC) {
        String c = city == null ? "" : city.trim();
        if (tempC == null) return c.isEmpty() ? "—" : c + " · —°";
        return (c.isEmpty() ? "" : c + " · ") + Math.round(tempC) + "°";
    }
}
