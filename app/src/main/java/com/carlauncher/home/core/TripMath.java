package com.carlauncher.home.core;

import java.util.Locale;

/** Pure helpers for the Trip A / Trip B widget and its fuel-cost estimate. */
public class TripMath {
    public static final double DEFAULT_FUEL_PRICE_PER_L = 1.10;
    public static final double DEFAULT_FUEL_AVERAGE_KML = 14.0;
    public static final double MAX_FUEL_PRICE_PER_L = 1000.0;
    public static final double MAX_FUEL_AVERAGE_KML = 200.0;

    private TripMath() {}

    public static double clampPricePerL(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v) || v < 0) return DEFAULT_FUEL_PRICE_PER_L;
        return Math.min(MAX_FUEL_PRICE_PER_L, v);
    }

    public static double clampAverageKmL(double v) {
        if (Double.isNaN(v) || Double.isInfinite(v) || v <= 0) return DEFAULT_FUEL_AVERAGE_KML;
        return Math.min(MAX_FUEL_AVERAGE_KML, v);
    }

    /** Fuel used for a trip: litres = km / (km per litre); cost = litres * price per litre. */
    public static double fuelCost(double km, double kmPerL, double pricePerL) {
        if (Double.isNaN(km) || Double.isNaN(kmPerL) || Double.isNaN(pricePerL)) return 0.0;
        if (km <= 0 || kmPerL <= 0 || pricePerL < 0) return 0.0;
        return (km / kmPerL) * pricePerL;
    }

    public static String costText(double km, double kmPerL, double pricePerL) {
        return String.format(Locale.US, "$%.2f", fuelCost(km, kmPerL, pricePerL));
    }

    public static String kmText(double km) {
        if (Double.isNaN(km) || km < 0) km = 0;
        return String.format(Locale.US, "%.1f km", km);
    }

    public static String durationText(long ms) {
        long sec = Math.max(0L, ms) / 1000L;
        long hh = sec / 3600L, mm = (sec % 3600L) / 60L;
        return hh > 0 ? String.format(Locale.US, "%d:%02d", hh, mm) : String.format(Locale.US, "%dm", (int) mm);
    }

    public static String tripLabel(int visible) {
        return visible == 1 ? "Trip B" : "Trip A";
    }
}
