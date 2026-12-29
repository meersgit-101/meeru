package com.carlauncher.home.core;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Pure-Java sunrise/sunset calculator (NOAA solar position approximation).
 * Used for automatic day/night theme switching with a sunset fallback when headunit
 * hardware doesn't broadcast headlight state.
 */
public class DayNightManager {

    /** Returns local hour (0..24) of sunset for given lat/lon (degrees) and day of year. */
    public static double sunsetHour(double lat, double lon, int dayOfYear) {
        return eventHour(lat, lon, dayOfYear, true);
    }

    /** Returns local hour (0..24) of sunrise. */
    public static double sunriseHour(double lat, double lon, int dayOfYear) {
        return eventHour(lat, lon, dayOfYear, false);
    }

    public static boolean isNightNow(double lat, double lon) {
        Calendar cal = Calendar.getInstance();
        int doy = cal.get(Calendar.DAY_OF_YEAR);
        double hour = cal.get(Calendar.HOUR_OF_DAY) + cal.get(Calendar.MINUTE) / 60.0
                + cal.get(Calendar.SECOND) / 3600.0;
        // Use the local timezone offset of the headunit (Pakistan = UTC+5 typically)
        double tz = TimeZone.getDefault().getOffset(cal.getTimeInMillis()) / 3600000.0;
        // Adjust hour into approximate local solar reference if device timezone differs wildly
        double sr = sunriseHour(lat, lon, doy) + (tz - 5.0);
        double ss = sunsetHour(lat, lon, doy) + (tz - 5.0);
        return hour < sr || hour >= ss;
    }

    private static double eventHour(double lat, double lon, int dayOfYear, boolean sunset) {
        // Fractional year (radians)
        double gamma = 2.0 * Math.PI / 365.0 * (dayOfYear - 1);
        // Equation of time (minutes) & solar declination (radians) — NOAA approximation
        double eqTime = 229.18 * (0.000075 + 0.001868 * Math.cos(gamma) - 0.032077 * Math.sin(gamma)
                - 0.014615 * Math.cos(2 * gamma) - 0.040849 * Math.sin(2 * gamma));
        double decl = 0.006918 - 0.399912 * Math.cos(gamma) + 0.070257 * Math.sin(gamma)
                - 0.006758 * Math.cos(2 * gamma) + 0.000907 * Math.sin(2 * gamma)
                - 0.002697 * Math.cos(3 * gamma) + 0.00148 * Math.sin(3 * gamma);

        double latRad = Math.toRadians(lat);
        // Zenith 90.833 degrees accounts for refraction & solar disc radius
        double zenith = Math.toRadians(90.833);
        double cosHa = (Math.cos(zenith) / (Math.cos(latRad) * Math.cos(decl))) - Math.tan(latRad) * Math.tan(decl);
        double ha;
        if (cosHa >= 1.0) {
            ha = 0.0; // sun never rises (polar winter)
        } else if (cosHa <= -1.0) {
            ha = Math.PI; // midnight sun
        } else {
            ha = Math.acos(cosHa);
        }
        double haDeg = Math.toDegrees(ha);
        // Minutes from UTC midnight: solar noon = 720 - 4*lon - eqTime; sunset = noon + 4*ha, sunrise = noon - 4*ha
        double minutes = 720.0 - 4.0 * (lon + (sunset ? -haDeg : haDeg)) - eqTime;
        // Convert to local hour assuming Pakistan Standard Time UTC+5 (default reference for the calculation)
        double localHour = (minutes / 60.0 + 5.0) % 24.0;
        if (localHour < 0) localHour += 24.0;
        return localHour;
    }

    public static String formatHour(double h) {
        int hh = (int) h;
        int mm = (int) Math.round((h - hh) * 60);
        if (mm >= 60) { mm = 0; hh = (hh + 1) % 24; }
        String ampm = hh >= 12 ? "PM" : "AM";
        int h12 = hh % 12;
        if (h12 == 0) h12 = 12;
        return String.format(java.util.Locale.US, "%d:%02d %s", h12, mm, ampm);
    }
}
