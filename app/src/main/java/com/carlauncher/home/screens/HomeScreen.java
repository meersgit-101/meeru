package com.carlauncher.home.screens;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.LightSpots;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.RitualText;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.TripMath;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.core.WidgetCatalog;
import com.carlauncher.home.obd.ObdData;
import com.carlauncher.home.obd.ObdManager;
import com.carlauncher.home.services.AutoBridge;
import com.carlauncher.home.services.GeoTracker;
import com.carlauncher.home.services.MapsNavStore;
import com.carlauncher.home.services.WeatherService;
import com.carlauncher.home.views.BadgeView;
import com.carlauncher.home.views.MapPreviewView;
import com.carlauncher.home.views.StudioCarView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Home dashboard. Two selectable styles:
 *  - Classic: studio car stage, adaptive live tiles, map card, Android Auto card, dock.
 *  - Showroom Stage: left rail (clock, Navigation/Music/Phone/Apps, brightness/mic), centre car with
 *    model title, right map + music cards, bottom row of up-to-5 pill widgets.
 * Widgets are chosen by the user (max 5, removable) and OBD-only widgets are hidden while no OBD-II
 * adapter is connected, so the home screen never shows empty "—" tiles. Data is never faked.
 */
public class HomeScreen extends Screen {
    private static final long WEATHER_TTL = 20L * 60 * 1000;

    private TextView clockTv, dateTv, greetTv, weatherTopTv;
    private TextView stageClockTv, stageDateTv, stageGreetTv, stageCarTitle, stageCarSub;
    private TextView mapTitleTv, mapSubTv;
    private LinearLayout tilesContainer, pillContainer;
    private StudioCarView carView;
    private MapPreviewView mapView;
    private TextView aaStatusTv, aaBridgeTv;
    private ImageView holdWeatherIcon;
    private WeatherService.Weather weather;
    private boolean fetchingWeather = false;
    private final List<TileHolder> holders = new ArrayList<>();
    private final List<TileHolder> pillHolders = new ArrayList<>();
    private ObdManager.Listener obdListener;
    private boolean lastObdConnected = false;
    private String layoutMode = "landscape"; // landscape | ultrawide | portrait | stage | stagePortrait
    private boolean stageMusicPlaying = false;
    private ImageView stagePlayIcon;

    private static class TileHolder {
        String id;
        LinearLayout card;
        ImageView icon;
        TextView value, sub, title, side;
        boolean pill;
    }

    private static class WVal {
        String value = "—";
        String sub = "";
        String side = "";
        int color;
        int iconColor;
    }

    public HomeScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        weather = WeatherService.cached(act);
        tilesContainer = null;
        pillContainer = null;
        mapTitleTv = null;
        mapSubTv = null;
        holders.clear();
        pillHolders.clear();
        boolean stage = prefs.homeStyle() == 1;

        LinearLayout root = baseRoot();
        boolean stageLandscape = stage && !Ui.portrait;
        root.setPadding(Ui.u(16f), stageLandscape ? Ui.u(10f) : Ui.u(10f), Ui.u(16f), Ui.u(8f));
        // Layered dark gradient + soft light pools so translucent glass widgets have depth behind them.
        GradientDrawable baseGrad = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF16263A, 0xFF0C1826, 0xFF04070D});
        GradientDrawable glowGrad = new GradientDrawable(GradientDrawable.Orientation.TR_BL,
                new int[]{Theme.withAlpha(th.accent, 40), 0x00000000, 0x00000000});
        root.setBackground(new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{glowGrad, baseGrad}));

        View content;
        if (stageLandscape) {
            layoutMode = "stage";
            content = buildStage();
        } else if (stage) {
            layoutMode = "stagePortrait";
            root.addView(buildTopBar());
            content = buildStagePortrait();
        } else if (Ui.portrait) {
            layoutMode = "portrait";
            root.addView(buildTopBar());
            content = buildPortrait();
        } else if (Ui.ultrawide) {
            layoutMode = "ultrawide";
            root.addView(buildTopBar());
            content = buildUltrawide();
        } else {
            layoutMode = "landscape";
            root.addView(buildTopBar());
            content = buildLandscape();
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = stageLandscape ? 0 : Ui.u(8f);
        root.addView(content, clp);

        // OBD listener: hide/show OBD-only widgets when the adapter connects or disconnects.
        lastObdConnected = ObdManager.get(act).latest().connected;
        obdListener = (data, status, connected) -> {
            if (destroyed) return;
            if (connected != lastObdConnected) {
                lastObdConnected = connected;
                rebuildWidgets();
            } else {
                updateWidgets();
            }
            updateAaCard();
        };
        ObdManager.get(act).addListener(obdListener);

        // Deferred updates so layout can settle first
        handler.post(() -> {
            if (destroyed) return;
            updateClock();
            updateWidgets();
            updateMapWidget();
            refreshWeather(false);
            if (carView != null) {
                updateCustomLights();
                carView.setAlpha(0f);
                carView.animate().alpha(1f).setDuration(420).start();
                carView.playReveal();
            }
        });
        startTicker();
        return root;
    }

    @Override public void onDestroy() {
        super.onDestroy();
        if (obdListener != null) ObdManager.get(act).removeListener(obdListener);
    }

    @Override public void onResume() {
        updateMapWidget();
        updateCustomLights();
    }

    @Override protected void onTick() {
        updateClock();
        updateWidgets();
        updateMapWidget();
        updateCustomLights();
        if (weather == null || System.currentTimeMillis() - weather.fetchedAt > WEATHER_TTL) refreshWeather(false);
    }

    /** Light the custom car's headlight/taillight spots in night mode or when brightness is under 50%. */
    private void updateCustomLights() {
        if (carView == null) return;
        int brightness = -1;
        try {
            brightness = Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1);
            // In adaptive-brightness mode SCREEN_BRIGHTNESS can be stale; use the window's actual level too.
            android.view.WindowManager.LayoutParams lp = act.getWindow().getAttributes();
            if (lp.screenBrightness >= 0f) {
                int winB = Math.round(lp.screenBrightness * 255f);
                if (brightness < 0) brightness = winB;
                else brightness = Math.min(brightness, winB);
            }
        } catch (Throwable ignored) {}
        carView.setLightSpots(prefs.lightSpots());
        carView.setAmbientLights(LightSpots.lightsOn(th.night, brightness));
    }

    /** Show live Google Maps navigation (from its notification) inside the map widget while it runs. */
    private void updateMapWidget() {
        if (mapTitleTv == null && mapSubTv == null) return;
        MapsNavStore.NavInfo nav = MapsNavStore.get();
        boolean active = nav != null && nav.updatedAt > 0
                && System.currentTimeMillis() - nav.updatedAt < 30L * 60 * 1000;
        String title, sub;
        if (active) {
            title = nav.title == null || nav.title.isEmpty() ? "Google Maps navigation" : nav.title;
            sub = nav.detail == null || nav.detail.isEmpty() ? "Navigation active in Google Maps" : nav.detail;
        } else {
            title = "Maps · Navigation";
            sub = "Tap to open Google Maps";
        }
        if (mapTitleTv != null) mapTitleTv.setText(title);
        if (mapSubTv != null) mapSubTv.setText(sub);
        if (mapView != null) mapView.setNavigation(active ? title : "", active ? sub : "");
    }

    // ---------------------- Top bar (Classic) ----------------------

    private View buildTopBar() {
        LinearLayout bar = Ui.row(act);
        bar.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        BadgeView badge = new BadgeView(act);
        badge.setTheme(th);
        badge.setLevel(1f);
        badge.startIdlePulse();
        bar.addView(badge, new LinearLayout.LayoutParams(Ui.u(40f), Ui.u(40f)));
        bar.addView(Ui.vSpace(act, 10f));

        LinearLayout titles = Ui.col(act);
        greetTv = Ui.medium(act, greeting() + " · " + Ui.ellipsize(carDisplayName(), 22), 15.5f, th.text);
        titles.addView(greetTv);
        dateTv = Ui.body(act, "", 12f, th.textDim);
        titles.addView(dateTv);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        bar.addView(titles, tlp);

        // Weather pill
        LinearLayout wPill = Ui.row(act);
        wPill.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 999f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        wPill.setPadding(Ui.u(11f), Ui.u(6f), Ui.u(13f), Ui.u(6f));
        wPill.setClickable(true);
        wPill.setOnClickListener(v -> refreshWeather(true));
        ImageView wIcon = Ui.icon(act, R.drawable.ic_weather_sun, th.accentGlow, 17f);
        holdWeatherIcon = wIcon;
        wPill.addView(wIcon);
        wPill.addView(Ui.vSpace(act, 6f));
        weatherTopTv = Ui.medium(act, "—  " + Cities.name(prefs.cityIndex()), 13f, th.text);
        wPill.addView(weatherTopTv);
        if (!Ui.portrait) {
            bar.addView(wPill);
            bar.addView(Ui.vSpace(act, 8f));
        }

        // Clock
        clockTv = Ui.title(act, "00:00", 26f, th.text);
        if (!Ui.portrait) {
            bar.addView(clockTv);
            bar.addView(Ui.vSpace(act, 10f));
        }

        // Power: tap → power menu, long-press → minimal clock + location temperature screen
        LinearLayout power = Ui.row(act);
        power.setGravity(Gravity.CENTER);
        power.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 13f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        power.setPadding(Ui.u(9f), Ui.u(9f), Ui.u(9f), Ui.u(9f));
        power.addView(Ui.icon(act, R.drawable.ic_power, th.text, 18f));
        power.setOnClickListener(v -> showPowerMenu());
        power.setOnLongClickListener(v -> { act.showClock(); return true; });
        bar.addView(power);
        bar.addView(Ui.vSpace(act, 8f));

        // Settings
        LinearLayout settings = Ui.row(act);
        settings.setGravity(Gravity.CENTER);
        settings.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 13f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        settings.setPadding(Ui.u(9f), Ui.u(9f), Ui.u(9f), Ui.u(9f));
        settings.addView(Ui.icon(act, R.drawable.ic_settings, th.text, 18f));
        settings.setOnClickListener(v -> act.open("settings"));
        bar.addView(settings);
        return bar;
    }

    private void showPowerMenu() {
        String[] items = {"Goodbye & power off", "Preview goodbye (don't power off)", "Restart onboarding"};
        new AlertDialog.Builder(act)
                .setTitle("Meeru")
                .setItems(items, (d, which) -> {
                    if (which == 0) act.showGoodbye(false);
                    else if (which == 1) act.showGoodbye(true);
                    else { prefs.setOnboarded(false); act.open("onboarding"); }
                })
                .show();
    }

    private String greeting() {
        return RitualText.timeOfDay(Calendar.getInstance().get(Calendar.HOUR_OF_DAY));
    }

    private void updateClock() {
        Date now = new Date();
        String time = new SimpleDateFormat("HH:mm", Locale.US).format(now);
        String date = new SimpleDateFormat("EEEE, d MMMM", Locale.US).format(now);
        if (clockTv != null) clockTv.setText(time);
        if (dateTv != null) dateTv.setText(date);
        if (greetTv != null) greetTv.setText(greeting() + " · " + Ui.ellipsize(carDisplayName(), 22));
        if (stageClockTv != null) stageClockTv.setText(time);
        if (stageDateTv != null) stageDateTv.setText(new SimpleDateFormat("EEE d MMM", Locale.US).format(now));
        if (stageGreetTv != null) {
            stageGreetTv.setText((greeting() + " · " + prefs.ownerName()).toUpperCase(Locale.US));
        }
    }

    // ---------------------- Showroom Stage layout (ref-1) ----------------------

    private View buildStage() {
        LinearLayout wrap = Ui.col(act);
        wrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout body = Ui.row(act);
        body.setGravity(Gravity.TOP);
        body.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Left rail ----
        body.addView(buildRail(), new LinearLayout.LayoutParams(Ui.u(80f), ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Centre: car + model title ----
        LinearLayout center = Ui.col(act);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.42f);
        clp.leftMargin = Ui.u(10f);
        clp.rightMargin = Ui.u(10f);
        stageGreetTv = Ui.medium(act, "", 10f, th.accentGlow);
        stageGreetTv.setLetterSpacing(0.18f);
        stageGreetTv.setGravity(Gravity.CENTER);
        center.addView(stageGreetTv);

        carView = new StudioCarView(act);
        applyCarTo(carView);
        carView.setClickable(true);
        carView.setOnClickListener(v -> act.open("garage"));
        LinearLayout.LayoutParams carLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        carLp.topMargin = Ui.u(2f);
        center.addView(carView, carLp);

        Vehicle v = currentVehicle();
        boolean custom = !prefs.customPhotoUri().isEmpty();
        String titleText = carDisplayName().toUpperCase(Locale.US);
        stageCarTitle = Ui.title(act, titleText, 28f, th.text);
        stageCarTitle.setGravity(Gravity.CENTER);
        stageCarTitle.setSingleLine(true);
        stageCarTitle.setLetterSpacing(0.06f);
        Ui.fitText(stageCarTitle, 28f, 15f, Ui.screenW * 0.36f);
        center.addView(stageCarTitle, wrapCenter());

        String subText;
        if (custom) {
            subText = prefs.customCarTag().toUpperCase(Locale.US) + " · " + prefs.plateText();
        } else {
            String tag = v.tagline == null ? "" : v.tagline.toUpperCase(Locale.US);
            subText = tag + " · " + v.years;
        }
        stageCarSub = Ui.medium(act, subText, 11f, th.textDim);
        stageCarSub.setGravity(Gravity.CENTER);
        stageCarSub.setSingleLine(true);
        stageCarSub.setLetterSpacing(0.12f);
        Ui.fitText(stageCarSub, 11f, 8f, Ui.screenW * 0.36f);
        LinearLayout.LayoutParams slp = wrapCenter();
        slp.topMargin = Ui.u(4f);
        slp.bottomMargin = Ui.u(2f);
        center.addView(stageCarSub, slp);
        body.addView(center, clp);

        // ---- Right column: map + music ----
        LinearLayout right = Ui.col(act);
        right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.0f));
        right.addView(buildStageMapCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        right.addView(Ui.hSpace(act, 9f));
        right.addView(buildStageMusicCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(128f)));
        body.addView(right);

        wrap.addView(body);
        wrap.addView(Ui.hSpace(act, 8f));

        // ---- Bottom pill widgets ----
        pillContainer = Ui.row(act);
        pillContainer.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(54f)));
        rebuildPills();
        wrap.addView(pillContainer);
        return wrap;
    }

    private LinearLayout buildRail() {
        LinearLayout rail = Ui.col(act);
        rail.setGravity(Gravity.CENTER_HORIZONTAL);
        rail.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 22f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        rail.setPadding(Ui.u(6f), Ui.u(11f), Ui.u(6f), Ui.u(10f));

        stageClockTv = Ui.title(act, "00:00", 18f, th.text);
        stageClockTv.setGravity(Gravity.CENTER);
        stageClockTv.setSingleLine(true);
        rail.addView(stageClockTv);
        stageDateTv = Ui.body(act, "", 8.5f, th.textDim);
        stageDateTv.setGravity(Gravity.CENTER);
        stageDateTv.setSingleLine(true);
        rail.addView(stageDateTv);
        stageClockTv.setClickable(true);
        stageClockTv.setOnClickListener(v -> showClock());
        stageClockTv.setOnLongClickListener(v -> { showPowerMenu(); return true; });
        rail.addView(space(10f));

        rail.addView(railItem(R.drawable.ic_location, "Navigation", true, this::openGoogleMaps, null));
        rail.addView(railItem(R.drawable.ic_music, railMusicLabel(), false,
                () -> launchRailShortcut(true, () -> act.open("visualizer")), () -> showAppPicker(true)));
        rail.addView(railItem(R.drawable.ic_phone, railPhoneLabel(), false,
                () -> launchRailShortcut(false, this::openDialer), () -> showAppPicker(false)));
        rail.addView(railItem(R.drawable.ic_settings, "Settings", false, () -> act.open("settings"), null));

        View flex = new View(act);
        flex.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        rail.addView(flex);

        rail.addView(railItem(R.drawable.ic_brightness, "Look", false, () -> act.openSettings("appearance"), null));
        rail.addView(railItem(R.drawable.ic_mic, "Voice", false, () -> act.open("visualizer"), null));
        rail.addView(railItem(R.drawable.ic_power, "Power", false, this::showPowerMenu, null));
        return rail;
    }

    private LinearLayout railItem(int iconRes, String label, boolean active, Runnable onClick, Runnable onLongClick) {
        LinearLayout item = Ui.col(act);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setClickable(true);
        item.setFocusable(true);
        item.setPadding(Ui.u(3f), Ui.u(6f), Ui.u(3f), Ui.u(6f));
        item.setBackground(active
                ? Ui.roundStroke(th.accentAlpha(30), 14f, th.accentAlpha(120), 1f)
                : Ui.ripple(Ui.round(0x00000000, 14f), th.accentAlpha(50)));
        item.addView(Ui.icon(act, iconRes, active ? th.accent : th.textDim, 19f));
        item.addView(Ui.hSpace(act, 3f));
        TextView t = Ui.medium(act, label, 8.5f, active ? th.accent : th.textDim);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        Ui.fitText(t, 8.5f, 6f, Ui.u(66f));
        item.addView(t);
        item.setOnClickListener(v -> onClick.run());
        if (onLongClick != null) item.setOnLongClickListener(v -> { onLongClick.run(); return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.u(3f);
        item.setLayoutParams(lp);
        return item;
    }

    private String railMusicLabel() {
        String l = prefs.railMusicLabel();
        return l == null || l.isEmpty() ? "Music" : l;
    }

    private String railPhoneLabel() {
        String l = prefs.railPhoneLabel();
        return l == null || l.isEmpty() ? "Phone" : l;
    }

    private void launchRailShortcut(boolean music, Runnable fallback) {
        String pkg = music ? prefs.railMusicPkg() : prefs.railPhonePkg();
        if (pkg == null || pkg.isEmpty()) {
            fallback.run();
            return;
        }
        String err = AutoBridge.launchApp(act, pkg);
        if (err != null) {
            String label = music ? railMusicLabel() : railPhoneLabel();
            act.toast("Couldn't open " + label + " — long-press to pick another app");
        }
    }

    /** App library picker for the rail's Music / Phone shortcut (long-press to open). */
    private void showAppPicker(final boolean music) {
        final List<String[]> apps = new ArrayList<>();
        try {
            PackageManager pm = act.getPackageManager();
            Intent main = new Intent(Intent.ACTION_MAIN, null);
            main.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(main, 0);
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : ris) {
                if (ri == null || ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(act.getPackageName()) || !seen.add(pkg)) continue;
                CharSequence cs = ri.loadLabel(pm);
                String label = cs == null ? pkg : cs.toString().trim();
                if (label.isEmpty()) label = pkg;
                apps.add(new String[]{pkg, label});
            }
            Collections.sort(apps, new Comparator<String[]>() {
                @Override public int compare(String[] a, String[] b) { return a[1].compareToIgnoreCase(b[1]); }
            });
        } catch (Throwable ignored) {}
        final String[] labels = new String[apps.size() + 1];
        labels[0] = music ? "Default · Music (Visualizer)" : "Default · Phone (dialer)";
        for (int i = 0; i < apps.size(); i++) labels[i + 1] = apps.get(i)[1];
        new AlertDialog.Builder(act)
                .setTitle(music ? "Choose app for Music button" : "Choose app for Phone button")
                .setItems(labels, (d, which) -> {
                    if (which == 0) {
                        prefs.setRailShortcut(music, "", "");
                    } else {
                        String[] app = apps.get(which - 1);
                        prefs.setRailShortcut(music, app[0], app[1]);
                    }
                    act.rebuild();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private View buildStageMapCard() {
        FrameLayout wrap = new FrameLayout(act);
        wrap.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 20f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        wrap.setClipToOutline(true);

        mapView = new MapPreviewView(act);
        mapView.setTheme(th);
        mapView.setCity(prefs.cityIndex());
        wrap.addView(mapView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout over = Ui.col(act);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x88000000, 0xCC000000});
        over.setBackground(g);
        over.setPadding(Ui.u(13f), Ui.u(26f), Ui.u(13f), Ui.u(10f));
        mapTitleTv = Ui.medium(act, "Maps · Navigation", 14.5f, 0xFFFFFFFF);
        mapTitleTv.setSingleLine(true);
        mapTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        over.addView(mapTitleTv);
        mapSubTv = Ui.body(act, "Tap to open Google Maps", 11f, 0xFFD5DEEA);
        mapSubTv.setSingleLine(true);
        mapSubTv.setEllipsize(TextUtils.TruncateAt.END);
        over.addView(mapSubTv);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.gravity = Gravity.BOTTOM;
        wrap.addView(over, olp);

        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setOnClickListener(v -> openGoogleMaps());
        return wrap;
    }

    private View buildStageMusicCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 20f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        card.setPadding(Ui.u(13f), Ui.u(10f), Ui.u(13f), Ui.u(10f));

        LinearLayout head = Ui.row(act);
        head.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout art = new FrameLayout(act);
        art.setBackground(Ui.round(th.accentAlpha(30), 12f));
        ImageView aIcon = Ui.icon(act, R.drawable.ic_music, th.accentGlow, 18f);
        FrameLayout.LayoutParams ailp = new FrameLayout.LayoutParams(Ui.u(18f), Ui.u(18f));
        ailp.gravity = Gravity.CENTER;
        art.addView(aIcon, ailp);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(Ui.u(34f), Ui.u(34f));
        alp.rightMargin = Ui.u(9f);
        head.addView(art, alp);
        LinearLayout tt = Ui.col(act);
        TextView mt = Ui.medium(act, "Nothing playing", 13.5f, th.text);
        mt.setSingleLine(true);
        tt.addView(mt);
        TextView ms = Ui.body(act, "Tap to open Music", 10.5f, th.textDim);
        ms.setSingleLine(true);
        tt.addView(ms);
        head.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.setClickable(true);
        head.setOnClickListener(v -> launchRailShortcut(true, () -> act.open("visualizer")));
        head.setOnLongClickListener(v -> { showAppPicker(true); return true; });
        card.addView(head);

        View flex = new View(act);
        flex.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        card.addView(flex);

        // Thin progress track (decorative: no track metadata is invented)
        FrameLayout track = new FrameLayout(act);
        track.setBackground(Ui.round(Theme.withAlpha(th.text, 26), 999f));
        View knob = new View(act);
        knob.setBackground(Ui.round(th.accent, 999f));
        track.addView(knob, new FrameLayout.LayoutParams(Ui.u(40f), Ui.u(3f)));
        LinearLayout.LayoutParams trlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(2, Ui.u(3f)));
        trlp.bottomMargin = Ui.u(8f);
        card.addView(track, trlp);

        LinearLayout ctl = Ui.row(act);
        ctl.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        ctl.addView(mediaBtn(R.drawable.ic_prev, false, () -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)));
        ctl.addView(Ui.vSpace(act, 8f));
        LinearLayout playWrap = mediaBtn(R.drawable.ic_play, true, null);
        stagePlayIcon = (ImageView) ((ViewGroup) playWrap).getChildAt(0);
        playWrap.setOnClickListener(v -> {
            stageMusicPlaying = !stageMusicPlaying;
            if (stagePlayIcon != null) stagePlayIcon.setImageResource(stageMusicPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
            sendMediaKey(stageMusicPlaying ? KeyEvent.KEYCODE_MEDIA_PLAY : KeyEvent.KEYCODE_MEDIA_PAUSE);
        });
        ctl.addView(playWrap);
        ctl.addView(Ui.vSpace(act, 8f));
        ctl.addView(mediaBtn(R.drawable.ic_next, false, () -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)));
        ctl.addView(Ui.spacer(act));
        TextView open = Ui.medium(act, "Open player", 10.5f, th.accentGlow);
        open.setPadding(Ui.u(9f), Ui.u(5f), Ui.u(9f), Ui.u(5f));
        open.setBackground(Ui.ripple(Ui.round(th.card2, 999f), th.accentAlpha(60)));
        open.setOnClickListener(v -> launchRailShortcut(true, () -> act.open("visualizer")));
        ctl.addView(open);
        card.addView(ctl);
        return card;
    }

    private LinearLayout mediaBtn(int iconRes, boolean primary, Runnable onClick) {
        LinearLayout b = Ui.row(act);
        b.setGravity(Gravity.CENTER);
        int size = Ui.u(primary ? 34f : 30f);
        b.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        if (primary) {
            b.setBackground(Ui.ripple(Ui.round(th.accent, 999f), 0x55FFFFFF));
            b.addView(Ui.icon(act, iconRes, Ui.contrastText(th.accent), 16f));
        } else {
            b.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f), th.accentAlpha(60)));
            b.addView(Ui.icon(act, iconRes, th.text, 15f));
        }
        b.setClickable(true);
        b.setFocusable(true);
        if (onClick != null) b.setOnClickListener(v -> onClick.run());
        return b;
    }

    private void sendMediaKey(int keyCode) {
        try {
            AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        } catch (Exception ignored) {}
    }

    /** Open Google Maps on its normal screen with no destination, never a pre-set city navigation. */
    private void openGoogleMaps() {
        String err = AutoBridge.openGoogleMaps(act);
        if (err != null) act.toast(err);
    }

    private void openDialer() {
        try {
            Intent i = new Intent(Intent.ACTION_DIAL);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Exception e) {
            act.toast("No dialer app found on this head unit");
        }
    }

    /** Portrait fallback for Showroom Stage: stacked, scrollable version of the same pieces. */
    private View buildStagePortrait() {
        ScrollView scroll = new ScrollView(act);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(0, 0, 0, Ui.u(10f));

        LinearLayout quick = Ui.row(act);
        quick.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        quick.addView(quickAction(R.drawable.ic_location, "Navigation", true, this::openGoogleMaps, null));
        quick.addView(quickAction(R.drawable.ic_music, railMusicLabel(), false,
                () -> launchRailShortcut(true, () -> act.open("visualizer")), () -> showAppPicker(true)));
        quick.addView(quickAction(R.drawable.ic_phone, railPhoneLabel(), false,
                () -> launchRailShortcut(false, this::openDialer), () -> showAppPicker(false)));
        quick.addView(quickAction(R.drawable.ic_settings, "Settings", false, () -> act.open("settings"), null));
        quick.addView(quickAction(R.drawable.ic_mic, "Voice", false, () -> act.open("visualizer"), null));
        col.addView(quick);
        col.addView(space(10f));

        col.addView(buildCarStage(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(232f)));
        col.addView(space(10f));

        TextView wl = Ui.medium(act, "WIDGETS", 10.5f, th.textDim);
        wl.setLetterSpacing(0.14f);
        col.addView(wl);
        col.addView(space(6f));
        tilesContainer = Ui.col(act);
        rebuildTiles();
        col.addView(tilesContainer);
        col.addView(space(10f));

        col.addView(buildStageMapCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(170f)));
        col.addView(space(10f));
        col.addView(buildStageMusicCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(128f)));
        col.addView(space(10f));
        col.addView(buildAaCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(176f)));
        scroll.addView(col);
        return scroll;
    }

    private LinearLayout quickAction(int iconRes, String label, boolean active, Runnable r, Runnable onLongClick) {
        LinearLayout b = Ui.col(act);
        b.setGravity(Gravity.CENTER);
        b.setClickable(true);
        b.setFocusable(true);
        b.setPadding(Ui.u(2f), Ui.u(8f), Ui.u(2f), Ui.u(8f));
        b.setBackground(active ? Ui.roundStroke(th.accentAlpha(30), 14f, th.accentAlpha(120), 1f) : Ui.ripple(Ui.round(th.card2, 14f), th.accentAlpha(50)));
        b.addView(Ui.icon(act, iconRes, active ? th.accent : th.textDim, 19f));
        b.addView(Ui.hSpace(act, 4f));
        TextView t = Ui.medium(act, label, 9f, active ? th.accent : th.textDim);
        t.setSingleLine(true);
        t.setGravity(Gravity.CENTER);
        Ui.fitText(t, 9f, 6.5f, Ui.screenW / 5f - Ui.u(10f));
        b.addView(t);
        b.setOnClickListener(v -> r.run());
        if (onLongClick != null) b.setOnLongClickListener(v -> { onLongClick.run(); return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.u(2f);
        lp.rightMargin = Ui.u(2f);
        b.setLayoutParams(lp);
        return b;
    }

    // ---------------------- Classic layouts ----------------------

    private View buildLandscape() {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.setGravity(Gravity.TOP);

        View carStage = buildCarStage();
        LinearLayout.LayoutParams lpCar = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.46f);
        lpCar.rightMargin = Ui.u(12f);
        row.addView(carStage, lpCar);

        LinearLayout right = Ui.col(act);
        right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.54f));

        LinearLayout tilesWrap = Ui.col(act);
        tilesContainer = tilesWrap;
        tilesWrap.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rebuildTiles();
        right.addView(tilesWrap);
        right.addView(Ui.hSpace(act, 10f));

        LinearLayout bottom = Ui.row(act);
        bottom.setGravity(Gravity.TOP);
        bottom.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(196f)));
        View map = buildMapCard();
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.46f);
        mlp.rightMargin = Ui.u(10f);
        bottom.addView(map, mlp);
        View aa = buildAaCard();
        bottom.addView(aa, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.54f));
        right.addView(bottom);

        row.addView(right);
        return row;
    }

    private View buildUltrawide() {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        row.setGravity(Gravity.TOP);

        View carStage = buildCarStage();
        LinearLayout.LayoutParams lpCar = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.33f);
        lpCar.rightMargin = Ui.u(12f);
        row.addView(carStage, lpCar);

        tilesContainer = Ui.col(act);
        tilesContainer.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.34f));
        rebuildTiles();
        tilesContainer.setPadding(0, 0, Ui.u(9f), 0);
        row.addView(tilesContainer);

        LinearLayout right = Ui.col(act);
        right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.33f));
        View map = buildMapCard();
        right.addView(map, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        right.addView(Ui.hSpace(act, 10f));
        View aa = buildAaCard();
        right.addView(aa, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(186f)));
        row.addView(right);
        return row;
    }

    private View buildPortrait() {
        ScrollView scroll = new ScrollView(act);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(0, 0, 0, Ui.u(10f));

        View carStage = buildCarStage();
        col.addView(carStage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(232f)));
        col.addView(space(10f));

        tilesContainer = Ui.col(act);
        rebuildTiles();
        col.addView(tilesContainer);

        col.addView(space(10f));
        View map = buildMapCard();
        col.addView(map, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(180f)));
        col.addView(space(10f));
        View aa = buildAaCard();
        col.addView(aa, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(176f)));
        scroll.addView(col);
        return scroll;
    }

    // ---------------------- Car stage ----------------------

    private View buildCarStage() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 22f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        card.setClipToOutline(true);
        card.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(12f));

        LinearLayout head = Ui.row(act);
        head.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        TextView live = Ui.medium(act, "● STUDIO GARAGE", 10.5f, th.accentGlow);
        live.setLetterSpacing(0.14f);
        head.addView(live);
        head.addView(Ui.spacer(act));
        Vehicle v = currentVehicle();
        TextView yrs = Ui.medium(act, v.years, 10.5f, th.textDim);
        head.addView(yrs);
        card.addView(head);

        carView = new StudioCarView(act);
        applyCarTo(carView);
        carView.setClickable(true);
        carView.setOnClickListener(v1 -> act.open("garage"));
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        clp.topMargin = Ui.u(2f);
        card.addView(carView, clp);

        LinearLayout info = Ui.row(act);
        info.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout names = Ui.col(act);
        String name = carDisplayName();
        TextView nameTv = Ui.title(act, name, 23f, th.text);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        names.addView(nameTv);
        String subText;
        if (!prefs.customPhotoUri().isEmpty()) {
            subText = prefs.customCarTag() + " · " + prefs.plateText() + " · " + VehicleLibrary.PLATE_PROVINCE[prefs.plateProvince()];
        } else {
            subText = VehicleLibrary.PAINT_NAMES[paintIndex(prefs.paint())] + " · " + VehicleLibrary.RIM_NAMES[prefs.rim()] + " · " + prefs.plateText();
        }
        TextView subTv = Ui.body(act, subText, 12f, th.textDim);
        subTv.setSingleLine(true);
        subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        names.addView(subTv);
        info.addView(names, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout garageBtn = button("Garage", R.drawable.ic_car, false, v1 -> act.open("garage"));
        info.addView(garageBtn);
        card.addView(info);
        return card;
    }

    private static int paintIndex(int color) {
        for (int i = 0; i < VehicleLibrary.PAINTS.length; i++) if (VehicleLibrary.PAINTS[i] == color) return i;
        return 2;
    }

    // ---------------------- Widgets ----------------------

    private String[] visibleWidgets() {
        return WidgetCatalog.visible(prefs.widgetList(), ObdManager.get(act).latest().connected);
    }

    private boolean portraitLike() {
        return "portrait".equals(layoutMode) || "stagePortrait".equals(layoutMode);
    }

    private void rebuildWidgets() {
        if ("stage".equals(layoutMode)) {
            rebuildPills();
        } else if (tilesContainer != null) {
            rebuildTiles();
        }
        updateWidgets();
    }

    private void rebuildTiles() {
        if (tilesContainer == null) return;
        tilesContainer.removeAllViews();
        holders.clear();
        String[] list = visibleWidgets();
        int cols = portraitLike() || "ultrawide".equals(layoutMode) ? 2 : 3;
        boolean fixedRows = portraitLike();
        if (list.length == 0) {
            tilesContainer.addView(buildNoWidgetsCard(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, fixedRows ? Ui.u(96f) : ViewGroup.LayoutParams.MATCH_PARENT));
            return;
        }
        int rows = (list.length + cols - 1) / cols;
        int gap = Ui.u(10f);
        int index = 0;
        for (int r = 0; r < rows; r++) {
            LinearLayout row = Ui.row(act);
            row.setGravity(Gravity.TOP);
            LinearLayout.LayoutParams rlp;
            if (fixedRows) {
                rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(92f));
            } else {
                rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            }
            if (r > 0) rlp.topMargin = gap;
            row.setLayoutParams(rlp);
            for (int c = 0; c < cols; c++) {
                if (index >= list.length) {
                    row.addView(new View(act), new LinearLayout.LayoutParams(0, 1, 1f));
                    continue;
                }
                LinearLayout tile = buildTile(list[index]);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                if (c < cols - 1) tlp.rightMargin = gap;
                row.addView(tile, tlp);
                index++;
            }
            tilesContainer.addView(row);
        }
    }

    private View buildNoWidgetsCard() {
        boolean obdConnected = ObdManager.get(act).latest().connected;
        boolean hasObdPicked = false;
        for (String id : prefs.widgetList()) if (WidgetCatalog.isObdDependent(id)) hasObdPicked = true;
        LinearLayout box = Ui.col(act);
        box.setGravity(Gravity.CENTER);
        box.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 17f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        box.setPadding(Ui.u(16f), Ui.u(12f), Ui.u(16f), Ui.u(12f));
        TextView t = Ui.medium(act, "No widgets shown", 14f, th.text);
        t.setGravity(Gravity.CENTER);
        box.addView(t);
        box.addView(Ui.hSpace(act, 4f));
        String msg;
        if (!obdConnected && hasObdPicked && prefs.widgetList().length > 0) {
            msg = "Engine widgets stay hidden until an OBD-II adapter is connected. Add weather, trip or date in Settings → Home screen & widgets.";
        } else {
            msg = "Pick up to 5 widgets in Settings → Home screen & widgets, or long-press a widget to change it.";
        }
        TextView s = Ui.body(act, msg, 11.5f, th.textDim);
        s.setGravity(Gravity.CENTER);
        box.addView(s);
        box.setClickable(true);
        box.setOnClickListener(v -> act.open("settings"));
        return box;
    }

    private LinearLayout buildTile(String id) {
        TileHolder h = new TileHolder();
        h.id = id;
        h.pill = false;
        LinearLayout tile = Ui.col(act);
        tile.setPadding(Ui.u(11f), Ui.u(9f), Ui.u(11f), Ui.u(9f));
        tile.setClickable(true);
        tile.setFocusable(true);

        LinearLayout top = Ui.row(act);
        top.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        h.icon = Ui.icon(act, tileIcon(id), th.accent, 16f);
        top.addView(h.icon);
        top.addView(Ui.vSpace(act, 6f));
        h.title = Ui.medium(act, WidgetCatalog.title(id), 10.5f, th.textDim);
        h.title.setLetterSpacing(0.10f);
        h.title.setSingleLine(true);
        top.addView(h.title);
        top.addView(Ui.spacer(act));
        h.side = Ui.medium(act, "", 10.5f, th.accentGlow);
        h.side.setSingleLine(true);
        h.side.setGravity(Gravity.END);
        h.side.setVisibility(View.GONE);
        top.addView(h.side);
        tile.addView(top);

        View flex = new View(act);
        flex.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        tile.addView(flex);

        h.value = Ui.title(act, "—", Ui.portrait ? 24f : 27f, th.text);
        h.value.setSingleLine(true);
        h.value.setIncludeFontPadding(false);
        tile.addView(h.value);

        h.sub = Ui.body(act, "", 11f, th.textDim);
        h.sub.setSingleLine(true);
        h.sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tile.addView(h.sub);

        // Glass effect: transparent card over dark gradient background
        tile.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 17f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        bindWidgetActions(tile, id);
        h.card = tile;
        holders.add(h);
        return tile;
    }

    private void bindWidgetActions(View v, final String id) {
        v.setOnClickListener(view -> openWidgetTarget(id));
        v.setOnLongClickListener(view -> {
            if ("trip".equals(id)) {
                resetVisibleTrip();
                return true;
            }
            showWidgetMenu(id);
            return true;
        });
    }

    private void rebuildPills() {
        if (pillContainer == null) return;
        pillContainer.removeAllViews();
        pillHolders.clear();
        String[] list = visibleWidgets();
        if (list.length == 0) {
            TextView empty = Ui.body(act, "No widgets shown · pick up to 5 in Settings → Home screen & widgets", 12f, th.textDim);
            empty.setGravity(Gravity.CENTER);
            empty.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 16f, Theme.withAlpha(0xFFFFFF, 46), 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            empty.setLayoutParams(lp);
            empty.setClickable(true);
            empty.setOnClickListener(v -> act.open("settings"));
            pillContainer.addView(empty, lp);
            return;
        }
        int gap = Ui.u(9f);
        for (int i = 0; i < list.length; i++) {
            String id = list[i];
            TileHolder h = new TileHolder();
            h.id = id;
            h.pill = true;
            LinearLayout pill = Ui.row(act);
            pill.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 16f, Theme.withAlpha(0xFFFFFF, 46), 1f));
            pill.setPadding(Ui.u(10f), Ui.u(6f), Ui.u(8f), Ui.u(6f));
            pill.setClickable(true);
            pill.setFocusable(true);
            h.icon = Ui.icon(act, tileIcon(id), th.accent, 15f);
            pill.addView(h.icon);
            pill.addView(Ui.vSpace(act, 7f));
            LinearLayout col = Ui.col(act);
            col.setGravity(Gravity.CENTER_VERTICAL);
            h.value = Ui.title(act, "—", 18f, th.text);
            h.value.setSingleLine(true);
            h.value.setIncludeFontPadding(false);
            col.addView(h.value);
            h.title = Ui.medium(act, WidgetCatalog.stageTitle(id), 8.5f, th.textDim);
            h.title.setLetterSpacing(0.10f);
            h.title.setSingleLine(true);
            col.addView(h.title);
            pill.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            h.side = Ui.medium(act, "", 9.5f, th.accentGlow);
            h.side.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            h.side.setSingleLine(false);
            h.side.setMaxLines(2);
            h.side.setPadding(Ui.u(4f), 0, 0, 0);
            h.side.setVisibility(View.GONE);
            pill.addView(h.side);
            bindWidgetActions(pill, id);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i < list.length - 1) lp.rightMargin = gap;
            pill.setLayoutParams(lp);
            pillContainer.addView(pill);
            pillHolders.add(h);
        }
    }

    private void openWidgetTarget(String id) {
        if ("weather".equals(id)) refreshWeather(true);
        else if ("date".equals(id)) showClock();
        else if ("speed".equals(id)) act.open("sport");
        else if ("trip".equals(id)) {
            prefs.toggleTripVisible();
            updateWidgets();
            act.toast(TripMath.tripLabel(prefs.tripVisible()) + " selected");
        } else act.open("diag");
    }

    private void resetVisibleTrip() {
        int trip = prefs.tripVisible();
        GeoTracker.get(act).resetTrip(trip);
        updateWidgets();
        act.toast(TripMath.tripLabel(trip) + " reset");
    }

    private void showClock() {
        act.showClock();
    }

    private void showWidgetMenu(final String currentId) {
        final String[] ids = WidgetCatalog.IDS;
        String currentName = WidgetCatalog.pickerName(currentId);
        String[] labels = new String[ids.length + 1];
        int checked = 0;
        for (int i = 0; i < ids.length; i++) {
            boolean sel = ids[i].equals(currentId);
            String tag = WidgetCatalog.isObdDependent(ids[i]) ? "  ·  OBD" : "";
            labels[i] = WidgetCatalog.pickerName(ids[i]) + tag + (sel ? "  ✓" : "");
            if (sel) checked = i;
        }
        labels[ids.length] = "Remove “" + currentName + "” from home";
        new AlertDialog.Builder(act)
                .setTitle("Widget · " + currentName)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (which < ids.length) prefs.replaceWidget(currentId, ids[which]);
                    else prefs.removeWidget(currentId);
                    rebuildWidgets();
                })
                .setNegativeButton("Keep", null)
                .show();
    }

    private static int tileIcon(String id) {
        switch (id) {
            case "rpm": return R.drawable.ic_rpm;
            case "coolant": return R.drawable.ic_coolant;
            case "battery": return R.drawable.ic_battery;
            case "fuel": return R.drawable.ic_fuel;
            case "speed": return R.drawable.ic_speed;
            case "weather": return R.drawable.ic_weather_sun;
            case "trip": return R.drawable.ic_trip;
            case "date": return R.drawable.ic_calendar;
            case "gps": return R.drawable.ic_location;
            default: return R.drawable.ic_car;
        }
    }

    private WVal computeWidget(String id) {
        WVal w = new WVal();
        w.color = th.text;
        w.iconColor = th.accent;
        ObdManager obd = ObdManager.get(act);
        ObdData d = obd.latest();
        boolean obdOn = d.connected;
        GeoTracker geo = GeoTracker.get(act);
        long now = System.currentTimeMillis();
        switch (id) {
            case "rpm":
                if (d.rpm != null) { w.value = String.valueOf(Math.round(d.rpm)); w.sub = "Engine speed"; }
                else { w.value = "—"; w.sub = obdOn ? "Not reported by ECU" : "Connect OBD adapter"; }
                break;
            case "coolant":
                if (d.coolant != null) {
                    w.value = Math.round(d.coolant) + "°C";
                    w.sub = d.coolant >= 112 ? "OVERHEAT — stop safely" : d.coolant >= 103 ? "Running hot" : "Coolant temp";
                    if (d.coolant >= 112) { w.color = th.danger; w.iconColor = th.danger; }
                    else if (d.coolant >= 103) { w.color = th.warn; w.iconColor = th.warn; }
                } else { w.value = "—"; w.sub = obdOn ? "Not reported by ECU" : "Connect OBD adapter"; }
                break;
            case "battery":
                if (d.voltage != null) {
                    w.value = String.format(Locale.US, "%.1fV", d.voltage);
                    if (d.voltage < 11.8f) { w.sub = "LOW — check charging"; w.color = th.danger; w.iconColor = th.danger; }
                    else if (d.voltage < 12.3f) { w.sub = "Low battery"; w.color = th.warn; w.iconColor = th.warn; }
                    else if (d.voltage > 15.2f) { w.sub = "HIGH — check regulator"; w.color = th.danger; w.iconColor = th.danger; }
                    else w.sub = "Battery / charging";
                } else { w.value = "—"; w.sub = obdOn ? "Not reported by ECU" : "Connect OBD adapter"; }
                break;
            case "fuel":
                if (d.fuel != null) {
                    w.value = Math.round(d.fuel) + "%";
                    w.sub = d.fuel <= 15 ? "Low fuel" : "Fuel level";
                    if (d.fuel <= 15) { w.color = th.warn; w.iconColor = th.warn; }
                } else { w.value = "—"; w.sub = obdOn ? "Not reported by ECU" : "Connect OBD adapter"; }
                break;
            case "speed": {
                Float sp = d.speed;
                if (sp != null) { w.value = String.valueOf(Math.round(sp)); w.sub = "km/h · OBD"; }
                else if (geo.hasSpeed()) { w.value = String.valueOf(Math.round(geo.speedKmh())); w.sub = "km/h · GPS"; }
                else { w.value = "—"; w.sub = "No speed source"; }
                break;
            }
            case "gps":
                if (geo.hasSpeed()) { w.value = String.valueOf(Math.round(geo.speedKmh())); w.sub = "km/h · GPS"; }
                else { w.value = "—"; w.sub = GeoTracker.hasPermission(act) ? "Waiting for GPS fix" : "Location permission needed"; }
                break;
            case "weather":
                if (weather != null && now - weather.fetchedAt < 6L * 3600 * 1000) {
                    w.value = Math.round(weather.tempC) + "°";
                    w.sub = weather.description + " · " + Math.round(weather.highC) + "°/" + Math.round(weather.lowC) + "°";
                } else { w.value = "—"; w.sub = fetchingWeather ? "Updating…" : "Tap to update"; }
                break;
            case "trip": {
                int trip = prefs.tripVisible();
                w.value = TripMath.durationText(geo.tripDurationMs(trip));
                double km = geo.distanceKm(trip);
                // Right-side readout: km and estimated fuel cost (price/litre and car average come from Settings → Fuel & trip cost).
                w.side = TripMath.kmText(km) + " · " + TripMath.costText(km, prefs.fuelAverageKmL(), prefs.fuelPricePerL());
                w.sub = "Tap: switch trip · hold: reset";
                break;
            }
            case "date": {
                Date dt = new Date();
                w.value = new SimpleDateFormat("d MMM", Locale.US).format(dt);
                w.sub = new SimpleDateFormat("EEEE", Locale.US).format(dt);
                break;
            }
            default:
                w.value = "—"; w.sub = "";
        }
        return w;
    }

    private void updateWidgets() {
        if (holders.isEmpty() && pillHolders.isEmpty()) return;
        for (TileHolder h : holders) applyWidget(h, computeWidget(h.id));
        for (TileHolder h : pillHolders) applyWidget(h, computeWidget(h.id));
    }

    private void applyWidget(TileHolder h, WVal w) {
        boolean trip = "trip".equals(h.id);
        if (h.value != null) {
            h.value.setText(w.value);
            h.value.setTextColor(w.color);
        }
        if (h.icon != null) h.icon.setColorFilter(w.iconColor);
        if (h.title != null) {
            if (trip) h.title.setText(TripMath.tripLabel(prefs.tripVisible()).toUpperCase(Locale.US));
            else h.title.setText(h.pill ? WidgetCatalog.stageTitle(h.id) : WidgetCatalog.title(h.id));
        }
        if (h.side != null) {
            if (w.side != null && !w.side.isEmpty()) {
                h.side.setVisibility(View.VISIBLE);
                h.side.setText(h.pill ? w.side.replace(" · ", "\n") : w.side);
            } else {
                h.side.setVisibility(View.GONE);
                h.side.setText("");
            }
        }
        if (h.pill) {
            // Pills keep a clean label; surface the sub-line only when it is a warning state.
            if (h.title != null) {
                String base = trip ? TripMath.tripLabel(prefs.tripVisible()).toUpperCase(Locale.US) : WidgetCatalog.stageTitle(h.id);
                String extra = "";
                if (!trip && w.color != th.text && w.sub != null && !w.sub.isEmpty() && !w.sub.startsWith("Not reported") && !w.sub.startsWith("Connect")) {
                    extra = " · " + w.sub;
                }
                h.title.setText(base + extra);
                h.title.setTextColor(w.color != th.text ? w.color : th.textDim);
            }
        } else if (h.sub != null) {
            h.sub.setText(w.sub);
        }
    }

    // ---------------------- Weather ----------------------

    private void refreshWeather(boolean force) {
        if (fetchingWeather) return;
        if (!force && weather != null && System.currentTimeMillis() - weather.fetchedAt < WEATHER_TTL) {
            applyWeather();
            return;
        }
        fetchingWeather = true;
        final int city = prefs.cityIndex();
        WeatherService.fetch(act, city, (w, error) -> {
            fetchingWeather = false;
            if (destroyed) return;
            if (w != null) { weather = w; applyWeather(); updateWidgets(); }
            else if (weather == null) {
                if (weatherTopTv != null) weatherTopTv.setText("—  " + Cities.name(prefs.cityIndex()));
            }
        });
    }

    private void applyWeather() {
        if (weather == null) return;
        String city = Cities.name(weather.cityIndex);
        if (weatherTopTv != null) weatherTopTv.setText(Math.round(weather.tempC) + "°  " + city);
        if (holdWeatherIcon != null) {
            int res = weather.kind == 2 ? R.drawable.ic_weather_rain : weather.kind == 1 ? R.drawable.ic_weather_cloud : R.drawable.ic_weather_sun;
            holdWeatherIcon.setImageResource(res);
        }
    }

    // ---------------------- Map & AA cards ----------------------

    private View buildMapCard() {
        FrameLayout wrap = new FrameLayout(act);
        wrap.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 20f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        wrap.setClipToOutline(true);
        mapView = new MapPreviewView(act);
        mapView.setTheme(th);
        mapView.setCity(prefs.cityIndex());
        mapView.setClickable(false);
        wrap.addView(mapView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout over = Ui.col(act);
        over.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0x88000000, 0xCC000000}));
        over.setPadding(Ui.u(13f), Ui.u(20f), Ui.u(13f), Ui.u(9f));
        mapTitleTv = Ui.medium(act, "Maps · Navigation", 14f, 0xFFFFFFFF);
        mapTitleTv.setSingleLine(true);
        mapTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        over.addView(mapTitleTv);
        mapSubTv = Ui.body(act, "Tap to open Google Maps", 11f, 0xFFD5DEEA);
        mapSubTv.setSingleLine(true);
        mapSubTv.setEllipsize(TextUtils.TruncateAt.END);
        over.addView(mapSubTv);
        FrameLayout.LayoutParams olp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        olp.gravity = Gravity.BOTTOM;
        wrap.addView(over, olp);

        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setOnClickListener(v -> openGoogleMaps());
        return wrap;
    }

    private View buildAaCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.glassStroke(Theme.withAlpha(th.card, 72), 20f, Theme.withAlpha(0xFFFFFF, 46), 1f));
        card.setPadding(Ui.u(14f), Ui.u(11f), Ui.u(14f), Ui.u(11f));

        LinearLayout head = Ui.row(act);
        head.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(Ui.icon(act, R.drawable.ic_android_auto, th.accent, 20f));
        head.addView(Ui.vSpace(act, 8f));
        LinearLayout tt = Ui.col(act);
        TextView title = Ui.medium(act, "Android Auto", 15f, th.text);
        tt.addView(title);
        aaBridgeTv = Ui.body(act, "", 10.5f, th.textDim);
        aaBridgeTv.setSingleLine(true);
        aaBridgeTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(aaBridgeTv);
        head.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(head);

        card.addView(new View(act), new LinearLayout.LayoutParams(1, 0, 1f));

        aaStatusTv = Ui.body(act, "", 11.5f, th.textDim);
        aaStatusTv.setMaxLines(3);
        aaStatusTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        card.addView(aaStatusTv);
        card.addView(Ui.hSpace(act, 7f));

        LinearLayout btns = Ui.row(act);
        btns.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout connect = button("Connect", R.drawable.ic_android_auto, true, v -> {
            String msg = AutoBridge.connect(act, prefs);
            act.toast(msg);
            updateAaCard();
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.rightMargin = Ui.u(8f);
        btns.addView(connect, clp);
        LinearLayout more = button("Bridge", R.drawable.ic_settings, false, v -> showBridgeMenu());
        btns.addView(more);
        card.addView(btns);
        updateAaCard();
        return card;
    }

    private void showBridgeMenu() {
        String[] items = {"Open " + AutoBridge.bridgeLabel(prefs) + " app", "Bridge app settings", "Query Open Headunit state", "Disconnect Open Headunit", "Android Auto bridge settings…"};
        new AlertDialog.Builder(act)
                .setTitle("Android Auto · " + AutoBridge.bridgeLabel(prefs) + " · " + AutoBridge.modeLabel(prefs))
                .setItems(items, (d, which) -> {
                    String msg = null;
                    if (which == 0) msg = AutoBridge.launchBridgeApp(act, prefs);
                    else if (which == 1) msg = AutoBridge.openBridgeSettings(act, prefs);
                    else if (which == 2) msg = AutoBridge.queryState(act, prefs);
                    else if (which == 3) msg = AutoBridge.disconnect(act, prefs);
                    else { act.open("settings"); return; }
                    if (msg != null) act.toast(msg);
                    updateAaCard();
                })
                .show();
    }

    private void updateAaCard() {
        if (aaStatusTv == null || aaBridgeTv == null) return;
        String label = AutoBridge.bridgeLabel(prefs);
        boolean installed = AutoBridge.isBridgeInstalled(act, prefs);
        int bridge = prefs.aaBridge();
        if (bridge == 0) {
            aaBridgeTv.setText("Open Headunit · " + AutoBridge.modeLabel(prefs) + (installed ? " · installed" : " · not installed"));
        } else {
            aaBridgeTv.setText(label + (installed ? " · installed" : " · not installed") + " · 3rd-party bridge");
        }
        if (installed) {
            String msg;
            if (bridge == 0) {
                int mode = prefs.aaMode();
                if (mode == AutoBridge.AA_MODE_USB) {
                    msg = "USB mode: plug your phone into this head unit's USB port, then tap Connect. Meeru asks Open Headunit to check USB and open Android Auto (no Bluetooth pairing needed). Third-party bridge — outside Meeru support.";
                } else if (mode == AutoBridge.AA_MODE_AUTO) {
                    msg = "USB + wireless: plugs in over USB first; if no cable is detected, Meeru wakes \"" + prefs.openhuDeviceName() + "\" for wireless Android Auto. Third-party bridge — outside Meeru support.";
                } else {
                    msg = "Wireless mode: tap Connect to wake \"" + prefs.openhuDeviceName() + "\" over Bluetooth and hand the screen to Android Auto. Third-party bridge — outside Meeru support.";
                }
            } else {
                msg = "Tap Connect to launch Android Auto through " + label + ". Third-party uncertified bridge — outside Meeru warranty/support.";
            }
            aaStatusTv.setText(msg);
            aaStatusTv.setTextColor(th.textDim);
        } else {
            aaStatusTv.setText("Install " + label + " (open-source / third-party, uncertified) or pick another bridge in Settings → Android Auto.");
            aaStatusTv.setTextColor(th.warn);
        }
    }

    private static LinearLayout.LayoutParams wrapCenter() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.gravity = Gravity.CENTER_HORIZONTAL;
        return p;
    }
}
