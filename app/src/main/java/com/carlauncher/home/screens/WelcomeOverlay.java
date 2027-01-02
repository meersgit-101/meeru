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
import com.carlauncher.home.core.BrandLogos;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.RitualText;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.services.AudioRitual;
import com.carlauncher.home.views.EmblemRevealView;
import com.carlauncher.home.views.StudioCarView;

import java.util.Calendar;

/**
 * Welcome ritual overlay: a dark emblem illuminates, stretches into a horizontal line of light,
 * then dissolves into the owner's studio car with glowing headlights. Beneath the car sit the
 * custom greeting ("Welcome to Honda Airlines, Saad") and the time-of-day eyebrow
 * ("GOOD EVENING · ALL SYSTEMS READY"). The overlay fades out into the home dashboard.
 * Audio (chime / spoken greeting with the owner's name / custom clip) mixes over music.
 */
public class WelcomeOverlay {

    public interface Listener {
        void onFinished();
    }

    public static View create(final MainActivity act, final Listener listener, boolean force) {
        final Theme th = act.theme;
        final Prefs prefs = act.prefs;
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};

        FrameLayout root = new FrameLayout(act);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF070B12, 0xFF03050A, 0xFF010203});
        root.setBackground(bg);
        root.setClickable(true);

        LinearLayout col = Ui.col(act);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        col.setPadding(Ui.u(24f), Ui.u(16f), Ui.u(24f), Ui.u(14f));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top row: brand + skip
        LinearLayout top = Ui.row(act);
        top.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView brand = Ui.medium(act, "M E E R U", 12.5f, th.accentGlow);
        brand.setLetterSpacing(0.12f);
        top.addView(brand);
        top.addView(Ui.spacer(act));
        TextView skip = Ui.medium(act, "Skip", 12.5f, 0xFFC9D3E0);
        skip.setPadding(Ui.u(14f), Ui.u(6f), Ui.u(14f), Ui.u(6f));
        skip.setBackground(Ui.round(0x33FFFFFF, 999f));
        skip.setOnClickListener(v -> fadeOutAndFinish(root, done, handler, listener));
        top.addView(skip);
        col.addView(top);

        // ---- Stage: emblem → line of light → car ----
        FrameLayout stage = new FrameLayout(act);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.topMargin = Ui.u(2f);
        col.addView(stage, slp);

        final EmblemRevealView emblem = new EmblemRevealView(act);
        emblem.setTheme(th);
        emblem.setBrand(BrandLogos.resolve(prefs.brandLogo(), prefs.vehicleId()));
        stage.addView(emblem, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final StudioCarView car = new StudioCarView(act);
        car.setTheme(th);
        car.setBackdrop(false);
        car.setLightSpots(prefs.lightSpots());
        car.setAmbientLights(th.night);
        car.setAlpha(0f);
        stage.addView(car, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Greeting text under the car ----
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        final TextView greeting = Ui.title(act, prefs.welcomeLine(), 40f, 0xFFF7FAFF);
        greeting.setGravity(Gravity.CENTER);
        greeting.setSingleLine(true);
        greeting.setAlpha(0f);
        Ui.fitWidth(greeting, 40f, 20f, 0.86f);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.gravity = Gravity.CENTER_HORIZONTAL;
        glp.topMargin = Ui.u(2f);
        col.addView(greeting, glp);

        final TextView eyebrow = Ui.medium(act, RitualText.welcomeEyebrow(hour), 12f, th.accentGlow);
        eyebrow.setGravity(Gravity.CENTER);
        eyebrow.setLetterSpacing(0.22f);
        eyebrow.setSingleLine(true);
        eyebrow.setAlpha(0f);
        Ui.fitWidth(eyebrow, 12f, 8.5f, 0.9f);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.gravity = Gravity.CENTER_HORIZONTAL;
        elp.topMargin = Ui.u(7f);
        col.addView(eyebrow, elp);

        final Vehicle v = VehicleLibrary.get(prefs.vehicleId());
        final boolean custom = !prefs.customPhotoUri().isEmpty();
        String carMeta = custom
                ? "Custom build · " + Cities.name(prefs.cityIndex())
                : v.name + " · " + v.years + " · " + Cities.name(prefs.cityIndex());
        final TextView meta = Ui.body(act, carMeta, 11.5f, 0xFF8494AA);
        meta.setGravity(Gravity.CENTER);
        meta.setSingleLine(true);
        meta.setAlpha(0f);
        Ui.fitWidth(meta, 11.5f, 8.5f, 0.86f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.gravity = Gravity.CENTER_HORIZONTAL;
        mlp.topMargin = Ui.u(8f);
        col.addView(meta, mlp);

        // ---- Sequence ----
        emblem.play(2500, () -> {
            if (done[0]) return;
            Bitmap bmp = CarBitmaps.loadFromPrefs(act, prefs, 1400);
            if (bmp != null) car.setCustomBitmap(bmp);
            else car.setCar(v, prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
            car.setHeadlights(0f);
            car.animate().alpha(1f).setDuration(420).start();
            car.playReveal();
            // Two distinct headlight flashes after the reveal sweep settles
            handler.postDelayed(() -> {
                if (done[0]) return;
                car.setHeadlights(0f);
                car.blinkHeadlights(2);
            }, 1350);
            AudioRitual.playWelcome(act, null);
        });

        // Greeting text fades in once the car is visible, then everything fades into home.
        handler.postDelayed(() -> {
            if (done[0]) return;
            greeting.animate().alpha(1f).translationY(0f).setDuration(420).start();
            eyebrow.animate().alpha(1f).setDuration(520).start();
            meta.animate().alpha(1f).setDuration(520).start();
        }, 1900);

        handler.postDelayed(() -> fadeOutAndFinish(root, done, handler, listener), 5800);
        root.setOnClickListener(v1 -> fadeOutAndFinish(root, done, handler, listener));

        return root;
    }

    private static void fadeOutAndFinish(View root, boolean[] done, Handler handler, Listener l) {
        if (done[0]) return;
        done[0] = true;
        handler.removeCallbacksAndMessages(null);
        final boolean[] fired = {false};
        Runnable deliver = () -> {
            if (fired[0]) return;
            fired[0] = true;
            if (l != null) l.onFinished();
        };
        try {
            root.animate().alpha(0f).setDuration(260).withEndAction(deliver).start();
            // Safety net in case the animation is skipped.
            handler.postDelayed(deliver, 420);
        } catch (Exception e) {
            deliver.run();
        }
    }
}
