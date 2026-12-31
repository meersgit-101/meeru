package com.carlauncher.home.services;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/**
 * GPS speed + Trip A / Trip B tracking (elapsed time and distance for each meter).
 * Both trips accumulate independently until their own reset and are persisted locally.
 * Works even without location permission (trip time keeps counting; speed reports NaN).
 */
public class GeoTracker {
    private static final String TRIP_PREFS = "meeru_trip_meters";
    private static final String K_A_START = "trip_a_start_ms";
    private static final String K_A_DIST = "trip_a_distance_m";
    private static final String K_B_START = "trip_b_start_ms";
    private static final String K_B_DIST = "trip_b_distance_m";

    private static GeoTracker sInstance;
    private final Context ctx;
    private final LocationManager lm;
    private final SharedPreferences tripSp;
    private final List<Location> recent = new ArrayList<>();
    // Trip A (kept as the default meter for existing callers)
    private double distanceMeters = 0;
    private long tripStartMs = System.currentTimeMillis();
    // Trip B
    private double distanceMetersB = 0;
    private long tripBStartMs = System.currentTimeMillis();
    private float lastSpeedKmh = Float.NaN;
    private long lastFixMs = 0L;
    private Location lastLoc;
    private Location lastDistLoc;
    private boolean started = false;
    private boolean listening = false;

    private GeoTracker(Context c) {
        ctx = c.getApplicationContext();
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
        tripSp = ctx.getSharedPreferences(TRIP_PREFS, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        tripStartMs = tripSp.getLong(K_A_START, now);
        distanceMeters = Double.longBitsToDouble(tripSp.getLong(K_A_DIST, Double.doubleToRawLongBits(0.0)));
        tripBStartMs = tripSp.getLong(K_B_START, now);
        distanceMetersB = Double.longBitsToDouble(tripSp.getLong(K_B_DIST, Double.doubleToRawLongBits(0.0)));
        if (!tripSp.contains(K_A_START)) {
            tripSp.edit().putLong(K_A_START, tripStartMs).putLong(K_B_START, tripBStartMs).apply();
        }
    }

    public static synchronized GeoTracker get(Context c) {
        if (sInstance == null) sInstance = new GeoTracker(c);
        return sInstance;
    }

    public static boolean hasPermission(Context c) {
        return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    @SuppressLint("MissingPermission")
    public void start() {
        started = true;
        if (!hasPermission(ctx) || lm == null) return;
        if (listening) return;
        listening = true;
        try {
            // Seed from last known fix for immediate speed / distance continuity
            Location best = null;
            for (String p : lm.getAllProviders()) {
                try {
                    Location l = lm.getLastKnownLocation(p);
                    if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
                } catch (Throwable ignored) {}
            }
            if (best != null) onLocation(best);
        } catch (Throwable ignored) {}
        LocationListener listener = new LocationListener() {
            @Override public void onLocationChanged(Location location) { onLocation(location); }
            @Override public void onStatusChanged(String provider, int status, Bundle extras) {}
            @Override public void onProviderEnabled(String provider) {}
            @Override public void onProviderDisabled(String provider) {}
        };
        try {
            if (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener);
            }
            if (lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)) {
                lm.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 3000L, 5f, listener);
            }
        } catch (Throwable ignored) {}
    }

    private void onLocation(Location loc) {
        if (loc == null) return;
        long now = SystemClock.elapsedRealtime();
        lastFixMs = now;
        if (loc.hasSpeed()) {
            lastSpeedKmh = loc.getSpeed() * 3.6f;
        } else if (lastLoc != null && loc.getTime() > lastLoc.getTime()) {
            float d = loc.distanceTo(lastLoc);
            double dt = (loc.getTime() - lastLoc.getTime()) / 1000.0;
            if (dt > 0.2) lastSpeedKmh = (float) (d / dt * 3.6);
        }
        // Distance accumulation: only from decent fixes, ignore GPS jumps.
        // Each trip meter only counts fixes newer than its own start time, so resetting one
        // meter never disturbs the other.
        if (loc.hasAccuracy() && loc.getAccuracy() <= 40f) {
            Location ref = lastDistLoc;
            if (ref != null) {
                float d = loc.distanceTo(ref);
                double dt = Math.max(0.5, (loc.getTime() - ref.getTime()) / 1000.0);
                if (d > 2.5f && d < 350f && (d / dt) < 70.0) { // < 252 km/h
                    long t = loc.getTime();
                    if (t <= 0 || t >= tripStartMs) distanceMeters += d;
                    if (t <= 0 || t >= tripBStartMs) distanceMetersB += d;
                    lastDistLoc = loc;
                    saveTrips();
                } else if (dt > 10 || d <= 2.5f) {
                    lastDistLoc = loc;
                }
            } else {
                lastDistLoc = loc;
            }
        }
        lastLoc = loc;
    }

    private void saveTrips() {
        tripSp.edit()
                .putLong(K_A_START, tripStartMs)
                .putLong(K_A_DIST, Double.doubleToRawLongBits(distanceMeters))
                .putLong(K_B_START, tripBStartMs)
                .putLong(K_B_DIST, Double.doubleToRawLongBits(distanceMetersB))
                .apply();
    }

    /** Current speed in km/h, or NaN if no fresh GPS fix. */
    public float speedKmh() {
        if (lastFixMs == 0L || SystemClock.elapsedRealtime() - lastFixMs > 12000L) return Float.NaN;
        return lastSpeedKmh;
    }

    public boolean hasSpeed() { return !Float.isNaN(speedKmh()); }
    public boolean hasFix() { return lastFixMs > 0 && SystemClock.elapsedRealtime() - lastFixMs < 12000L; }

    /** Trip A distance (kept for existing callers). */
    public double distanceKm() { return distanceKm(0); }
    public double distanceMeters() { return distanceMeters(0); }

    public double distanceKm(int trip) {
        return (trip == 1 ? distanceMetersB : distanceMeters) / 1000.0;
    }

    public double distanceMeters(int trip) {
        return trip == 1 ? distanceMetersB : distanceMeters;
    }

    /** Trip A elapsed time (kept for existing callers). */
    public long tripDurationMs() { return tripDurationMs(0); }

    public long tripDurationMs(int trip) {
        long start = trip == 1 ? tripBStartMs : tripStartMs;
        return Math.max(0, System.currentTimeMillis() - start);
    }

    /** Reset Trip A (kept for existing callers). */
    public void resetTrip() { resetTrip(0); }

    /** Reset only the chosen meter (0 = Trip A, 1 = Trip B); the other keeps counting. */
    public void resetTrip(int trip) {
        long now = System.currentTimeMillis();
        if (trip == 1) {
            tripBStartMs = now;
            distanceMetersB = 0;
        } else {
            tripStartMs = now;
            distanceMeters = 0;
        }
        saveTrips();
    }

    public boolean isStarted() { return started; }
}
