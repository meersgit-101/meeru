package com.carlauncher.home.services;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/**
 * GPS speed + trip tracking (elapsed time, moving time, distance).
 * Works even without location permission (trip time keeps counting; speed reports NaN).
 */
public class GeoTracker {
    private static GeoTracker sInstance;
    private final Context ctx;
    private final LocationManager lm;
    private final List<Location> recent = new ArrayList<>();
    private double distanceMeters = 0;
    private long tripStartMs = System.currentTimeMillis();
    private float lastSpeedKmh = Float.NaN;
    private long lastFixMs = 0L;
    private Location lastLoc;
    private Location lastDistLoc;
    private boolean started = false;
    private boolean listening = false;

    private GeoTracker(Context c) {
        ctx = c.getApplicationContext();
        lm = (LocationManager) ctx.getSystemService(Context.LOCATION_SERVICE);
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
        // Distance accumulation: only from decent fixes, ignore GPS jumps
        if (loc.hasAccuracy() && loc.getAccuracy() <= 40f) {
            Location ref = lastDistLoc;
            if (ref != null) {
                float d = loc.distanceTo(ref);
                double dt = Math.max(0.5, (loc.getTime() - ref.getTime()) / 1000.0);
                if (d > 2.5f && d < 350f && (d / dt) < 70.0) { // < 252 km/h
                    distanceMeters += d;
                    lastDistLoc = loc;
                } else if (dt > 10 || d <= 2.5f) {
                    lastDistLoc = loc;
                }
            } else {
                lastDistLoc = loc;
            }
        }
        lastLoc = loc;
        if (loc.getTime() > 0 && loc.getTime() < tripStartMs) {
            // Fix older than trip start: don't let it pollute distance from before
            lastDistLoc = null;
        }
    }

    /** Current speed in km/h, or NaN if no fresh GPS fix. */
    public float speedKmh() {
        if (lastFixMs == 0L || SystemClock.elapsedRealtime() - lastFixMs > 12000L) return Float.NaN;
        return lastSpeedKmh;
    }

    public boolean hasSpeed() { return !Float.isNaN(speedKmh()); }
    public boolean hasFix() { return lastFixMs > 0 && SystemClock.elapsedRealtime() - lastFixMs < 12000L; }
    public double distanceKm() { return distanceMeters / 1000.0; }
    public double distanceMeters() { return distanceMeters; }
    public long tripDurationMs() { return Math.max(0, System.currentTimeMillis() - tripStartMs); }
    public void resetTrip() {
        tripStartMs = System.currentTimeMillis();
        distanceMeters = 0;
        lastDistLoc = null;
    }
    public boolean isStarted() { return started; }
}
