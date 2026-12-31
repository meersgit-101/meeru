package com.carlauncher.home.services;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

import com.carlauncher.home.R;

/**
 * Minimal foreground service that keeps the process eligible for MediaProjection playback capture
 * while the visualizer is listening. It records nothing; only the visualizer's band energy exists.
 */
public class AudioCaptureService extends Service {
    private static final String CHANNEL_ID = "meeru_audio_capture";
    private static final int NOTIF_ID = 7401;
    public static final String ACTION_STOP = "com.meeru.action.STOP_AUDIO_CAPTURE";

    public static void start(Context ctx) {
        try {
            Intent i = new Intent(ctx, AudioCaptureService.class);
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
            else ctx.startService(i);
        } catch (Throwable ignored) {}
    }

    public static void stop(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, AudioCaptureService.class));
        } catch (Throwable ignored) {}
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        try {
            startForeground(NOTIF_ID, buildNotification());
        } catch (Throwable t) {
            // If the platform refuses the foreground promotion, stop quietly; the visualizer will
            // report capture as unavailable rather than pretending to listen.
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification buildNotification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL_ID, "Visualizer audio capture",
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription("Shown while Meeru's visualizer reacts to system audio");
                ch.setShowBadge(false);
                nm.createNotificationChannel(ch);
            }
            b = new Notification.Builder(this, CHANNEL_ID);
        } else {
            b = new Notification.Builder(this);
        }
        return b.setSmallIcon(R.drawable.ic_music)
                .setContentTitle("Meeru visualizer")
                .setContentText("Reacting to system audio · nothing is recorded or saved")
                .setOngoing(true)
                .setCategory(Notification.CATEGORY_SERVICE)
                .build();
    }

    @Override public IBinder onBind(Intent intent) { return null; }
}
