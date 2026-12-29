package com.carlauncher.home.screens;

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
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.RitualText;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.services.WeatherService;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Minimal clock screen (power-button long-press): only the time, date and the selected city with its
 * temperature. Tap anywhere (or Back) to return to the dashboard.
 */
public class ClockOverlay {
    public interface Listener { void onClosed(); }

    public static View create(final MainActivity act, final Listener listener) {
        final Theme th = act.theme;
        final Prefs prefs = act.prefs;
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};

        FrameLayout root = new FrameLayout(act);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF03050A, 0xFF060A12, 0xFF010204});
        root.setBackground(bg);
        root.setClickable(true);

        LinearLayout col = Ui.col(act);
        col.setGravity(Gravity.CENTER);
        col.setPadding(Ui.u(24f), Ui.u(24f), Ui.u(24f), Ui.u(28f));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final TextView clock = Ui.title(act, "00:00", 150f, 0xFFF7FAFF);
        clock.setGravity(Gravity.CENTER);
        clock.setIncludeFontPadding(false);
        clock.setLetterSpacing(0.02f);
        col.addView(clock);

        final TextView date = Ui.medium(act, "", 18f, 0xFF9FB0C4);
        date.setGravity(Gravity.CENTER);
        date.setLetterSpacing(0.16f);
        LinearLayout.LayoutParams dlp = wrapCenter();
        dlp.topMargin = Ui.u(2f);
        col.addView(date, dlp);

        // Thin accent divider
        View line = new View(act);
        line.setBackground(Ui.gradientStroke(Theme.withAlpha(th.accent, 0), Theme.withAlpha(th.accent, 180), 4f, 0x00000000, 0f));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(Ui.u(74f), Math.max(2, Ui.u(2f)));
        llp.topMargin = Ui.u(22f);
        llp.bottomMargin = Ui.u(18f);
        llp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(line, llp);

        final TextView place = Ui.title(act, "", 34f, 0xFFF7FAFF);
        place.setGravity(Gravity.CENTER);
        col.addView(place, wrapCenter());

        final TextView weatherSub = Ui.body(act, "", 14f, 0xFF93A2B6);
        weatherSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wlp = wrapCenter();
        wlp.topMargin = Ui.u(6f);
        col.addView(weatherSub, wlp);

        TextView hint = Ui.medium(act, "Tap anywhere to return", 12f, 0xFF6F7E92);
        hint.setLetterSpacing(0.14f);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = Ui.u(26f);
        root.addView(hint, hlp);

        final WeatherService.Weather cached = WeatherService.cached(act);
        final WeatherService.Weather[] weatherRef = {cached};
        final Runnable refreshPlace = new Runnable() {
            @Override public void run() {
                if (done[0]) return;
                Date now = new Date();
                String time = new SimpleDateFormat("HH:mm", Locale.US).format(now);
                String day = new SimpleDateFormat("EEEE, d MMMM", Locale.US).format(now).toUpperCase(Locale.US);
                Ui.setFitWidth(clock, time, 150f, 80f, 0.86f);
                Ui.setFitWidth(date, day, 18f, 12f, 0.86f);
                String city = Cities.name(prefs.cityIndex());
                Float temp = null;
                WeatherService.Weather w = weatherRef[0];
                if (w != null && w.cityIndex == prefs.cityIndex()) temp = w.tempC;
                Ui.setFitWidth(place, RitualText.placeTemp(city, temp), 34f, 22f, 0.86f);
                if (w != null && w.cityIndex == prefs.cityIndex()) {
                    String desc = w.description == null || w.description.isEmpty() ? "Weather" : w.description;
                    weatherSub.setText(desc + "  ·  H " + Math.round(w.highC) + "°  L " + Math.round(w.lowC) + "°");
                } else {
                    weatherSub.setText(temp == null ? "Fetching weather for " + city + "…" : "");
                }
                handler.postDelayed(this, 1000);
            }
        };
        refreshPlace.run();

        // Refresh the city weather once while the clock screen is open.
        if (cached == null || cached.cityIndex != prefs.cityIndex()
                || System.currentTimeMillis() - cached.fetchedAt > 20L * 60 * 1000) {
            WeatherService.fetch(act, prefs.cityIndex(), (w, error) -> {
                if (done[0] || w == null) return;
                weatherRef[0] = w;
            });
        }

        Runnable closeAction = () -> finish(done, handler, listener);
        root.setOnClickListener(v -> { if (closeAction != null) closeAction.run(); });
        // Auto-dismiss after 30 s in case the screen is left unattended.
        handler.postDelayed(() -> finish(done, handler, listener), 30000);
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(260).start();
        return root;
    }

    private static LinearLayout.LayoutParams wrapCenter() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }

    private static void finish(boolean[] done, Handler handler, Listener l) {
        if (done[0]) return;
        done[0] = true;
        handler.removeCallbacksAndMessages(null);
        if (l != null) l.onClosed();
    }
}
