package com.carlauncher.home.screens;

import android.Manifest;
import android.content.ClipData;
import android.content.Intent;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.obd.ObdData;
import com.carlauncher.home.obd.ObdManager;
import com.carlauncher.home.services.GeoTracker;
import com.carlauncher.home.services.ResultCard;
import com.carlauncher.home.views.ArcGaugeView;

import java.io.File;
import java.util.Locale;

/**
 * Sport Mode (reference ref-4): back + SPORT header, SPEED | TIMER segmented switch, "SPEED FROM
 * YOUR CAR" source caption, twin blue arc gauges (0–240 km/h and 0–8 ×1000 RPM) and the timed run
 * panel (0–60 / 0–80 / 0–100, big seconds readout, best stats, GO AGAIN / RESULT). Speed comes from
 * OBD-II or GPS only — never simulated. Strictly for closed courses and track days.
 */
public class SportScreen extends Screen {
    private static final int[] TARGETS = {60, 80, 100};

    private ArcGaugeView speedGauge, rpmGauge;
    private LinearLayout timerPanel, speedPanel;
    private TextView elapsedTv, stateTv, sourceTv, newBestTv, actionBtnTv, resultBtnTv, topSpeedTv;
    private TextView speedViewSpeedTv, speedViewRpmTv, speedViewNoteTv;
    private final TextView[] tabTvs = new TextView[2];
    private LinearLayout actionBtn, resultBtn;
    private final LinearLayout[] targetChips = new LinearLayout[3];
    private final TextView[] targetTv = new TextView[3];
    private final TextView[] bestTvs = new TextView[3];
    private int target = 100;
    private boolean timerMode = true;
    private boolean running = false;
    private long startElapsed = 0L;
    private long lastElapsed = 0L;
    private float topSpeed = 0f;
    private boolean newBest = false;
    private File cardFile;
    private boolean cardBuilding = false;
    private String lastSource = "";

    public SportScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        LinearLayout root = baseRoot();
        root.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(buildHeader());
        root.addView(buildSegmentedRow());

        if (Ui.portrait) root.addView(buildPortraitBody(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        else root.addView(buildLandscapeBody(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        root.addView(buildDisclaimer());

        setCenterMode(true);

        handler.postDelayed(() -> {
            if (destroyed) return;
            if (!GeoTracker.hasPermission(act)) {
                act.requestPerms(() -> {
                    GeoTracker.get(act).start();
                    updateSource();
                }, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION);
            } else {
                GeoTracker.get(act).start();
            }
            updateSource();
        }, 350);

        handler.post(tickFast);
        return root;
    }

    // ---------------------- Header / segmented controls ----------------------

    private View buildHeader() {
        LinearLayout row = Ui.row(act);
        row.setPadding(Ui.u(20f), Ui.u(12f), Ui.u(20f), Ui.u(4f));
        LinearLayout back = Ui.row(act);
        back.setGravity(Gravity.CENTER);
        back.setClickable(true);
        back.setFocusable(true);
        back.setBackground(Ui.ripple(Ui.roundStroke(th.card, 12f, th.cardStroke, 1f), th.accentAlpha(60)));
        back.setPadding(Ui.u(9f), Ui.u(9f), Ui.u(9f), Ui.u(9f));
        back.addView(Ui.icon(act, R.drawable.ic_chevron_left, th.text, 20f));
        back.setOnClickListener(v -> act.goHome());
        row.addView(back);
        row.addView(Ui.vSpace(act, 12f));

        TextView title = Ui.title(act, "SPORT", 24f, th.text);
        title.setSingleLine(true);
        title.setLetterSpacing(0.16f);
        row.addView(title);
        row.addView(Ui.spacer(act));

        LinearLayout cap = Ui.col(act);
        cap.setGravity(Gravity.END);
        TextView capT = Ui.medium(act, "SPEED FROM YOUR CAR", 9.5f, th.textDim);
        capT.setLetterSpacing(0.14f);
        capT.setGravity(Gravity.END);
        cap.addView(capT);
        sourceTv = Ui.medium(act, "Checking speed…", 11.5f, th.textDim);
        sourceTv.setGravity(Gravity.END);
        sourceTv.setSingleLine(true);
        cap.addView(sourceTv);
        row.addView(cap);
        return row;
    }

    private View buildSegmentedRow() {
        LinearLayout outer = Ui.row(act);
        outer.setGravity(Gravity.CENTER);
        outer.setPadding(0, Ui.u(2f), 0, Ui.u(6f));
        LinearLayout seg = Ui.row(act);
        seg.setBackground(Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f));
        seg.setPadding(Ui.u(4f), Ui.u(4f), Ui.u(4f), Ui.u(4f));
        String[] labels = {"SPEED", "TIMER"};
        for (int i = 0; i < 2; i++) {
            final boolean timer = i == 1;
            TextView t = Ui.medium(act, labels[i], 11.5f, th.textDim);
            t.setLetterSpacing(0.12f);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(Ui.u(16f), Ui.u(6f), Ui.u(16f), Ui.u(6f));
            t.setClickable(true);
            t.setFocusable(true);
            t.setOnClickListener(v -> setCenterMode(timer));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            seg.addView(t, lp);
            tabTvs[i] = t;
        }
        outer.addView(seg, new LinearLayout.LayoutParams(Ui.u(220f), ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    private void setCenterMode(boolean timer) {
        timerMode = timer;
        if (timerPanel != null) timerPanel.setVisibility(timer ? View.VISIBLE : View.GONE);
        if (speedPanel != null) speedPanel.setVisibility(timer ? View.GONE : View.VISIBLE);
        for (int i = 0; i < 2; i++) {
            if (tabTvs[i] == null) continue;
            boolean sel = (i == 1) == timer;
            tabTvs[i].setTextColor(sel ? Ui.contrastText(th.accent) : th.textDim);
            tabTvs[i].setTypeface(sel ? Ui.TF_BOLD : Ui.TF_MED);
            tabTvs[i].setBackground(sel ? Ui.round(th.accent, 999f) : Ui.round(0x00000000, 999f));
        }
    }

    private ArcGaugeView buildGauge(boolean speed) {
        ArcGaugeView g = new ArcGaugeView(act);
        if (speed) g.configure(0f, 240f, 1f, 40f, 2, 0, "KM/H", "SPEED");
        else g.configure(0f, 8f, 1000f, 1f, 2, 0, "RPM", "×1000");
        g.snap(null);
        return g;
    }

    // ---------------------- Layouts ----------------------

    private View buildLandscapeBody() {
        LinearLayout body = Ui.row(act);
        body.setGravity(Gravity.CENTER);
        body.setPadding(Ui.u(14f), 0, Ui.u(14f), Ui.u(2f));

        speedGauge = buildGauge(true);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        body.addView(speedGauge, glp);

        LinearLayout center = Ui.col(act);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.86f);
        clp.leftMargin = Ui.u(4f);
        clp.rightMargin = Ui.u(4f);
        timerPanel = buildTimerPanel();
        speedPanel = buildSpeedPanel();
        center.addView(timerPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        center.addView(speedPanel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body.addView(center, clp);

        rpmGauge = buildGauge(false);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        body.addView(rpmGauge, rlp);
        return body;
    }

    private View buildPortraitBody() {
        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.u(14f), Ui.u(2f), Ui.u(14f), Ui.u(8f));

        LinearLayout gauges = Ui.row(act);
        gauges.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(176f)));
        speedGauge = buildGauge(true);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        glp.rightMargin = Ui.u(4f);
        gauges.addView(speedGauge, glp);
        rpmGauge = buildGauge(false);
        gauges.addView(rpmGauge, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        col.addView(gauges);
        col.addView(space(8f));

        timerPanel = buildTimerPanel();
        speedPanel = buildSpeedPanel();
        col.addView(timerPanel, matchWrap());
        col.addView(speedPanel, matchWrap());
        scroll.addView(col);
        return scroll;
    }

    private LinearLayout buildTimerPanel() {
        LinearLayout panel = Ui.col(act);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(Ui.roundStroke(th.card, 22f, th.cardStroke, 1f));
        panel.setPadding(Ui.u(14f), Ui.u(10f), Ui.u(14f), Ui.u(12f));

        // Target selector: 0–60 | 0–80 | 0–100
        LinearLayout targets = Ui.row(act);
        targets.setLayoutParams(matchWrap());
        targets.setBackground(Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f));
        targets.setPadding(Ui.u(4f), Ui.u(4f), Ui.u(4f), Ui.u(4f));
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout chip = Ui.row(act);
            chip.setGravity(Gravity.CENTER);
            chip.setClickable(true);
            chip.setFocusable(true);
            int ph = Ui.u(8f), pv = Ui.u(6f);
            chip.setPadding(ph, pv, ph, pv);
            TextView t = Ui.medium(act, "0–" + TARGETS[i], 13f, th.textDim);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            chip.addView(t);
            chip.setOnClickListener(v -> {
                if (running) { act.toast("Cancel the current run first"); return; }
                target = TARGETS[idx];
                refreshTargets();
                refreshTimerUi();
                refreshBest();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.rightMargin = Ui.u(2f);
            targets.addView(chip, lp);
            targetChips[i] = chip;
            targetTv[i] = t;
        }
        panel.addView(targets);

        // Big timer
        elapsedTv = Ui.title(act, "0.00", 62f, th.textFaint);
        elapsedTv.setGravity(Gravity.CENTER);
        elapsedTv.setIncludeFontPadding(false);
        Ui.fitWidth(elapsedTv, 62f, 38f, Ui.portrait ? 0.52f : 0.24f);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = Ui.u(6f);
        elp.gravity = Gravity.CENTER_HORIZONTAL;
        panel.addView(elapsedTv, elp);
        TextView unit = Ui.medium(act, "SECONDS", 10.5f, th.textDim);
        unit.setLetterSpacing(0.24f);
        unit.setGravity(Gravity.CENTER);
        panel.addView(unit);

        newBestTv = Ui.medium(act, "", 12f, th.ok);
        newBestTv.setGravity(Gravity.CENTER);
        newBestTv.setSingleLine(true);
        Ui.fitWidth(newBestTv, 12f, 8.5f, Ui.portrait ? 0.56f : 0.30f);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.u(4f);
        nlp.gravity = Gravity.CENTER_HORIZONTAL;
        panel.addView(newBestTv, nlp);

        stateTv = Ui.body(act, "Come to a stop, then tap Start. The clock starts the moment you launch.", 11f, th.textDim);
        stateTv.setGravity(Gravity.CENTER);
        stateTv.setMaxLines(2);
        stateTv.setLayoutParams(matchWrap());
        panel.addView(stateTv);

        View flex = new View(act);
        flex.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        panel.addView(flex);

        // Three stats: 0–60, 0–80, BEST (for selected target)
        LinearLayout bests = Ui.row(act);
        bests.setLayoutParams(matchWrap());
        String[] statLabels = {"0–60", "0–80", "BEST"};
        for (int i = 0; i < 3; i++) {
            LinearLayout box = Ui.col(act);
            box.setGravity(Gravity.CENTER);
            box.setBackground(Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f));
            box.setPadding(Ui.u(6f), Ui.u(6f), Ui.u(6f), Ui.u(6f));
            TextView l = Ui.medium(act, statLabels[i], 9.5f, th.textDim);
            l.setLetterSpacing(0.10f);
            l.setGravity(Gravity.CENTER);
            box.addView(l);
            TextView v = Ui.title(act, "—", 17f, th.text);
            v.setGravity(Gravity.CENTER);
            v.setSingleLine(true);
            box.addView(v);
            bestTvs[i] = v;
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.rightMargin = Ui.u(6f);
            bests.addView(box, lp);
        }
        panel.addView(bests);

        topSpeedTv = Ui.body(act, "Top speed this run: —", 10.5f, th.textDim);
        topSpeedTv.setGravity(Gravity.CENTER);
        topSpeedTv.setSingleLine(true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.u(5f);
        panel.addView(topSpeedTv, tlp);

        // GO AGAIN / RESULT buttons
        LinearLayout btns = Ui.row(act);
        btns.setLayoutParams(matchWrap());
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = Ui.u(7f);

        actionBtn = Ui.row(act);
        actionBtn.setGravity(Gravity.CENTER);
        actionBtn.setClickable(true);
        actionBtn.setFocusable(true);
        actionBtn.setBackground(Ui.ripple(Ui.round(th.accent, 15f), th.accentAlpha(80)));
        actionBtn.setPadding(Ui.u(12f), Ui.u(11f), Ui.u(12f), Ui.u(11f));
        actionBtn.addView(Ui.icon(act, R.drawable.ic_sport, Ui.contrastText(th.accent), 17f));
        actionBtn.addView(Ui.vSpace(act, 7f));
        actionBtnTv = Ui.title(act, "START", 15f, Ui.contrastText(th.accent));
        actionBtnTv.setLetterSpacing(0.08f);
        actionBtnTv.setSingleLine(true);
        actionBtn.addView(actionBtnTv);
        actionBtn.setOnClickListener(v -> { if (running) cancelRun(); else startRun(); });
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        ablp.rightMargin = Ui.u(8f);
        btns.addView(actionBtn, ablp);

        resultBtn = Ui.row(act);
        resultBtn.setGravity(Gravity.CENTER);
        resultBtn.setClickable(true);
        resultBtn.setFocusable(true);
        resultBtn.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 15f, th.cardStroke, 1f), th.accentAlpha(60)));
        resultBtn.setPadding(Ui.u(12f), Ui.u(11f), Ui.u(12f), Ui.u(11f));
        resultBtn.addView(Ui.icon(act, R.drawable.ic_share, th.text, 16f));
        resultBtn.addView(Ui.vSpace(act, 7f));
        resultBtnTv = Ui.title(act, "RESULT", 15f, th.text);
        resultBtnTv.setLetterSpacing(0.08f);
        resultBtnTv.setSingleLine(true);
        resultBtn.addView(resultBtnTv);
        resultBtn.setOnClickListener(v -> shareCard());
        btns.addView(resultBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        panel.addView(btns, blp);

        refreshTargets();
        refreshBest();
        refreshTimerUi();
        return panel;
    }

    private LinearLayout buildSpeedPanel() {
        LinearLayout panel = Ui.col(act);
        panel.setGravity(Gravity.CENTER_HORIZONTAL);
        panel.setBackground(Ui.roundStroke(th.card, 22f, th.cardStroke, 1f));
        panel.setPadding(Ui.u(16f), Ui.u(14f), Ui.u(16f), Ui.u(14f));

        TextView cap = Ui.medium(act, "LIVE SPEED", 10.5f, th.accentGlow);
        cap.setLetterSpacing(0.22f);
        cap.setGravity(Gravity.CENTER);
        panel.addView(cap);

        View flexTop = new View(act);
        flexTop.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        panel.addView(flexTop);

        speedViewSpeedTv = Ui.title(act, "—", 58f, th.textFaint);
        speedViewSpeedTv.setGravity(Gravity.CENTER);
        speedViewSpeedTv.setIncludeFontPadding(false);
        Ui.fitWidth(speedViewSpeedTv, 58f, 34f, Ui.portrait ? 0.46f : 0.22f);
        panel.addView(speedViewSpeedTv);
        TextView kmh = Ui.medium(act, "KM/H", 11f, th.textDim);
        kmh.setLetterSpacing(0.24f);
        panel.addView(kmh);

        View flexMid = new View(act);
        flexMid.setLayoutParams(new LinearLayout.LayoutParams(1, 0, 1f));
        panel.addView(flexMid);

        speedViewRpmTv = Ui.medium(act, "RPM — · ×1000", 14f, th.text);
        speedViewRpmTv.setGravity(Gravity.CENTER);
        panel.addView(speedViewRpmTv);
        speedViewNoteTv = Ui.body(act, "Speed and RPM come from your OBD-II adapter or GPS — never simulated. Plug in an adapter or wait for a GPS fix.", 11f, th.textDim);
        speedViewNoteTv.setGravity(Gravity.CENTER);
        speedViewNoteTv.setMaxLines(3);
        speedViewNoteTv.setLayoutParams(matchWrap());
        panel.addView(speedViewNoteTv);
        return panel;
    }

    private View buildDisclaimer() {
        LinearLayout box = Ui.row(act);
        box.setGravity(Gravity.CENTER);
        box.setPadding(Ui.u(16f), Ui.u(4f), Ui.u(16f), Ui.u(9f));
        TextView tv = Ui.body(act, "Timer for a track or closed road only. Keep your eyes on the road.", 11f, th.textDim);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        Ui.fitWidth(tv, 11f, 8f, 0.92f);
        box.addView(tv);
        return box;
    }

    // ---------------------- State / UI ----------------------

    private void refreshTargets() {
        for (int i = 0; i < 3; i++) {
            boolean sel = TARGETS[i] == target;
            targetChips[i].setBackground(sel ? Ui.round(th.accent, 999f) : Ui.round(0x00000000, 999f));
            targetTv[i].setTextColor(sel ? Ui.contrastText(th.accent) : th.textDim);
            targetTv[i].setTypeface(sel ? Ui.TF_BOLD : Ui.TF_MED);
        }
    }

    private void refreshBest() {
        long b60 = prefs.best(60), b80 = prefs.best(80), bSel = prefs.best(target);
        long[] vals = {b60, b80, bSel};
        for (int i = 0; i < 3; i++) {
            long b = vals[i];
            bestTvs[i].setText(b > 0 ? ResultCard.formatTimeShort(b) : "—");
            bestTvs[i].setTextColor(b > 0 ? th.text : th.textFaint);
        }
    }

    private void refreshTimerUi() {
        if (elapsedTv == null) return;
        if (running) {
            elapsedTv.setText(String.format(Locale.US, "%.2f", (SystemClock.elapsedRealtime() - startElapsed) / 1000.0));
            elapsedTv.setTextColor(th.text);
            actionBtnTv.setText("CANCEL");
            stateTv.setText("Timing 0–" + target + " km/h… keep it on the track.");
            stateTv.setTextColor(th.textDim);
        } else {
            elapsedTv.setText(lastElapsed > 0 ? String.format(Locale.US, "%.2f", lastElapsed / 1000.0) : "0.00");
            elapsedTv.setTextColor(lastElapsed > 0 ? th.text : th.textFaint);
            actionBtnTv.setText(lastElapsed > 0 ? "GO AGAIN" : "START RUN");
        }
        Ui.fitText(elapsedTv, 62f, 36f, Ui.screenW * (Ui.portrait ? 0.5f : 0.24f));
    }

    private void startRun() {
        Float sp = currentSpeed();
        if (sp == null) {
            act.toast("No speed signal yet — wait for a GPS fix or connect an OBD-II adapter");
            updateSource();
            return;
        }
        if (sp > 25f) {
            act.toast("Slow to a stop before starting a timed run");
            return;
        }
        running = true;
        newBest = false;
        cardFile = null;
        cardBuilding = false;
        topSpeed = 0f;
        lastElapsed = 0L;
        startElapsed = SystemClock.elapsedRealtime();
        newBestTv.setText("");
        resultBtnTv.setText("RESULT");
        stateTv.setText("Timing 0–" + target + " km/h… keep it on the track.");
        stateTv.setTextColor(th.textDim);
        refreshTimerUi();
    }

    /** Speed from OBD if available, else GPS. Null when no source is reporting. */
    private Float currentSpeed() {
        ObdData d = ObdManager.get(act).latest();
        if (d.connected && d.speed != null) return d.speed;
        GeoTracker geo = GeoTracker.get(act);
        if (geo.hasSpeed()) return geo.speedKmh();
        return null;
    }

    private void cancelRun() {
        running = false;
        lastElapsed = 0L;
        stateTv.setText("Run cancelled. Come to a stop and tap again.");
        stateTv.setTextColor(th.textDim);
        refreshTimerUi();
    }

    private void finishRun() {
        running = false;
        lastElapsed = Math.max(0L, SystemClock.elapsedRealtime() - startElapsed);
        long prevBest = prefs.best(target);
        if (prevBest <= 0 || lastElapsed < prevBest) {
            prefs.setBest(target, lastElapsed);
            newBest = true;
            newBestTv.setText("New best · 0–" + target + " in " + ResultCard.formatTime(lastElapsed));
            newBestTv.setTextColor(th.ok);
        } else {
            newBest = false;
            newBestTv.setText("Best stays " + ResultCard.formatTime(prevBest));
            newBestTv.setTextColor(th.textDim);
        }
        stateTv.setText("Run complete on your closed course. Tap GO AGAIN after slowing down, or RESULT to share the card.");
        stateTv.setTextColor(th.textDim);
        refreshBest();
        refreshTimerUi();
        buildCardAsync();
    }

    private void buildCardAsync() {
        if (cardBuilding) return;
        final long runMs = lastElapsed;
        final int tgt = target;
        final long bestMs = prefs.best(target);
        final boolean nb = newBest;
        final float topSp = topSpeed;
        final String carName = carDisplayName();
        final com.carlauncher.home.core.Vehicle car = currentVehicle();
        cardBuilding = true;
        resultBtnTv.setText("BUILDING…");
        new Thread(() -> {
            final File f = ResultCard.render(act, th, car, carName, tgt, runMs, bestMs, nb, topSp);
            handler.post(() -> {
                cardBuilding = false;
                if (destroyed) return;
                if (f != null) {
                    cardFile = f;
                    resultBtnTv.setText("RESULT");
                } else {
                    cardFile = null;
                    resultBtnTv.setText("CARD FAILED");
                }
            });
        }, "meeru-card").start();
    }

    private void shareCard() {
        if (cardFile == null || !cardFile.exists()) {
            if (cardBuilding) { act.toast("Result card is still rendering…"); return; }
            if (lastElapsed > 0) { buildCardAsync(); return; }
            act.toast("Complete a timed run first");
            return;
        }
        try {
            Intent share = ResultCard.shareIntent(cardFile, "Meeru Sport Mode · 0–" + target + " km/h",
                    "0–" + target + " km/h in " + ResultCard.formatTime(lastElapsed) + " · " + carDisplayName() + " · timed on a closed course with Meeru");
            android.net.Uri uri = android.net.Uri.parse("content://" + com.carlauncher.home.services.ShareProvider.AUTHORITY + "/" + cardFile.getName());
            share.setClipData(ClipData.newUri(act.getContentResolver(), "Meeru result card", uri));
            act.startActivity(Intent.createChooser(share, "Share result card"));
        } catch (Exception e) {
            act.toast("No app available to share the card");
        }
    }

    private void updateSource() {
        if (sourceTv == null) return;
        String src = updateSourceString();
        String text;
        switch (src) {
            case "obd": text = "OBD-II · live"; break;
            case "gps": text = "GPS · live"; break;
            case "perm": text = "Location permission needed"; break;
            default: text = "Waiting for GPS / OBD"; break;
        }
        sourceTv.setText(text);
        sourceTv.setTextColor(src.equals("obd") || src.equals("gps") ? th.ok : th.warn);
    }

    // ---------------------- Fast ticker ----------------------

    private final Runnable tickFast = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            Float sp = currentSpeed();
            GeoTracker geo = GeoTracker.get(act);
            if (speedGauge != null) speedGauge.setValue(sp);
            ObdData d = ObdManager.get(act).latest();
            Float rpm = d.connected ? d.rpm : null;
            if (rpmGauge != null) rpmGauge.setValue(rpm);

            if (speedViewSpeedTv != null) {
                String sv = sp == null ? "—" : String.valueOf(Math.round(sp));
                speedViewSpeedTv.setText(sv);
                speedViewSpeedTv.setTextColor(sp == null ? th.textFaint : th.text);
                Ui.fitText(speedViewSpeedTv, 58f, 30f, Ui.screenW * (Ui.portrait ? 0.42f : 0.20f));
            }
            if (speedViewRpmTv != null) {
                speedViewRpmTv.setText(rpm == null ? "RPM — · ×1000" : "RPM " + Math.round(rpm) + " · ×1000");
            }

            if (sp != null && sp > topSpeed && running) topSpeed = sp;

            String src = updateSourceString();
            if (!src.equals(lastSource)) { lastSource = src; updateSource(); }

            if (running) {
                if (sp != null && sp >= target) {
                    finishRun();
                } else {
                    refreshTimerUi();
                }
            }
            if (topSpeedTv != null) {
                topSpeedTv.setText(lastElapsed > 0
                        ? "Top speed: " + Math.round(topSpeed) + " km/h  ·  0–" + target + " in " + ResultCard.formatTime(lastElapsed)
                        : "Top speed this run: —");
            }
            handler.postDelayed(this, running ? 40 : 250);
        }
    };

    private String updateSourceString() {
        ObdData d = ObdManager.get(act).latest();
        if (d.connected && d.speed != null) return "obd";
        if (GeoTracker.get(act).hasSpeed()) return "gps";
        if (!GeoTracker.hasPermission(act)) return "perm";
        return "wait";
    }

    @Override public void onPermissionsResult() {
        GeoTracker.get(act).start();
        updateSource();
    }
}
