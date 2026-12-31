package com.carlauncher.home.screens;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.RitualText;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.services.AudioRitual;
import com.carlauncher.home.services.GeoTracker;
import com.carlauncher.home.views.StudioCarView;

/**
 * Goodbye ritual overlay (power-off / power-button tap): the owner's car fades in on a dark stage,
 * followed by "Goodbye, <Name>" and "TODAY'S DRIVE · X MIN · Y KM". Counts down the configured
 * delay, then shuts down (or auto-closes for a manual preview). Audio mixes over music.
 */
public class GoodbyeOverlay {

    public interface Listener {
        /** shutdown=true when triggered by power-off automation; false for a manual preview. */
        void onFinished(boolean shutdown);
    }

    public static View create(final MainActivity act, final Listener listener, final boolean manual) {
        final Theme th = act.theme;
        final Prefs prefs = act.prefs;
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};

        FrameLayout root = new FrameLayout(act);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF03050A, 0xFF060A12, 0xFF010203});
        root.setBackground(bg);
        root.setClickable(true);

        LinearLayout col = Ui.col(act);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.u(24f), Ui.u(14f), Ui.u(24f), Ui.u(12f));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top row: brand + car meta
        LinearLayout top = Ui.row(act);
        top.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView brand = Ui.medium(act, "M E E R U", 12f, 0x88A9B6C8);
        brand.setLetterSpacing(0.12f);
        top.addView(brand);
        top.addView(Ui.spacer(act));
        final Vehicle v = VehicleLibrary.get(prefs.vehicleId());
        boolean custom = !prefs.customPhotoUri().isEmpty();
        String carName = custom ? prefs.customCarName() : v.name;
        TextView carTag = Ui.medium(act, (carName == null || carName.isEmpty() ? "" : carName.toUpperCase(java.util.Locale.US)), 10.5f, 0x88A9B6C8);
        carTag.setLetterSpacing(0.14f);
        top.addView(carTag);
        col.addView(top);

        // ---- Full dark car ----
        final StudioCarView car = new StudioCarView(act);
        car.setTheme(th);
        car.setBackdrop(false);
        Bitmap bmp = CarBitmaps.loadFromPrefs(act, prefs, 1400);
        if (bmp != null) car.setCustomBitmap(bmp);
        else car.setCar(v, prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
        car.setLightSpots(prefs.lightSpots());
        car.setAmbientLights(true);
        car.setHeadlights(0f);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = Ui.u(2f);
        col.addView(car, clp);

        // ---- Big goodbye line ----
        TextView bye = Ui.title(act, RitualText.goodbyeLine(prefs.ownerName()), 46f, 0xFFF7FAFF);
        bye.setGravity(Gravity.CENTER);
        bye.setSingleLine(true);
        Ui.fitWidth(bye, 46f, 24f, 0.86f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(bye, blp);

        // ---- Today's drive line ----
        GeoTracker geo = GeoTracker.get(act);
        long durMs = geo.tripDurationMs();
        double distKm = geo.distanceKm();
        TextView drive = Ui.medium(act, RitualText.driveLine(durMs, distKm, distKm > 0.05), 13f, 0xFF9FB0C4);
        drive.setGravity(Gravity.CENTER);
        drive.setLetterSpacing(0.20f);
        drive.setSingleLine(true);
        Ui.fitWidth(drive, 13f, 8.5f, 0.90f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.gravity = Gravity.CENTER_HORIZONTAL;
        dlp.topMargin = Ui.u(12f);
        col.addView(drive, dlp);

        // ---- Countdown / controls ----
        int delay = prefs.goodbyeDelaySec();
        final int[] left = {Math.max(1, delay)};
        final TextView countdown = Ui.medium(act, "", 11.5f, 0xFF6F7E92);
        LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cl.gravity = Gravity.CENTER_HORIZONTAL;
        cl.topMargin = Ui.u(14f);
        col.addView(countdown, cl);
        updateCountdown(countdown, left[0], manual);
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (done[0]) return;
                left[0]--;
                if (left[0] <= 0) {
                    finish(root, done, handler, listener, !manual);
                } else {
                    updateCountdown(countdown, left[0], manual);
                    handler.postDelayed(this, 1000);
                }
            }
        }, 1000);

        if (manual) {
            TextView close = Ui.medium(act, "Cancel preview", 12.5f, 0xFFDCE5F0);
            close.setPadding(Ui.u(16f), Ui.u(7f), Ui.u(16f), Ui.u(7f));
            close.setBackground(Ui.ripple(Ui.roundStroke(0x22FFFFFF, 999f, 0x44FFFFFF, 1f), 0x44FFFFFF));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.gravity = Gravity.CENTER_HORIZONTAL;
            rlp.topMargin = Ui.u(8f);
            col.addView(close, rlp);
            close.setOnClickListener(v1 -> finish(root, done, handler, listener, false));
        }

        // ---- Fade-in + headlight welcome ----
        col.setAlpha(0f);
        col.animate().alpha(1f).setDuration(520).start();
        handler.postDelayed(() -> { if (!done[0]) car.blinkHeadlights(2); }, 650);

        // Audio ritual mixes over music.
        handler.postDelayed(() -> {
            if (!done[0]) AudioRitual.playGoodbye(act, null);
        }, 320);

        if (manual) {
            // Don't wait the full delay in preview: cap it.
            handler.postDelayed(() -> finish(root, done, handler, listener, false), 4600);
        }

        return root;
    }

    private static void updateCountdown(TextView tv, int sec, boolean manual) {
        tv.setText(manual ? "Goodbye preview · closes in a moment" : "Powering down in " + sec + "s");
    }

    private static void finish(View root, boolean[] done, Handler handler, Listener l, boolean shutdown) {
        if (done[0]) return;
        done[0] = true;
        handler.removeCallbacksAndMessages(null);
        final boolean[] fired = {false};
        Runnable deliver = () -> {
            if (fired[0]) return;
            fired[0] = true;
            if (l != null) l.onFinished(shutdown);
        };
        try {
            root.animate().alpha(0f).setDuration(240).withEndAction(deliver).start();
            handler.postDelayed(deliver, 420);
        } catch (Exception e) {
            deliver.run();
        }
    }
}
