package com.carlauncher.home.screens;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.BrandLogos;
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.TripMath;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.VisualizerMath;
import com.carlauncher.home.core.WidgetCatalog;
import com.carlauncher.home.services.AudioRitual;
import com.carlauncher.home.services.AutoBridge;
import com.carlauncher.home.services.GeoTracker;
import com.carlauncher.home.services.MapsNavService;
import com.carlauncher.home.services.Updater;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Settings with a categorised main list and sub-screens (Appearance, Home screen & widgets,
 * Greeting & Goodbye, Android Auto, Diagnostics / OBD-II, Location & region, Visualizer, About).
 * Back from a sub-screen returns to the main list. Meeru is free — there is no trial UI.
 */
public class SettingsScreen extends Screen {
    private static final String[] DAY_LABELS = {"Auto sunset", "Always dark", "Always light", "Headlight sync"};
    private static final String[] GREETING_LABELS = {"Chime", "Spoken", "Custom", "Silent"};
    private static final String[] OBD_LABELS = {"Off", "Bluetooth ELM327", "Wi-Fi ELM327"};
    private static final String[] WIDGET_DESC = {
            "Live engine RPM · needs an OBD-II adapter",
            "Coolant temperature · needs an OBD-II adapter",
            "Battery / charging voltage · needs an OBD-II adapter",
            "Fuel level · needs an OBD-II adapter",
            "Speed from OBD-II, else GPS",
            "Selected city temperature & condition",
            "Trip A / Trip B time, km and fuel cost · tap to switch, hold to reset",
            "Today's date",
            "GPS speed · needs location permission"
    };

    private static final String PERM_BT_CONNECT = "android.permission.BLUETOOTH_CONNECT";
    private static final String PERM_POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS";

    private LinearLayout root;
    private String sub = null;
    private boolean built = false;
    private TextView updateStatusTv;
    private LinearLayout updateBtn;
    private TextView updateBtnLabel;
    private File pendingUpdateApk;
    private boolean enablingAll = false;
    private String awaitingSpecial = null;
    private boolean updateChecking = false;

    public SettingsScreen(MainActivity a) { super(a); }

    /** Open Settings directly on a sub-page (e.g. "appearance" from the Look rail button). */
    public void setInitialSub(String key) {
        if (key == null || key.isEmpty()) return;
        sub = key;
    }

    @Override
    public View build() {
        root = baseRoot();
        root.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        rootView = root;
        render();
        built = true;
        return root;
    }

    @Override public void onResume() {
        if (!built || destroyed) return;
        if ("permissions".equals(sub)) {
            if (enablingAll && awaitingSpecial != null) {
                String which = awaitingSpecial;
                awaitingSpecial = null;
                if ("notification".equals(which) && notificationAccessEnabled()
                        && Updater.needsInstallPermission(act)) {
                    launchInstallPermission();
                    awaitingSpecial = "install";
                    return;
                }
                enablingAll = false;
                render();
                if (allPermissionsEnabled()) act.toast("All permissions enabled");
                else act.toast("Some permissions are still off — enable them here or in system settings");
                return;
            }
            render();
        } else if ("about".equals(sub)) {
            if (pendingUpdateApk != null && pendingUpdateApk.exists() && !Updater.needsInstallPermission(act)) {
                installPendingUpdate();
            }
        }
    }

    @Override public void onDestroy() {
        super.onDestroy();
        enablingAll = false;
        awaitingSpecial = null;
    }

    @Override public void onPermissionsResult() {
        if (destroyed || !"permissions".equals(sub)) return;
        render();
    }

    @Override public boolean onBack() {
        if (sub != null) {
            sub = null;
            render();
            return true;
        }
        act.goHome();
        return true;
    }

    private void render() {
        if (root == null) return;
        root.removeAllViews();
        if (sub == null) {
            root.addView(header("Settings", null));
            buildMainList();
        } else {
            final String cur = sub;
            root.addView(header(titleFor(cur), null, () -> {
                sub = null;
                render();
            }));
            ScrollView scroll = new ScrollView(act);
            scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout col = Ui.col(act);
            col.setPadding(Ui.u(18f), Ui.u(4f), Ui.u(18f), Ui.u(22f));
            buildSub(cur, col);
            scroll.addView(col);
            root.addView(scroll);
        }
    }

    private static String titleFor(String key) {
        switch (key) {
            case "appearance": return "Appearance";
            case "home": return "Home screen & widgets";
            case "rituals": return "Greeting & Goodbye";
            case "aa": return "Android Auto";
            case "obd": return "Diagnostics & OBD-II";
            case "region": return "Location & region";
            case "fuel": return "Fuel & trip cost";
            case "permissions": return "Manage app permissions";
            case "visualizer": return "Visualizer";
            case "about": return "About Meeru";
            default: return "Settings";
        }
    }

    // ---------------------- Main list ----------------------

    private void buildMainList() {
        ScrollView scroll = new ScrollView(act);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.u(18f), Ui.u(4f), Ui.u(18f), Ui.u(22f));

        if (Ui.portrait) {
            addAllRows(col);
        } else {
            LinearLayout two = Ui.row(act);
            two.setGravity(Gravity.TOP);
            two.setLayoutParams(matchWrap());
            LinearLayout l = Ui.col(act);
            LinearLayout r = Ui.col(act);
            addSection(l, "PERSONALISE");
            addRow(l, "appearance", R.drawable.ic_settings, "Appearance",
                    Theme.NAMES[prefs.theme()] + " · " + DAY_LABELS[prefs.dayMode()]);
            addRow(l, "home", R.drawable.ic_home, "Home screen & widgets",
                    homeSummary());
            addRow(l, "rituals", R.drawable.ic_play, "Greeting & Goodbye",
                    prefs.ownerName() + " · " + prefs.airlineName() + " · " + GREETING_LABELS[prefs.greetingMode()]);
            addRow(l, "garage", R.drawable.ic_car, "Car library",
                    carDisplayName() + " · paint, rims, plate & custom photo");
            addRow(l, "fuel", R.drawable.ic_fuel, "Fuel & trip cost",
                    fuelSummary());
            l.addView(space(8f));
            addSection(r, "CONNECTIONS");
            addRow(r, "aa", R.drawable.ic_android_auto, "Android Auto",
                    AutoBridge.bridgeLabel(prefs) + " · " + AutoBridge.modeLabel(prefs));
            addRow(r, "obd", R.drawable.ic_diag, "Diagnostics & OBD-II",
                    "Adapter: " + OBD_LABELS[prefs.obdType()]);
            addRow(r, "region", R.drawable.ic_location, "Location & region",
                    Cities.name(prefs.cityIndex()) + " · weather, map & sunset");
            addRow(r, "visualizer", R.drawable.ic_music, "Visualizer",
                    "Source: " + (prefs.visualizerMic() ? "Microphone" : "System audio")
                            + " · " + VisualizerMath.label(prefs.visualizerSensitivity()));
            addRow(r, "permissions", R.drawable.ic_check, "Manage app permissions",
                    permissionsSummary());
            r.addView(space(8f));
            addSection(r, "ABOUT");
            addRow(r, "about", R.drawable.ic_wrench, "About Meeru",
                    "Version " + Updater.currentVersionName(act) + " · free · offline-first · updates");

            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp1.rightMargin = Ui.u(12f);
            two.addView(l, lp1);
            two.addView(r, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            col.addView(two);
        }
        scroll.addView(col);
        root.addView(scroll);
    }

    private void addAllRows(LinearLayout col) {
        addSection(col, "PERSONALISE");
        addRow(col, "appearance", R.drawable.ic_settings, "Appearance",
                Theme.NAMES[prefs.theme()] + " · " + DAY_LABELS[prefs.dayMode()]);
        addRow(col, "home", R.drawable.ic_home, "Home screen & widgets", homeSummary());
        addRow(col, "rituals", R.drawable.ic_play, "Greeting & Goodbye",
                prefs.ownerName() + " · " + prefs.airlineName() + " · " + GREETING_LABELS[prefs.greetingMode()]);
        addRow(col, "garage", R.drawable.ic_car, "Car library",
                carDisplayName() + " · paint, rims, plate & custom photo");
        addRow(col, "fuel", R.drawable.ic_fuel, "Fuel & trip cost", fuelSummary());
        col.addView(space(8f));
        addSection(col, "CONNECTIONS");
        addRow(col, "aa", R.drawable.ic_android_auto, "Android Auto",
                AutoBridge.bridgeLabel(prefs) + " · " + AutoBridge.modeLabel(prefs));
        addRow(col, "obd", R.drawable.ic_diag, "Diagnostics & OBD-II", "Adapter: " + OBD_LABELS[prefs.obdType()]);
        addRow(col, "region", R.drawable.ic_location, "Location & region",
                Cities.name(prefs.cityIndex()) + " · weather, map & sunset");
        addRow(col, "visualizer", R.drawable.ic_music, "Visualizer",
                "Source: " + (prefs.visualizerMic() ? "Microphone" : "System audio")
                        + " · " + VisualizerMath.label(prefs.visualizerSensitivity()));
        addRow(col, "permissions", R.drawable.ic_check, "Manage app permissions", permissionsSummary());
        col.addView(space(8f));
        addSection(col, "ABOUT");
        addRow(col, "about", R.drawable.ic_wrench, "About Meeru",
                "Version " + Updater.currentVersionName(act) + " · free · offline-first · updates");
    }

    private String fuelSummary() {
        return String.format(Locale.US, "$%.2f/L · %.1f km/L", prefs.fuelPricePerL(), prefs.fuelAverageKmL());
    }

    private String homeSummary() {
        String style = prefs.homeStyle() == 1 ? "Showroom Stage" : "Classic";
        int n = prefs.widgetList().length;
        return style + " · " + n + "/" + WidgetCatalog.MAX_WIDGETS + " widgets";
    }

    private void addSection(LinearLayout col, String text) {
        TextView l = Ui.medium(act, text, 10.5f, th.accentGlow);
        l.setLetterSpacing(0.18f);
        l.setPadding(Ui.u(4f), Ui.u(6f), 0, Ui.u(5f));
        col.addView(l);
    }

    private void addRow(LinearLayout col, final String key, int iconRes, String titleText, String subtitle) {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        row.setBackground(Ui.ripple(Ui.roundStroke(th.card, 16f, th.cardStroke, 1f), th.accentAlpha(50)));
        row.setPadding(Ui.u(13f), Ui.u(11f), Ui.u(11f), Ui.u(11f));
        row.setClickable(true);
        row.setFocusable(true);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = Ui.u(7f);
        row.setLayoutParams(rlp);

        View iconWrap = Ui.icon(act, iconRes, th.accent, 19f);
        row.addView(iconWrap);
        row.addView(Ui.vSpace(act, 11f));

        LinearLayout tt = Ui.col(act);
        TextView t = Ui.medium(act, titleText, 14.5f, th.text);
        t.setSingleLine(true);
        tt.addView(t);
        TextView s = Ui.body(act, subtitle, 11.5f, th.textDim);
        s.setSingleLine(true);
        s.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(s);
        row.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.vSpace(act, 6f));
        row.addView(Ui.icon(act, R.drawable.ic_chevron_right, th.textFaint, 17f));

        row.setOnClickListener(v -> {
            if ("garage".equals(key)) {
                act.open("garage");
            } else {
                sub = key;
                render();
            }
        });
        col.addView(row);
    }

    // ---------------------- Sub-screen dispatch ----------------------

    private void buildSub(String key, LinearLayout col) {
        switch (key) {
            case "appearance": buildAppearance(col); break;
            case "home": buildHome(col); break;
            case "rituals": buildRituals(col); break;
            case "aa": buildAndroidAuto(col); break;
            case "obd": buildObd(col); break;
            case "region": buildRegion(col); break;
            case "fuel": buildFuel(col); break;
            case "permissions": buildPermissions(col); break;
            case "visualizer": buildVisualizer(col); break;
            case "about": buildAbout(col); break;
            default: break;
        }
    }

    // ---------------------- Appearance ----------------------

    private void buildAppearance(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Appearance"));
        card.addView(space(10f));
        card.addView(Ui.medium(act, "Theme", 12.5f, th.textDim));
        card.addView(space(6f));

        GridLayout themeGrid = new GridLayout(act);
        themeGrid.setColumnCount(Ui.portrait ? 2 : (Ui.ultrawide ? 2 : 4));
        for (int i = 0; i < Theme.NAMES.length; i++) {
            final int idx = i;
            Theme sample = Theme.of(i, th.night);
            boolean sel = prefs.theme() == i;
            LinearLayout cell = Ui.col(act);
            cell.setPadding(Ui.u(10f), Ui.u(8f), Ui.u(10f), Ui.u(8f));
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setBackground(sel ? Ui.roundStroke(th.accentAlpha(36), 13f, th.accent, 1.6f) : Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f));
            LinearLayout top = Ui.row(act);
            View dot = new View(act);
            dot.setBackground(Ui.round(sample.accent, 999f));
            top.addView(dot, new LinearLayout.LayoutParams(Ui.u(12f), Ui.u(12f)));
            top.addView(Ui.vSpace(act, 7f));
            TextView n = Ui.medium(act, Theme.NAMES[i], 13f, th.text);
            n.setSingleLine(true);
            top.addView(n);
            cell.addView(top);
            TextView tag = Ui.body(act, Theme.TAGLINES[i], 10f, th.textDim);
            tag.setSingleLine(true);
            tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(tag);
            cell.setOnClickListener(v -> {
                prefs.setTheme(idx);
                act.forceRebuild();
            });
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            int m = Ui.u(4f);
            glp.setMargins(m, m, m, m);
            themeGrid.addView(cell, glp);
        }
        card.addView(themeGrid, matchWrap());
        card.addView(space(10f));

        card.addView(Ui.medium(act, "Day / night behaviour", 12.5f, th.textDim));
        card.addView(space(6f));
        LinearLayout dayRow = Ui.row(act);
        for (int i = 0; i < DAY_LABELS.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, DAY_LABELS[i], prefs.dayMode() == i, th, 11.5f);
            chip.setOnClickListener(v -> {
                prefs.setDayMode(idx);
                act.forceRebuild();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < DAY_LABELS.length - 1 ? Ui.u(6f) : 0;
            dayRow.addView(chip, lp);
        }
        card.addView(dayRow, matchWrap());
        card.addView(space(8f));

        LinearLayout headlightRow = Ui.row(act);
        String state = act.headlightState[0] < 0 ? "No signal (sunset fallback)" : (act.headlightState[0] == 1 ? "Headlights ON signal" : "Headlights OFF signal");
        TextView st = Ui.medium(act, state, 11.5f, th.textDim);
        headlightRow.addView(st, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView on = Ui.chip(act, "Simulate ON", act.headlightState[0] == 1, th, 11f);
        on.setOnClickListener(v -> {
            act.headlightState[0] = 1;
            if (prefs.dayMode() == 3) act.forceRebuild(); else render();
        });
        TextView off = Ui.chip(act, "Simulate OFF", act.headlightState[0] == 0, th, 11f);
        off.setOnClickListener(v -> {
            act.headlightState[0] = 0;
            if (prefs.dayMode() == 3) act.forceRebuild(); else render();
        });
        headlightRow.addView(on);
        headlightRow.addView(hSpace(6f));
        headlightRow.addView(off);
        card.addView(headlightRow, matchWrap());

        TextView tip = Ui.body(act, "Sunset/sunrise is calculated offline for your selected city. Headlight sync listens for head-unit light broadcasts and falls back to sunset when no signal arrives.", 11f, th.textDim);
        tip.setLayoutParams(matchWrap());
        tip.setPadding(0, Ui.u(8f), 0, 0);
        card.addView(tip);
        col.addView(card, matchWrap());
        col.addView(space(12f));

        // ---- Startup emblem / brand logo ----
        LinearLayout brandCard = Ui.cardBox(act, th, 20f, 16f);
        brandCard.addView(sectionHeader("Startup brand logo"));
        brandCard.addView(space(6f));
        TextView bdesc = Ui.body(act, "Choose the emblem shown in the startup welcome animation, before the car appears. Pick your own car's manufacturer mark, or let Meeru match the selected car.", 11.5f, th.textDim);
        bdesc.setLayoutParams(matchWrap());
        brandCard.addView(bdesc);
        brandCard.addView(space(9f));

        List<String> prefIds = new ArrayList<>();
        List<String> prefLabels = new ArrayList<>();
        List<String> prefIcons = new ArrayList<>();
        prefIds.add(BrandLogos.AUTO);
        prefLabels.add(BrandLogos.prefLabel(BrandLogos.AUTO, prefs.vehicleId()));
        prefIcons.add("");
        prefIds.add(BrandLogos.MEERU);
        prefLabels.add("Meeru emblem");
        prefIcons.add("");
        for (int i = 0; i < BrandLogos.IDS.length; i++) {
            prefIds.add(BrandLogos.IDS[i]);
            prefLabels.add(BrandLogos.LABELS[i]);
            prefIcons.add(BrandLogos.IDS[i]);
        }
        GridLayout brandGrid = new GridLayout(act);
        brandGrid.setColumnCount(Ui.portrait ? 3 : 4);
        String currentBrand = prefs.brandLogo();
        for (int i = 0; i < prefIds.size(); i++) {
            final String pid = prefIds.get(i);
            boolean sel = currentBrand.equals(pid);
            LinearLayout cell = Ui.col(act);
            cell.setGravity(Gravity.CENTER_HORIZONTAL);
            cell.setPadding(Ui.u(6f), Ui.u(8f), Ui.u(6f), Ui.u(8f));
            cell.setClickable(true);
            cell.setFocusable(true);
            cell.setBackground(sel ? Ui.roundStroke(th.accentAlpha(36), 13f, th.accent, 1.6f) : Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f));
            String brandId = prefIcons.get(i);
            ImageView emblem = new ImageView(act);
            int resId = 0;
            if (brandId != null && !brandId.isEmpty()) {
                resId = act.getResources().getIdentifier("brand_" + brandId, "drawable", act.getPackageName());
            }
            if (resId != 0) {
                emblem.setImageResource(resId);
                emblem.setColorFilter(sel ? th.accentGlow : th.text);
            } else {
                emblem.setImageResource(BrandLogos.AUTO.equals(pid) ? R.drawable.ic_car : R.drawable.ic_sparkle);
                emblem.setColorFilter(sel ? th.accentGlow : th.textDim);
            }
            int isz = Ui.u(26f);
            cell.addView(emblem, new LinearLayout.LayoutParams(isz, isz));
            cell.addView(Ui.hSpace(act, 4f));
            TextView n = Ui.medium(act, prefLabels.get(i), 10.5f, sel ? th.accent : th.text);
            n.setSingleLine(true);
            n.setGravity(Gravity.CENTER);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(n, matchWrap());
            cell.setOnClickListener(v -> {
                prefs.setBrandLogo(pid);
                render();
                act.toast("Startup logo: " + BrandLogos.prefLabel(pid, prefs.vehicleId()));
            });
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            int m = Ui.u(3f);
            glp.setMargins(m, m, m, m);
            brandGrid.addView(cell, glp);
        }
        brandCard.addView(brandGrid, matchWrap());
        TextView btip = Ui.body(act, "Manufacturer marks are monochrome official brand logos (via Simple Icons) drawn for this launcher; they are trademarks of their respective owners.", 10.5f, th.textDim);
        btip.setLayoutParams(matchWrap());
        btip.setPadding(0, Ui.u(6f), 0, 0);
        brandCard.addView(btip);
        col.addView(brandCard, matchWrap());
    }

    // ---------------------- Home screen & widgets ----------------------

    private void buildHome(LinearLayout col) {
        // ---- Style picker ----
        LinearLayout styleCard = Ui.cardBox(act, th, 20f, 16f);
        styleCard.addView(sectionHeader("Home screen style"));
        styleCard.addView(space(8f));
        String[][] styles = {
                {"Classic", "Studio car stage with live tiles, Google Maps card and Android Auto card."},
                {"Showroom Stage", "Left control rail, centred car with model title, map + music cards and a bottom row of pill widgets."}
        };
        for (int i = 0; i < styles.length; i++) {
            final int idx = i;
            boolean sel = prefs.homeStyle() == i;
            LinearLayout box = Ui.col(act);
            box.setPadding(Ui.u(13f), Ui.u(10f), Ui.u(13f), Ui.u(10f));
            box.setBackground(sel ? Ui.roundStroke(th.accentAlpha(34), 15f, th.accent, 1.6f) : Ui.roundStroke(th.card2, 15f, th.cardStroke, 1f));
            box.setClickable(true);
            box.setFocusable(true);
            LinearLayout head = Ui.row(act);
            head.setLayoutParams(matchWrap());
            TextView t = Ui.medium(act, styles[i][0], 14.5f, sel ? th.accent : th.text);
            head.addView(t);
            head.addView(Ui.spacer(act));
            if (sel) head.addView(Ui.pill(act, "ACTIVE", th.accentAlpha(40), th.accent, 10f, 9f, 4f));
            box.addView(head);
            TextView d = Ui.body(act, styles[i][1], 11.5f, th.textDim);
            d.setLayoutParams(matchWrap());
            box.addView(d);
            box.setOnClickListener(v -> {
                prefs.setHomeStyle(idx);
                render();
                act.toast(styles[idx][0] + " home style selected");
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = Ui.u(7f);
            styleCard.addView(box, blp);
        }
        col.addView(styleCard, matchWrap());
        col.addView(space(12f));

        // ---- Widget picker ----
        LinearLayout wCard = Ui.cardBox(act, th, 20f, 16f);
        LinearLayout wh = Ui.row(act);
        wh.setLayoutParams(matchWrap());
        wh.addView(sectionHeader("Home widgets"));
        wh.addView(Ui.spacer(act));
        String[] chosen = prefs.widgetList();
        TextView count = Ui.medium(act, chosen.length + " / " + WidgetCatalog.MAX_WIDGETS + " selected", 12f, chosen.length >= WidgetCatalog.MAX_WIDGETS ? th.warn : th.textDim);
        wh.addView(count);
        wCard.addView(wh);
        wCard.addView(space(6f));
        TextView note = Ui.body(act, "Pick up to 5 widgets. OBD-II widgets (RPM, coolant, battery, fuel) stay hidden on Home while no adapter is connected — so you never see empty tiles. Long-press a widget on Home to swap or remove it.", 11.5f, th.textDim);
        note.setLayoutParams(matchWrap());
        wCard.addView(note);
        wCard.addView(space(9f));

        for (int i = 0; i < WidgetCatalog.IDS.length; i++) {
            final String id = WidgetCatalog.IDS[i];
            boolean sel = WidgetCatalog.contains(chosen, id);
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            row.setPadding(Ui.u(10f), Ui.u(8f), Ui.u(10f), Ui.u(8f));
            row.setBackground(sel ? Ui.roundStroke(th.accentAlpha(24), 13f, th.accentAlpha(120), 1f) : Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.u(6f);
            row.setLayoutParams(rlp);
            LinearLayout tt = Ui.col(act);
            TextView t = Ui.medium(act, WidgetCatalog.NAMES[i], 13.5f, th.text);
            t.setSingleLine(true);
            tt.addView(t);
            TextView d = Ui.body(act, WIDGET_DESC[i], 10.5f, th.textDim);
            d.setSingleLine(true);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tt.addView(d);
            row.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.vSpace(act, 8f));
            final TextView btn = Ui.chip(act, sel ? "Remove" : "Add", sel, th, 11.5f);
            btn.setMinWidth(Ui.u(78f));
            btn.setOnClickListener(v -> {
                String[] cur = prefs.widgetList();
                if (WidgetCatalog.contains(cur, id)) {
                    prefs.removeWidget(id);
                } else if (cur.length >= WidgetCatalog.MAX_WIDGETS) {
                    act.toast("Maximum " + WidgetCatalog.MAX_WIDGETS + " widgets — remove one first");
                    return;
                } else {
                    prefs.addWidget(id);
                }
                render();
            });
            row.addView(btn);
            row.setOnClickListener(v -> btn.performClick());
            wCard.addView(row);
        }
        wCard.addView(space(4f));
        LinearLayout actions = Ui.row(act);
        actions.setLayoutParams(matchWrap());
        LinearLayout reset = button("Restore defaults", R.drawable.ic_refresh, false, v -> {
            prefs.resetWidgets();
            render();
            act.toast("Default widgets restored");
        });
        actions.addView(reset);
        actions.addView(Ui.spacer(act));
        LinearLayout preview = button("Open home", R.drawable.ic_home, true, v -> act.goHome());
        actions.addView(preview);
        wCard.addView(actions);
        col.addView(wCard, matchWrap());
        col.addView(space(12f));

        // ---- Custom car brand & model (shown beside "CUSTOM BUILD" tag on Home) ----
        LinearLayout customCard = Ui.cardBox(act, th, 20f, 16f);
        customCard.addView(sectionHeader("Custom car brand & model"));
        customCard.addView(space(6f));
        customCard.addView(Ui.body(act,
                "Shown in the car tag when a custom photo is selected (instead of the default “CUSTOM BUILD”).",
                11.5f, th.textDim));
        customCard.addView(space(9f));
        customCard.addView(editField("Brand", prefs.customCarBrand(), "e.g. Suzuki", 24, false, s -> {
            prefs.setCustomCarBrand(s);
            act.rebuild();
        }));
        customCard.addView(space(8f));
        customCard.addView(editField("Model", prefs.customCarModel(), "e.g. Alto", 24, false, s -> {
            prefs.setCustomCarModel(s);
            act.rebuild();
        }));
        customCard.addView(space(8f));
        customCard.addView(editField("Custom tag (optional override)", prefs.customCarName(), "e.g. Suzuki Alto", 32, false, s -> {
            prefs.setCustomCarName(s);
            act.rebuild();
        }));
        col.addView(customCard, matchWrap());
        col.addView(space(12f));

        // ---- Internet QR transfer (Vercel) ----
        LinearLayout xferCard = Ui.cardBox(act, th, 20f, 16f);
        xferCard.addView(sectionHeader("Phone → Car QR transfer (Vercel)"));
        xferCard.addView(space(6f));
        xferCard.addView(Ui.body(act,
                "Set your Vercel deployment URL (e.g. https://your-project.vercel.app) to upload custom car photos over the internet via QR code. Leave empty to use the local Wi-Fi transfer.",
                11.5f, th.textDim));
        xferCard.addView(space(9f));
        xferCard.addView(editField("Vercel URL", prefs.transferServerUrl(), "https://your-project.vercel.app", 64, false, s -> {
            prefs.setTransferServerUrl(s);
            act.rebuild();
        }));
        col.addView(xferCard, matchWrap());
    }

    // ---------------------- Greeting & Goodbye ----------------------

    private void buildRituals(LinearLayout col) {
        final TextView[] previewRef = new TextView[1];

        // ---- Identity ----
        LinearLayout idCard = Ui.cardBox(act, th, 20f, 16f);
        idCard.addView(sectionHeader("Your welcome"));
        idCard.addView(space(8f));
        idCard.addView(editField("Your name", prefs.ownerName(), "Driver", 24, false, s -> {
            prefs.setOwnerName(s);
            refreshWelcomePreview(previewRef[0]);
        }));
        idCard.addView(space(7f));
        idCard.addView(editField("Airline / greeting name", prefs.airlineName(), "Honda Airlines", 32, false, s -> {
            prefs.setAirlineName(s);
            refreshWelcomePreview(previewRef[0]);
        }));
        idCard.addView(space(7f));
        idCard.addView(editField("Greeting line (use {airline} and {name})", prefs.greetingTemplate(), "Welcome to {airline}, {name}", 60, false, s -> {
            prefs.setGreetingTemplate(s);
            refreshWelcomePreview(previewRef[0]);
        }));
        idCard.addView(space(9f));
        TextView pvLabel = Ui.medium(act, "PREVIEW", 10f, th.textDim);
        pvLabel.setLetterSpacing(0.16f);
        idCard.addView(pvLabel);
        TextView pv = Ui.title(act, prefs.welcomeLine(), 24f, th.text);
        pv.setSingleLine(true);
        pv.setPadding(0, Ui.u(4f), 0, 0);
        previewRef[0] = pv;
        refreshWelcomePreview(pv);
        idCard.addView(pv);
        TextView spoken = Ui.body(act, "Spoken: “Welcome aboard " + prefs.airlineName() + ", " + prefs.ownerName() + ". Please fasten your seatbelt, we're ready for takeoff.”", 11f, th.textDim);
        spoken.setLayoutParams(matchWrap());
        spoken.setPadding(0, Ui.u(4f), 0, 0);
        idCard.addView(spoken);
        col.addView(idCard, matchWrap());
        col.addView(space(12f));

        // ---- Welcome ritual ----
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Welcome ritual"));
        card.addView(space(9f));
        card.addView(toggleRow("Play welcome on startup", prefs.welcomeEnabled(), v -> prefs.setWelcomeEnabled(v), R.drawable.ic_play));
        card.addView(space(8f));
        card.addView(Ui.medium(act, "Greeting sound (mixes over music — never pauses it)", 12.5f, th.textDim));
        card.addView(space(6f));
        LinearLayout greetingRow = Ui.row(act);
        for (int i = 0; i < GREETING_LABELS.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, GREETING_LABELS[i], prefs.greetingMode() == i, th, 12f);
            chip.setOnClickListener(v -> {
                prefs.setGreetingMode(idx);
                AudioRitual.test(act, idx);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < GREETING_LABELS.length - 1 ? Ui.u(6f) : 0;
            greetingRow.addView(chip, lp);
        }
        card.addView(greetingRow, matchWrap());
        card.addView(space(8f));

        LinearLayout audioRow = Ui.row(act);
        audioRow.setLayoutParams(matchWrap());
        LinearLayout pick = button("Pick custom audio (≤ 20 s)", R.drawable.ic_upload, false, v -> act.pickAudio(MainActivity.REQ_AUDIO));
        audioRow.addView(pick, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        audioRow.addView(hSpace(8f));
        TextView testChip = Ui.chip(act, "Test sound", false, th, 12.5f);
        testChip.setOnClickListener(v -> {
            AudioRitual.test(act, prefs.greetingMode());
            act.toast("Playing greeting over current audio");
        });
        audioRow.addView(testChip, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.65f));
        card.addView(audioRow);
        TextView audioStatusTv = Ui.body(act, "", 11f, th.textDim);
        audioStatusTv.setLayoutParams(matchWrap());
        audioStatusTv.setPadding(0, Ui.u(5f), 0, 0);
        String name = prefs.customAudioName();
        String uri = prefs.customAudioUri();
        if (prefs.greetingMode() == 2 && uri.isEmpty()) {
            audioStatusTv.setText("No custom clip yet — Meeru falls back to its synth welcome chime. Pick a clip up to 20 seconds.");
            audioStatusTv.setTextColor(th.warn);
        } else if (!uri.isEmpty()) {
            audioStatusTv.setText("Custom clip: " + (name.isEmpty() ? "custom greeting" : name) + " · plays over music, loudness-normalised.");
            audioStatusTv.setTextColor(th.textDim);
        } else {
            audioStatusTv.setText("Chime = built-in synth · Spoken = TTS with your name · Custom = your own clip (≤ 20 s) · Silent.");
            audioStatusTv.setTextColor(th.textDim);
        }
        card.addView(audioStatusTv);
        col.addView(card, matchWrap());
        col.addView(space(12f));

        // ---- Goodbye ritual ----
        LinearLayout gCard = Ui.cardBox(act, th, 20f, 16f);
        gCard.addView(sectionHeader("Goodbye ritual"));
        gCard.addView(space(9f));
        gCard.addView(toggleRow("Play goodbye on power-off", prefs.goodbyeEnabled(), v -> prefs.setGoodbyeEnabled(v), R.drawable.ic_power));
        gCard.addView(space(8f));

        LinearLayout delayRow = Ui.row(act);
        delayRow.setLayoutParams(matchWrap());
        LinearLayout dl = Ui.col(act);
        dl.addView(Ui.medium(act, "Goodbye screen delay", 13f, th.text));
        dl.addView(Ui.body(act, "Time to show the goodbye car before power-down", 11f, th.textDim));
        delayRow.addView(dl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        delayRow.addView(smallStep("−", v -> { prefs.setGoodbyeDelaySec(prefs.goodbyeDelaySec() - 1); render(); }));
        TextView delayTv = Ui.title(act, prefs.goodbyeDelaySec() + " s", 20f, th.accentGlow);
        delayTv.setGravity(Gravity.CENTER);
        delayRow.addView(delayTv, new LinearLayout.LayoutParams(Ui.u(56f), ViewGroup.LayoutParams.WRAP_CONTENT));
        delayRow.addView(smallStep("+", v -> { prefs.setGoodbyeDelaySec(prefs.goodbyeDelaySec() + 1); render(); }));
        gCard.addView(delayRow, matchWrap());
        gCard.addView(space(9f));

        LinearLayout previews = Ui.row(act);
        previews.setLayoutParams(matchWrap());
        LinearLayout pw = button("Preview welcome", R.drawable.ic_flash, false, v -> {
            if (prefs.welcomeEnabled()) act.showWelcome(true);
            else act.toast("Turn the welcome ritual on first");
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        plp.rightMargin = Ui.u(8f);
        previews.addView(pw, plp);
        LinearLayout pg = button("Preview goodbye", R.drawable.ic_power, false, v -> act.showGoodbye(true));
        previews.addView(pg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        gCard.addView(previews);
        TextView tip = Ui.body(act, "Spoken greetings use your head unit's TTS voice and say your name (e.g. “Welcome aboard Honda Airlines, Saad…” and “Goodbye, Saad”). Custom audio is trimmed to its last 20 seconds if longer and loudness-normalised so quiet clips stay audible over music.", 11f, th.textDim);
        tip.setLayoutParams(matchWrap());
        tip.setPadding(0, Ui.u(8f), 0, 0);
        gCard.addView(tip);
        col.addView(gCard, matchWrap());
    }

    private void refreshWelcomePreview(TextView tv) {
        if (tv == null) return;
        tv.setText(prefs.welcomeLine());
        Ui.fitText(tv, 24f, 13f, Ui.screenW * (Ui.portrait ? 0.82f : 0.55f));
    }

    private LinearLayout smallStep(String label, View.OnClickListener l) {
        TextView tv = Ui.title(act, label, 20f, th.text);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f), th.accentAlpha(60)));
        int s = Ui.u(34f);
        tv.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        tv.setOnClickListener(l);
        LinearLayout holder = Ui.row(act);
        holder.addView(tv);
        return holder;
    }

    private View toggleRow(String label, boolean checked, ToggleCallback cb, int icon) {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        row.addView(Ui.icon(act, icon, th.textDim, 17f));
        row.addView(Ui.vSpace(act, 8f));
        row.addView(Ui.medium(act, label, 13.5f, th.text), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] state = {checked};
        TextView chip = Ui.pill(act, checked ? "ON" : "OFF", checked ? Theme.withAlpha(th.ok, 40) : th.card2, checked ? th.ok : th.textDim, 12f, 13f, 5.5f);
        chip.setOnClickListener(v -> {
            state[0] = !state[0];
            chip.setText(state[0] ? "ON" : "OFF");
            chip.setTextColor(state[0] ? th.ok : th.textDim);
            chip.setBackground(Ui.round(state[0] ? Theme.withAlpha(th.ok, 40) : th.card2, 999f));
            cb.onToggle(state[0]);
        });
        row.addView(chip);
        return row;
    }

    private interface ToggleCallback { void onToggle(boolean on); }

    // ---------------------- OBD ----------------------

    private void buildObd(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Live OBD-II"));
        card.addView(space(7f));
        card.addView(Ui.body(act, "Adapter: " + OBD_LABELS[prefs.obdType()], 12.5f, th.textDim), matchWrap());
        TextView note = Ui.body(act, "Connect, pair and test your ELM327 in Diagnostics. Readings are live from the ECU; unsupported values show — and are never faked. Home hides RPM, coolant, battery and fuel widgets while no adapter is connected.", 11f, th.textDim);
        note.setLayoutParams(matchWrap());
        note.setPadding(0, Ui.u(4f), 0, Ui.u(9f));
        card.addView(note);
        card.addView(button("Open Diagnostics", R.drawable.ic_diag, true, v -> act.open("diag")), wrap());
        col.addView(card, matchWrap());
    }

    // ---------------------- Android Auto ----------------------

    private void buildAndroidAuto(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Android Auto integration"));
        card.addView(space(8f));

        LinearLayout bridgeRow = Ui.row(act);
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, AutoBridge.BRIDGE_NAMES[i], prefs.aaBridge() == i, th, 12f);
            chip.setOnClickListener(v -> {
                prefs.setAaBridge(idx);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.u(6f) : 0;
            bridgeRow.addView(chip, lp);
        }
        card.addView(bridgeRow, matchWrap());
        card.addView(space(8f));

        LinearLayout warn = Ui.row(act);
        warn.setBackground(Ui.roundStroke(Theme.withAlpha(th.warn, 24), 12f, Theme.withAlpha(th.warn, 90), 1f));
        warn.setPadding(Ui.u(10f), Ui.u(7f), Ui.u(10f), Ui.u(7f));
        warn.setGravity(Gravity.TOP);
        warn.addView(Ui.icon(act, R.drawable.ic_warning, th.warn, 14f));
        warn.addView(Ui.vSpace(act, 7f));
        TextView wtext = Ui.body(act, "Open Headunit and DiAuto are unofficial, third-party bridges — uncertified by Google and outside Meeru's warranty and support. Install them yourself and use at your own risk.", 11f, th.night ? 0xFFE6D3B0 : th.warn);
        warn.addView(wtext, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(warn, matchWrap());
        card.addView(space(10f));

        // ---- Connection mode ----
        card.addView(Ui.medium(act, "OPEN HEADUNIT CONNECTION", 10.5f, th.accentGlow));
        card.addView(space(6f));
        LinearLayout modeRow = Ui.row(act);
        for (int i = 0; i < AutoBridge.MODE_NAMES.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, AutoBridge.MODE_NAMES[i], prefs.aaMode() == i, th, 12f);
            chip.setOnClickListener(v -> {
                prefs.setAaMode(idx);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < AutoBridge.MODE_NAMES.length - 1 ? Ui.u(6f) : 0;
            modeRow.addView(chip, lp);
        }
        card.addView(modeRow, matchWrap());
        card.addView(space(6f));
        TextView modeDesc = Ui.body(act, AutoBridge.MODE_DESCRIPTIONS[Math.max(0, Math.min(2, prefs.aaMode()))], 11.5f, th.textDim);
        modeDesc.setLayoutParams(matchWrap());
        card.addView(modeDesc);
        card.addView(space(10f));

        card.addView(editField("Open Headunit phone Bluetooth name", prefs.openhuDeviceName(), "meer's Alto", 40, false, s -> prefs.setOpenhuDeviceName(s)));
        card.addView(space(6f));
        card.addView(editField("Open Headunit phone Bluetooth MAC", prefs.openhuMac(), "01:1D:B2:52:39:34", 17, true, s -> prefs.setOpenhuMac(s)));
        card.addView(space(6f));
        card.addView(editField("DiAuto / custom bridge package", prefs.aaCustomPkg(), AutoBridge.DIAUTO_PKG, 80, false, s -> prefs.setAaCustomPkg(s)));
        card.addView(space(9f));

        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        LinearLayout test = button("Test connect", R.drawable.ic_android_auto, true, v -> {
            String msg = AutoBridge.connect(act, prefs);
            if (msg != null) act.toast(msg);
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = Ui.u(8f);
        row.addView(test, tlp);
        LinearLayout open = button("Open bridge app", R.drawable.ic_android_auto, false, v -> {
            String msg = AutoBridge.launchBridgeApp(act, prefs);
            if (msg != null) act.toast(msg);
        });
        row.addView(open, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        card.addView(space(8f));

        TextView detail = Ui.body(act, "Open Headunit (USB-first): Meeru broadcasts ACTION_CONNECT (no extras) followed by ACTION_CHECK_USB to com.andrerinas.openheadunit.automation.AutomationReceiver, so plugging your phone into the head unit's USB port and tapping Connect opens Android Auto. It can also query state (ACTION_QUERY_STATE) or disconnect (ACTION_DISCONNECT).\nUSB + wireless adds a Bluetooth wake (device name / MAC) when no cable is detected. Wireless mode uses the Bluetooth wake only.\nDiAuto: launches the DiAuto app (default package " + AutoBridge.DIAUTO_PKG + ").", 11f, th.textDim);
        detail.setLayoutParams(matchWrap());
        card.addView(detail);
        col.addView(card, matchWrap());
    }

    private View editField(String label, String value, String hint, int maxLen, boolean caps, final TextSetter setter) {
        LinearLayout box = Ui.col(act);
        box.setLayoutParams(matchWrap());
        box.addView(Ui.medium(act, label, 11.5f, th.textDim));
        box.addView(space(4f));
        EditText et = new EditText(act);
        et.setText(value);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(th.text);
        et.setHintTextColor(th.textFaint);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(14f));
        et.setTypeface(Ui.TF_MED);
        et.setInputType(InputType.TYPE_CLASS_TEXT | (caps ? InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS : 0));
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setBackground(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f));
        int ph = Ui.u(10f), pv = Ui.u(8f);
        et.setPadding(ph, pv, ph, pv);
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { setter.set(s.toString()); }
        });
        box.addView(et, matchWrap());
        return box;
    }

    private interface TextSetter { void set(String s); }

    // ---------------------- Region ----------------------

    private void buildRegion(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("City · weather, map & sunset"));
        card.addView(space(9f));
        GridLayout cityGrid = new GridLayout(act);
        cityGrid.setColumnCount(Ui.portrait ? 2 : 3);
        for (int i = 0; i < Cities.names.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, Cities.names[i], prefs.cityIndex() == i, th, 12.5f);
            chip.setOnClickListener(v -> {
                prefs.setCityIndex(idx);
                render();
                act.toast(Cities.name(idx) + " selected — weather & map update on Home");
            });
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            int m = Ui.u(3f);
            glp.setMargins(m, m, m, m);
            cityGrid.addView(chip, glp);
        }
        card.addView(cityGrid, matchWrap());
        TextView tip = Ui.body(act, "Your city drives the home weather, map preview, sunset/sunrise day/night timing and the clock screen shown on power-button long-press.", 11f, th.textDim);
        tip.setLayoutParams(matchWrap());
        tip.setPadding(0, Ui.u(8f), 0, 0);
        card.addView(tip);
        col.addView(card, matchWrap());
    }

    // ---------------------- Visualizer source ----------------------

    private void buildVisualizer(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Visualizer audio source"));
        card.addView(space(8f));
        String[][] opts = {
                {"System audio", "Reacts to music playing on this device. On Android 10+ Android asks you to allow playback capture (audio is analysed live, never stored); Android 9 and older use the system audio Visualizer when the head unit supports it."},
                {"Microphone", "Reacts to ambient sound picked up by the head unit microphone. Meeru asks for microphone permission and never records or uploads audio."}
        };
        for (int i = 0; i < opts.length; i++) {
            final boolean mic = i == 1;
            final String optName = opts[i][0];
            boolean sel = prefs.visualizerMic() == mic;
            LinearLayout box = Ui.col(act);
            box.setPadding(Ui.u(13f), Ui.u(10f), Ui.u(13f), Ui.u(10f));
            box.setBackground(sel ? Ui.roundStroke(th.accentAlpha(34), 15f, th.accent, 1.6f) : Ui.roundStroke(th.card2, 15f, th.cardStroke, 1f));
            box.setClickable(true);
            box.setFocusable(true);
            LinearLayout head = Ui.row(act);
            head.setLayoutParams(matchWrap());
            head.addView(Ui.icon(act, mic ? R.drawable.ic_mic : R.drawable.ic_music, sel ? th.accent : th.textDim, 18f));
            head.addView(Ui.vSpace(act, 8f));
            TextView t = Ui.medium(act, opts[i][0], 14.5f, sel ? th.accent : th.text);
            head.addView(t);
            head.addView(Ui.spacer(act));
            if (sel) head.addView(Ui.pill(act, "ACTIVE", th.accentAlpha(40), th.accent, 10f, 9f, 4f));
            box.addView(head);
            TextView d = Ui.body(act, opts[i][1], 11.5f, th.textDim);
            d.setLayoutParams(matchWrap());
            d.setPadding(0, Ui.u(4f), 0, 0);
            box.addView(d);
            box.setOnClickListener(v -> {
                prefs.setVisualizerMic(mic);
                render();
                act.toast("Visualizer source: " + optName);
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = Ui.u(7f);
            card.addView(box, blp);
        }
        card.addView(space(2f));
        card.addView(button("Open Visualizer", R.drawable.ic_music, true, v -> act.open("visualizer")), wrap());
        col.addView(card, matchWrap());
        col.addView(space(12f));

        // ---- Sensitivity ----
        LinearLayout sensCard = Ui.cardBox(act, th, 20f, 16f);
        sensCard.addView(sectionHeader("Visualizer sensitivity"));
        sensCard.addView(space(6f));
        TextView sdesc = Ui.body(act, "Raise sensitivity for quiet music or quiet head-unit output; lower it if the waves stay pinned at the top. Applies to both system audio and microphone.", 11.5f, th.textDim);
        sdesc.setLayoutParams(matchWrap());
        sensCard.addView(sdesc);
        sensCard.addView(space(10f));
        LinearLayout sensRow = Ui.row(act);
        sensRow.setLayoutParams(matchWrap());
        sensRow.setGravity(Gravity.CENTER_VERTICAL);
        sensRow.addView(smallStep("−", v -> {
            int p = Math.max(0, VisualizerMath.toProgress(prefs.visualizerSensitivity()) - 1);
            prefs.setVisualizerSensitivity(VisualizerMath.fromProgress(p));
            render();
        }));
        TextView sval = Ui.title(act, VisualizerMath.label(prefs.visualizerSensitivity()), 24f, th.accentGlow);
        sval.setGravity(Gravity.CENTER);
        sensRow.addView(sval, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sensRow.addView(smallStep("+", v -> {
            int p = Math.min(VisualizerMath.maxProgress(), VisualizerMath.toProgress(prefs.visualizerSensitivity()) + 1);
            prefs.setVisualizerSensitivity(VisualizerMath.fromProgress(p));
            render();
        }));
        sensCard.addView(sensRow);
        sensCard.addView(space(8f));
        LinearLayout presetRow = Ui.row(act);
        presetRow.setLayoutParams(matchWrap());
        float[] presets = {0.50f, 1.00f, 1.50f, 2.00f, 3.00f};
        for (int i = 0; i < presets.length; i++) {
            final float pv = presets[i];
            boolean sel = Math.abs(prefs.visualizerSensitivity() - pv) < 0.01f;
            TextView chip = Ui.chip(act, VisualizerMath.label(pv), sel, th, 11.5f);
            chip.setOnClickListener(v -> {
                prefs.setVisualizerSensitivity(pv);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < presets.length - 1 ? Ui.u(5f) : 0;
            presetRow.addView(chip, lp);
        }
        sensCard.addView(presetRow);
        TextView srange = Ui.body(act, "Range 0.25× – 3.00× in 0.25× steps · default 1.00×", 10.5f, th.textDim);
        srange.setLayoutParams(matchWrap());
        srange.setPadding(0, Ui.u(8f), 0, 0);
        sensCard.addView(srange);
        col.addView(sensCard, matchWrap());
    }

    // ---------------------- Fuel & trip cost ----------------------

    private void buildFuel(LinearLayout col) {
        final TextView[] previewRef = new TextView[1];
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("Fuel & trip cost"));
        card.addView(space(6f));
        TextView desc = Ui.body(act, "The Trip widget estimates fuel cost from your car's average and the local fuel price. Enter them below; Meeru saves as you type.", 11.5f, th.textDim);
        desc.setLayoutParams(matchWrap());
        card.addView(desc);
        card.addView(space(10f));

        card.addView(numberField("Fuel price per litre ($)", String.format(Locale.US, "%.2f", prefs.fuelPricePerL()), "1.10", 7, s -> {
            double v = parseDouble(s, Double.NaN);
            if (!Double.isNaN(v) && v >= 0) {
                prefs.setFuelPricePerL(v);
                refreshFuelPreview(previewRef[0]);
            }
        }));
        card.addView(space(8f));
        card.addView(numberField("Car's fuel average (km per litre)", String.format(Locale.US, "%.1f", prefs.fuelAverageKmL()), "14.0", 6, s -> {
            double v = parseDouble(s, Double.NaN);
            if (!Double.isNaN(v) && v > 0) {
                prefs.setFuelAverageKmL(v);
                refreshFuelPreview(previewRef[0]);
            }
        }));
        card.addView(space(10f));

        TextView pvLabel = Ui.medium(act, "CURRENT TRIP ESTIMATE", 10f, th.textDim);
        pvLabel.setLetterSpacing(0.16f);
        card.addView(pvLabel);
        TextView pv = Ui.title(act, "", 20f, th.accentGlow);
        pv.setSingleLine(true);
        pv.setPadding(0, Ui.u(3f), 0, 0);
        previewRef[0] = pv;
        refreshFuelPreview(pv);
        card.addView(pv);
        TextView tip = Ui.body(act, "Cost = (km ÷ km/L) × price per litre, shown with $ in the Trip widget. Defaults: $1.10 per litre and 14.0 km/L — change them to match your car and local pump price. Tap the Trip widget to switch Trip A / Trip B; long-press to reset the visible trip.", 11f, th.textDim);
        tip.setLayoutParams(matchWrap());
        tip.setPadding(0, Ui.u(8f), 0, 0);
        card.addView(tip);
        col.addView(card, matchWrap());

        col.addView(space(10f));
        LinearLayout quick = Ui.cardBox(act, th, 20f, 16f);
        quick.addView(sectionHeader("Quick presets"));
        quick.addView(space(6f));
        LinearLayout presetRow = Ui.row(act);
        presetRow.setLayoutParams(matchWrap());
        double[] prices = {1.10, 1.50, 2.00, 3.00};
        for (int i = 0; i < prices.length; i++) {
            final double price = prices[i];
            TextView chip = Ui.chip(act, String.format(Locale.US, "$%.2f/L", price), Math.abs(prefs.fuelPricePerL() - price) < 0.005, th, 11.5f);
            chip.setOnClickListener(v -> {
                prefs.setFuelPricePerL(price);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < prices.length - 1 ? Ui.u(5f) : 0;
            presetRow.addView(chip, lp);
        }
        quick.addView(presetRow);
        quick.addView(space(6f));
        LinearLayout avgRow = Ui.row(act);
        avgRow.setLayoutParams(matchWrap());
        double[] avgs = {10.0, 12.0, 14.0, 18.0};
        for (int i = 0; i < avgs.length; i++) {
            final double avg = avgs[i];
            TextView chip = Ui.chip(act, String.format(Locale.US, "%.1f km/L", avg), Math.abs(prefs.fuelAverageKmL() - avg) < 0.05, th, 11.5f);
            chip.setOnClickListener(v -> {
                prefs.setFuelAverageKmL(avg);
                render();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < avgs.length - 1 ? Ui.u(5f) : 0;
            avgRow.addView(chip, lp);
        }
        quick.addView(avgRow);
        col.addView(quick, matchWrap());
    }

    private void refreshFuelPreview(TextView tv) {
        if (tv == null) return;
        int trip = prefs.tripVisible();
        double km = 0;
        try { km = GeoTracker.get(act).distanceKm(trip); } catch (Throwable ignored) {}
        tv.setText(TripMath.tripLabel(trip) + " · " + TripMath.kmText(km) + " · " + TripMath.costText(km, prefs.fuelAverageKmL(), prefs.fuelPricePerL()));
    }

    private static double parseDouble(String s, double fallback) {
        if (s == null) return fallback;
        try {
            String t = s.trim().replace(',', '.');
            if (t.isEmpty() || t.equals(".") || t.equals("-")) return fallback;
            return Double.parseDouble(t);
        } catch (Exception e) {
            return fallback;
        }
    }

    private View numberField(String label, String value, String hint, int maxLen, final TextSetter setter) {
        LinearLayout box = Ui.col(act);
        box.setLayoutParams(matchWrap());
        box.addView(Ui.medium(act, label, 11.5f, th.textDim));
        box.addView(space(4f));
        EditText et = new EditText(act);
        et.setText(value);
        et.setHint(hint);
        et.setSingleLine(true);
        et.setTextColor(th.text);
        et.setHintTextColor(th.textFaint);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(14f));
        et.setTypeface(Ui.TF_MED);
        et.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setBackground(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f));
        int ph = Ui.u(10f), pv = Ui.u(8f);
        et.setPadding(ph, pv, ph, pv);
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { setter.set(s.toString()); }
        });
        box.addView(et, matchWrap());
        return box;
    }

    // ---------------------- Permissions ----------------------

    private static class PermRow {
        String title, desc;
        boolean granted;
        boolean special;
        Runnable action;
        Runnable manage;
    }

    private boolean locationGranted() {
        return act.hasPerm(Manifest.permission.ACCESS_FINE_LOCATION) && act.hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION);
    }

    private boolean micGranted() {
        return act.hasPerm(Manifest.permission.RECORD_AUDIO);
    }

    private boolean bluetoothGranted() {
        return Build.VERSION.SDK_INT < 31 || act.hasPerm(PERM_BT_CONNECT);
    }

    private boolean notificationsGranted() {
        if (Build.VERSION.SDK_INT >= 33) return act.hasPerm(PERM_POST_NOTIFICATIONS);
        try {
            android.app.NotificationManager nm = (android.app.NotificationManager) act.getSystemService(android.content.Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.areNotificationsEnabled()) return false;
        } catch (Throwable ignored) {}
        return true;
    }

    private boolean notificationAccessEnabled() {
        try {
            String flat = Settings.Secure.getString(act.getContentResolver(), "enabled_notification_listeners");
            if (flat == null || flat.isEmpty()) return false;
            ComponentName wanted = new ComponentName(act, MapsNavService.class);
            for (String piece : flat.split(":")) {
                if (piece == null) continue;
                ComponentName cn = ComponentName.unflattenFromString(piece);
                if (wanted.equals(cn)) return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private boolean installPermissionGranted() {
        return !Updater.needsInstallPermission(act);
    }

    private List<PermRow> permissionRows() {
        List<PermRow> rows = new ArrayList<>();

        PermRow loc = new PermRow();
        loc.title = "Location";
        loc.desc = "GPS speed, trip tracking and nearby map preview";
        loc.granted = locationGranted();
        loc.action = () -> act.requestPerms(() -> { if (!destroyed) render(); },
                Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
        loc.manage = this::openAppDetails;
        rows.add(loc);

        PermRow mic = new PermRow();
        mic.title = "Microphone";
        mic.desc = "Visualizer microphone and Android 10+ system-audio capture";
        mic.granted = micGranted();
        mic.action = () -> act.requestPerms(() -> { if (!destroyed) render(); }, Manifest.permission.RECORD_AUDIO);
        mic.manage = this::openAppDetails;
        rows.add(mic);

        PermRow bt = new PermRow();
        bt.title = "Bluetooth";
        bt.granted = bluetoothGranted();
        if (Build.VERSION.SDK_INT < 31) {
            bt.desc = "Bluetooth OBD-II adapters and car audio · granted at install on this Android version";
            bt.action = () -> act.toast("Bluetooth is granted at install on this Android version");
        } else {
            bt.desc = "Pair Bluetooth OBD-II adapters and connect to car audio";
            bt.action = () -> act.requestPerms(() -> { if (!destroyed) render(); }, PERM_BT_CONNECT);
        }
        bt.manage = this::openAppDetails;
        rows.add(bt);

        PermRow notif = new PermRow();
        notif.title = "Notifications";
        notif.granted = notificationsGranted();
        if (Build.VERSION.SDK_INT < 33) {
            notif.desc = "Visualizer capture notice and update prompts · managed in Android notification settings";
            notif.action = this::openNotificationSettings;
            notif.manage = this::openNotificationSettings;
        } else {
            notif.desc = "Visualizer capture notice and update prompts";
            notif.action = () -> act.requestPerms(() -> { if (!destroyed) render(); }, PERM_POST_NOTIFICATIONS);
            notif.manage = this::openNotificationSettings;
        }
        rows.add(notif);

        PermRow listener = new PermRow();
        listener.title = "Notification access";
        listener.desc = "Shows live Google Maps navigation turns and ETA in the home map widget";
        listener.granted = notificationAccessEnabled();
        listener.special = true;
        listener.action = () -> { openNotificationAccessSettings(); awaitingSpecial = "notification"; };
        listener.manage = this::openNotificationAccessSettings;
        rows.add(listener);

        PermRow install = new PermRow();
        install.title = "Install unknown apps";
        install.desc = "Download and install Meeru updates from inside the app";
        install.granted = installPermissionGranted();
        install.special = true;
        install.action = () -> { launchInstallPermission(); awaitingSpecial = "install"; };
        install.manage = this::launchInstallPermission;
        rows.add(install);

        return rows;
    }

    private String permissionsSummary() {
        List<PermRow> rows = permissionRows();
        int on = 0;
        for (PermRow r : rows) if (r.granted) on++;
        return on + " of " + rows.size() + " enabled · " + (on == rows.size() ? "all good" : "tap to review");
    }

    private boolean allPermissionsEnabled() {
        for (PermRow r : permissionRows()) if (!r.granted) return false;
        return true;
    }

    private void openAppDetails() {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + act.getPackageName()));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Throwable t) {
            act.toast("Couldn't open app settings");
        }
    }

    private void openNotificationSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, act.getPackageName());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Throwable t) {
            openAppDetails();
        }
    }

    private void openNotificationAccessSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                act.startActivity(i);
                act.toast("Open Notification access in Android settings for Meeru");
            } catch (Throwable ignored) {}
        }
    }

    private void launchInstallPermission() {
        try {
            Intent i = Updater.installPermissionIntent(act);
            act.startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                act.startActivity(i);
            } catch (Throwable ignored) {
                act.toast("Open Install unknown apps in Android settings for Meeru");
            }
        }
    }

    /** Request every runtime permission that is still off, then walk through special access pages. */
    private void enableAllPermissions() {
        if (allPermissionsEnabled()) {
            act.toast("All permissions already enabled");
            return;
        }
        List<String> missing = new ArrayList<>();
        if (!locationGranted()) {
            missing.add(Manifest.permission.ACCESS_FINE_LOCATION);
            missing.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!micGranted()) missing.add(Manifest.permission.RECORD_AUDIO);
        if (Build.VERSION.SDK_INT >= 31 && !bluetoothGranted()) missing.add(PERM_BT_CONNECT);
        if (Build.VERSION.SDK_INT >= 33 && !notificationsGranted()) missing.add(PERM_POST_NOTIFICATIONS);
        enablingAll = true;
        if (missing.isEmpty()) {
            enableAllSpecial();
            return;
        }
        act.requestPerms(() -> {
            if (destroyed) return;
            handler.post(() -> { if (!destroyed) enableAllSpecial(); });
        }, missing.toArray(new String[0]));
    }

    private void enableAllSpecial() {
        if (destroyed || !enablingAll) return;
        if (!notificationAccessEnabled()) {
            launchNotificationAccess();
            awaitingSpecial = "notification";
            return;
        }
        if (Updater.needsInstallPermission(act)) {
            launchInstallPermission();
            awaitingSpecial = "install";
            return;
        }
        enablingAll = false;
        awaitingSpecial = null;
        render();
        act.toast("All permissions enabled");
    }

    private void launchNotificationAccess() {
        openNotificationAccessSettings();
    }

    private void buildPermissions(LinearLayout col) {
        List<PermRow> rows = permissionRows();
        int on = 0;
        for (PermRow r : rows) if (r.granted) on++;

        LinearLayout top = Ui.cardBox(act, th, 20f, 16f);
        LinearLayout head = Ui.row(act);
        head.setLayoutParams(matchWrap());
        head.addView(sectionHeader("Enable all permissions"));
        head.addView(Ui.spacer(act));
        head.addView(Ui.pill(act, on + " / " + rows.size() + " ON",
                on == rows.size() ? Theme.withAlpha(th.ok, 40) : Theme.withAlpha(th.warn, 34),
                on == rows.size() ? th.ok : th.warn, 10f, 9f, 4f));
        top.addView(head);
        top.addView(space(7f));
        TextView td = Ui.body(act, "One tap asks for every permission Meeru still needs. Android shows its own prompt for location, microphone, Bluetooth and notifications, then opens any special access pages that are still off. Some permissions are optional — Meeru keeps working without them, with the related features switched off.", 11.5f, th.textDim);
        td.setLayoutParams(matchWrap());
        top.addView(td);
        top.addView(space(10f));
        LinearLayout enableAll = button(on == rows.size() ? "All permissions enabled" : "Enable all permissions",
                R.drawable.ic_check, on != rows.size(), v -> enableAllPermissions());
        top.addView(enableAll, matchWrap());
        col.addView(top, matchWrap());
        col.addView(space(12f));

        LinearLayout list = Ui.cardBox(act, th, 20f, 16f);
        list.addView(sectionHeader("Required permissions"));
        list.addView(space(8f));
        for (final PermRow r : rows) {
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(Ui.ripple(Ui.roundStroke(r.granted ? th.card2 : Theme.withAlpha(th.warn, 16), 14f,
                    r.granted ? th.cardStroke : Theme.withAlpha(th.warn, 80), 1f), th.accentAlpha(50)));
            row.setPadding(Ui.u(11f), Ui.u(10f), Ui.u(10f), Ui.u(10f));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Ui.u(7f);
            row.setLayoutParams(rlp);

            row.addView(Ui.icon(act, r.granted ? R.drawable.ic_check : R.drawable.ic_warning,
                    r.granted ? th.ok : th.warn, 18f));
            row.addView(Ui.vSpace(act, 10f));

            LinearLayout tc = Ui.col(act);
            TextView t = Ui.medium(act, r.title, 14f, th.text);
            t.setSingleLine(true);
            tc.addView(t);
            TextView d = Ui.body(act, r.desc, 11f, th.textDim);
            d.setMaxLines(2);
            d.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tc.addView(d);
            row.addView(tc, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.vSpace(act, 8f));

            LinearLayout right = Ui.col(act);
            right.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView state = Ui.pill(act, r.granted ? "ENABLED" : "DISABLED",
                    r.granted ? Theme.withAlpha(th.ok, 40) : Theme.withAlpha(th.warn, 34),
                    r.granted ? th.ok : th.warn, 10f, 8f, 4f);
            state.setSingleLine(true);
            right.addView(state);
            right.addView(space(5f));
            final TextView actionBtn = Ui.chip(act, r.granted ? (r.special ? "Open" : "Manage") : "Enable", !r.granted, th, 11.5f);
            actionBtn.setMinWidth(Ui.u(72f));
            actionBtn.setOnClickListener(v -> {
                if (r.granted) {
                    if (r.manage != null) r.manage.run();
                } else if (r.action != null) {
                    r.action.run();
                }
            });
            right.addView(actionBtn);
            row.addView(right);
            row.setOnClickListener(v -> actionBtn.performClick());
            list.addView(row);
        }
        TextView tip = Ui.body(act, "Notifications access lets Meeru show the live Google Maps navigation instruction inside the home map widget. Location is used for GPS speed, trip tracking and nearby map; microphone is only used when you pick MIC or allow system-audio capture in the Visualizer. Nothing is recorded, stored or uploaded.", 11f, th.textDim);
        tip.setLayoutParams(matchWrap());
        tip.setPadding(Ui.u(2f), Ui.u(2f), Ui.u(2f), 0);
        list.addView(tip);
        col.addView(list, matchWrap());
    }

    // ---------------------- About ----------------------

    private void buildAbout(LinearLayout col) {
        LinearLayout card = Ui.cardBox(act, th, 20f, 16f);
        card.addView(sectionHeader("About Meeru"));
        card.addView(space(7f));
        card.addView(Ui.medium(act, "Version " + Updater.currentVersionName(act) + " · free · offline-first head-unit launcher", 12.5f, th.text), matchWrap());
        card.addView(space(9f));

        // ---- Basic user details ----
        LinearLayout profile = Ui.col(act);
        profile.setLayoutParams(matchWrap());
        profile.setBackground(Ui.roundStroke(th.card2, 14f, th.cardStroke, 1f));
        profile.setPadding(Ui.u(12f), Ui.u(9f), Ui.u(12f), Ui.u(9f));
        addInfoLine(profile, "Driver", prefs.ownerName());
        addInfoLine(profile, "Greeting", prefs.airlineName());
        addInfoLine(profile, "City", Cities.name(prefs.cityIndex()));
        addInfoLine(profile, "Car", carDisplayName());
        addInfoLine(profile, "Startup logo", BrandLogos.prefLabel(prefs.brandLogo(), prefs.vehicleId()));
        addInfoLine(profile, "Home style", prefs.homeStyle() == 1 ? "Showroom Stage" : "Classic");
        addInfoLine(profile, "Version", Updater.currentVersionName(act) + " (build " + Updater.currentVersionCode(act) + ")");
        card.addView(profile);
        card.addView(space(9f));

        TextView about = Ui.body(act, "Made for Pakistani roads. Your car, your city, your drive.\n\nAttribution & data sources:\n• Maps: © OpenStreetMap contributors (openstreetmap.org) — tiles fetched from tile.openstreetmap.org and cached for offline use.\n• Weather: Open-Meteo (open-meteo.com) — free forecast API.\n• Android Auto bridges: Open Headunit / Openheadunit by andrerinas and DiAuto / DiPlay — independent open-source projects, not affiliated with Google or Meeru.\n• Startup brand marks: Simple Icons (simpleicons.org) monochrome manufacturer logos; trademarks belong to their owners.\n• Optional photo restyling: Google Gemini (user-supplied API key).\n• OBD-II: ELM327-compatible Bluetooth / Wi-Fi adapters; diagnostics are read-only plus parked code-clear — no ECU tuning.", 11.5f, th.textDim);
        about.setLayoutParams(matchWrap());
        about.setLineSpacing(Ui.uf(2f), 1.0f);
        card.addView(about);
        card.addView(space(9f));

        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        LinearLayout replay = button("Replay onboarding", R.drawable.ic_flash, false, v -> {
            prefs.setOnboarded(false);
            act.open("onboarding");
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = Ui.u(8f);
        row.addView(replay, lp);
        LinearLayout testWelcome = button("Test welcome", R.drawable.ic_play, false, v -> act.showWelcome(true));
        row.addView(testWelcome, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        col.addView(card, matchWrap());
        col.addView(space(12f));

        // ---- Updates ----
        LinearLayout up = Ui.cardBox(act, th, 20f, 16f);
        up.addView(sectionHeader("Updates"));
        up.addView(space(6f));
        TextView udesc = Ui.body(act, "Check for a newer version of Meeru and install it right here — no browser needed. Your car, settings and trips stay as they are.", 11.5f, th.textDim);
        udesc.setLayoutParams(matchWrap());
        up.addView(udesc);
        up.addView(space(9f));

        updateStatusTv = Ui.body(act, pendingUpdateApk != null && pendingUpdateApk.exists()
                ? "Update downloaded. Tap Install update to finish." : "Tap below to check whether a newer version is available.", 12f,
                pendingUpdateApk != null && pendingUpdateApk.exists() ? th.accentGlow : th.textDim);
        updateStatusTv.setLayoutParams(matchWrap());
        updateStatusTv.setPadding(0, 0, 0, Ui.u(8f));
        up.addView(updateStatusTv);

        boolean pending = pendingUpdateApk != null && pendingUpdateApk.exists();
        updateBtn = button(pending ? "Install update" : "Check for updates", pending ? R.drawable.ic_check : R.drawable.ic_refresh, true, v -> startUpdateCheck());
        updateBtnLabel = (TextView) updateBtn.getChildAt(updateBtn.getChildCount() - 1);
        up.addView(updateBtn, matchWrap());
        TextView utip = Ui.body(act, "Meeru checks for a newer version when you tap the button. If one is available it downloads, verifies and opens Android's own install confirmation.", 10.5f, th.textDim);
        utip.setLayoutParams(matchWrap());
        utip.setPadding(0, Ui.u(8f), 0, 0);
        up.addView(utip);
        col.addView(up, matchWrap());
    }

    private void addInfoLine(LinearLayout parent, String labelText, String value) {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        row.setPadding(0, Ui.u(3f), 0, Ui.u(3f));
        TextView l = Ui.body(act, labelText, 12f, th.textDim);
        l.setLayoutParams(new LinearLayout.LayoutParams(Ui.u(96f), ViewGroup.LayoutParams.WRAP_CONTENT));
        row.addView(l);
        TextView v = Ui.medium(act, value == null || value.isEmpty() ? "—" : value, 12.5f, th.text);
        v.setSingleLine(true);
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(v, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        parent.addView(row);
    }

    private void setUpdateStatus(String text, int color) {
        if (updateStatusTv == null) return;
        updateStatusTv.setText(text);
        updateStatusTv.setTextColor(color);
    }

    private void setUpdateButton(String label, boolean enabled) {
        if (updateBtnLabel != null) updateBtnLabel.setText(label);
        if (updateBtn != null) {
            updateBtn.setAlpha(enabled ? 1f : 0.6f);
            updateBtn.setEnabled(enabled);
            updateBtn.setClickable(enabled);
        }
    }

    private void startUpdateCheck() {
        if (updateChecking) return;
        if (pendingUpdateApk != null && pendingUpdateApk.exists()) {
            installPendingUpdate();
            return;
        }
        updateChecking = true;
        setUpdateButton("Checking…", false);
        setUpdateStatus("Checking for updates…", th.textDim);
        Updater.checkAndDownload(act, new Updater.Callback() {
            @Override public void onChecking() {
                if (destroyed) return;
                setUpdateStatus("Checking for updates…", th.textDim);
            }

            @Override public void onUpdateAvailable(Updater.Info info) {
                if (destroyed) return;
                setUpdateStatus("Update " + info.versionName + " is available — downloading…", th.accentGlow);
                setUpdateButton("Downloading…", false);
            }

            @Override public void onProgress(int percent) {
                if (destroyed) return;
                setUpdateStatus("Downloading update… " + percent + "%", th.accentGlow);
                setUpdateButton("Downloading " + percent + "%", false);
            }

            @Override public void onDownloaded(File apk) {
                if (destroyed) return;
                pendingUpdateApk = apk;
                updateChecking = false;
                setUpdateStatus("Update downloaded. Installing…", th.accentGlow);
                setUpdateButton("Installing…", false);
                installPendingUpdate();
            }

            @Override public void onUpToDate(String currentVersion) {
                if (destroyed) return;
                updateChecking = false;
                setUpdateStatus("You're on the latest version" + (currentVersion == null || currentVersion.isEmpty() ? "" : " (" + currentVersion + ")") + ".", th.ok);
                setUpdateButton("Check for updates", true);
            }

            @Override public void onError(String message) {
                if (destroyed) return;
                updateChecking = false;
                setUpdateStatus(message == null ? "Couldn't check for updates. Try again." : message, th.warn);
                setUpdateButton("Check for updates", true);
            }
        });
    }

    private void installPendingUpdate() {
        File apk = pendingUpdateApk;
        if (apk == null || !apk.exists()) {
            pendingUpdateApk = null;
            setUpdateStatus("The downloaded update is no longer available. Check for updates again.", th.warn);
            setUpdateButton("Check for updates", true);
            return;
        }
        if (Updater.needsInstallPermission(act)) {
            setUpdateStatus("Allow “Install unknown apps” for Meeru, then come back to finish installing.", th.warn);
            setUpdateButton("Install update", true);
            launchInstallPermission();
            return;
        }
        pendingUpdateApk = null;
        try {
            Updater.install(act, apk);
            setUpdateStatus("Confirm the install in Android's prompt to finish updating Meeru.", th.textDim);
            setUpdateButton("Check for updates", true);
        } catch (SecurityException se) {
            pendingUpdateApk = apk;
            setUpdateStatus("Allow “Install unknown apps” for Meeru, then tap Install update.", th.warn);
            setUpdateButton("Install update", true);
        } catch (Throwable t) {
            setUpdateStatus("Couldn't start the installer. Tap Check for updates to try again.", th.warn);
            setUpdateButton("Check for updates", true);
        }
    }

    // ---------------------- Custom audio import ----------------------

    @Override public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == MainActivity.REQ_AUDIO && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            long dur = AudioRitual.mediaDurationMs(act, uri);
            if (dur > AudioRitual.MAX_CUSTOM_AUDIO_MS) {
                act.toast("That clip is " + Math.round(dur / 1000.0) + " s — choose audio of 20 seconds or less");
                return;
            }
            File out = new File(act.getFilesDir(), "custom_greeting.audio");
            try (InputStream in = act.getContentResolver().openInputStream(uri);
                 FileOutputStream fo = new FileOutputStream(out)) {
                if (in == null) throw new RuntimeException("Cannot open audio");
                byte[] buf = new byte[8192];
                int n, total = 0;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > 8 * 1024 * 1024) throw new RuntimeException("Audio file too large");
                    fo.write(buf, 0, n);
                }
            } catch (Exception e) {
                act.toast("Could not import that audio clip");
                return;
            }
            prefs.setCustomAudioUri("file://" + out.getAbsolutePath());
            String name = "";
            try {
                android.database.Cursor c = act.getContentResolver().query(uri, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null);
                if (c != null) { if (c.moveToFirst()) name = c.getString(0); c.close(); }
            } catch (Exception ignored) {}
            prefs.setCustomAudioName(name == null ? "" : name);
            prefs.setGreetingMode(2);
            render();
            act.toast("Custom greeting saved · " + (dur > 0 ? Math.round(dur / 1000.0) + " s" : "clip"));
        }
    }
}
