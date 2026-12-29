package com.carlauncher.home.screens;

import android.Manifest;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.services.AutoBridge;
import com.carlauncher.home.views.BadgeView;
import com.carlauncher.home.views.StudioCarView;

import java.util.List;

/**
 * 8-step first-run wizard: welcome → theme → car → paint & plate → greeting → OBD → Android Auto
 * bridge → permissions & finish. Works in landscape, ultrawide and portrait; the step survives
 * theme changes through sResumeStep.
 */
public class OnboardingScreen extends Screen {
    private static final int STEPS = 8;
    private static final String[] TITLES = {
            "Welcome to Meeru", "Pick your theme", "Choose your car", "Paint, rims & plate",
            "Welcome & goodbye", "Live OBD-II (optional)", "Android Auto", "Permissions & finish"
    };
    private static final String[] KICKERS = {
            "STEP 1 OF 8 · HELLO", "STEP 2 OF 8 · MOOD", "STEP 3 OF 8 · GARAGE", "STEP 4 OF 8 · DETAILS",
            "STEP 5 OF 8 · RITUALS", "STEP 6 OF 8 · TELEMETRY", "STEP 7 OF 8 · CONNECTIVITY", "STEP 8 OF 8 · READY"
    };

    /** Survives a theme-triggered rebuild so the wizard stays on the same step. */
    private static int sResumeStep = -1;

    private int step = 0;
    private LinearLayout content, dotsRow, themeRow, paintRow, rimRow, provRow, greetingRow, bridgeRow, carRow;
    private TextView titleTv, kickerTv, nextTv, backTv, carNameTv;
    private StudioCarView preview;
    private BadgeView badge;
    private LinearLayout nextBtn, backBtn;
    private boolean built = false;

    public OnboardingScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        step = (sResumeStep >= 0 && sResumeStep < STEPS) ? sResumeStep : 0;
        sResumeStep = -1;

        LinearLayout root = baseRoot();
        root.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.setPadding(Ui.u(20f), Ui.u(14f), Ui.u(20f), Ui.u(12f));

        // Top: brand + step dots
        LinearLayout top = Ui.row(act);
        top.setLayoutParams(matchWrap());
        TextView brand = Ui.medium(act, "M E E R U", 13f, th.accentGlow);
        brand.setLetterSpacing(0.3f);
        top.addView(brand);
        top.addView(hSpace(12f));
        kickerTv = Ui.medium(act, KICKERS[step], 10.5f, th.textDim);
        kickerTv.setLetterSpacing(0.14f);
        top.addView(kickerTv);
        top.addView(Ui.spacer(act));
        if (step < STEPS - 1) {
            TextView skip = Ui.medium(act, "Skip setup", 12.5f, th.textDim);
            skip.setPadding(Ui.u(12f), Ui.u(6f), Ui.u(12f), Ui.u(6f));
            skip.setBackground(Ui.ripple(Ui.roundStroke(th.card, 999f, th.cardStroke, 1f), th.accentAlpha(50)));
            skip.setOnClickListener(v -> finish());
            top.addView(skip);
        }
        root.addView(top);
        root.addView(space(8f));

        dotsRow = Ui.row(act);
        dotsRow.setLayoutParams(matchWrap());
        root.addView(dotsRow);
        root.addView(space(8f));

        // Scrollable content card
        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scroll.setLayoutParams(slp);

        content = Ui.col(act);
        content.setBackground(Ui.roundStroke(th.card, 24f, th.cardStroke, 1f));
        content.setPadding(Ui.u(22f), Ui.u(16f), Ui.u(22f), Ui.u(16f));
        titleTv = Ui.title(act, TITLES[step], 30f, th.text);
        content.addView(titleTv);
        content.addView(space(10f));
        scroll.addView(content);
        root.addView(scroll);

        root.addView(space(10f));

        // Footer: back / next
        LinearLayout foot = Ui.row(act);
        foot.setLayoutParams(matchWrap());
        backBtn = button("Back", R.drawable.ic_chevron_left, false, v -> go(-1));
        foot.addView(backBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.4f));
        foot.addView(hSpace(10f));
        nextBtn = Ui.row(act);
        nextBtn.setGravity(Gravity.CENTER);
        nextBtn.setClickable(true);
        nextBtn.setFocusable(true);
        nextBtn.setBackground(Ui.ripple(Ui.round(th.accent, 15f), th.accentAlpha(80)));
        nextBtn.setPadding(Ui.u(16f), Ui.u(12f), Ui.u(16f), Ui.u(12f));
        nextBtn.addView(Ui.icon(act, R.drawable.ic_chevron_right, Ui.contrastText(th.accent), 19f));
        nextBtn.addView(hSpace(8f));
        nextTv = Ui.title(act, "continue", 16f, Ui.contrastText(th.accent));
        nextTv.setLetterSpacing(0.06f);
        nextBtn.addView(nextTv);
        nextBtn.setOnClickListener(v -> {
            if (step >= STEPS - 1) finish();
            else go(1);
        });
        foot.addView(nextBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(foot);

        built = true;
        renderStep();
        return root;
    }

    private void go(int delta) {
        int ns = Math.max(0, Math.min(STEPS - 1, step + delta));
        if (ns == step) return;
        step = ns;
        renderStep();
    }

    private void finish() {
        prefs.setOnboarded(true);
        sResumeStep = -1;
        act.open("home");
        if (prefs.welcomeEnabled()) act.showWelcome(true);
    }

    // ---------------------- Step rendering ----------------------

    private void renderStep() {
        if (!built) return;
        kickerTv.setText(KICKERS[step]);
        titleTv.setText(TITLES[step]);
        backBtn.setVisibility(step == 0 ? View.INVISIBLE : View.VISIBLE);
        nextTv.setText(step >= STEPS - 1 ? "ENTER MEERU" : "CONTINUE");

        // dots
        dotsRow.removeAllViews();
        for (int i = 0; i < STEPS; i++) {
            View d = new View(act);
            int w = i == step ? Ui.u(26f) : Ui.u(8f);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(w, Ui.u(6f));
            dlp.rightMargin = Ui.u(5f);
            d.setLayoutParams(dlp);
            d.setBackground(Ui.round(i == step ? th.accent : (i < step ? th.accentAlpha(110) : th.cardStroke), 999f));
            dotsRow.addView(d);
        }

        content.removeAllViews();
        content.addView(titleTv);
        content.addView(space(10f));
        switch (step) {
            case 0: stepWelcome(); break;
            case 1: stepTheme(); break;
            case 2: stepCar(); break;
            case 3: stepPaint(); break;
            case 4: stepGreeting(); break;
            case 5: stepObd(); break;
            case 6: stepBridge(); break;
            default: stepFinish(); break;
        }
    }

    private void stepWelcome() {
        LinearLayout hero = Ui.row(act);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setLayoutParams(matchWrap());
        badge = new BadgeView(act);
        badge.setTheme(th);
        badge.setLevel(1f);
        badge.startIdlePulse();
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.u(104f), Ui.u(104f));
        blp.rightMargin = Ui.u(18f);
        hero.addView(badge, blp);
        LinearLayout col = Ui.col(act);
        TextView h = Ui.title(act, "Your car. Your city.\nYour drive.", 27f, th.text);
        col.addView(h);
        col.addView(space(6f));
        TextView p = Ui.body(act, "Meeru is a dark, studio-lit launcher made for Pakistani roads — with 31 local cars, live diagnostics, rituals that greet you and a visualizer that moves with your music.", 13.5f, th.textDim);
        p.setLineSpacing(Ui.uf(3f), 1.0f);
        col.addView(p);
        hero.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(hero);

        content.addView(space(14f));
        LinearLayout grid = Ui.row(act);
        grid.setLayoutParams(matchWrap());
        String[][] feats = {
                {"Studio Garage", "31 Pakistani vehicles, repaints & custom photos"},
                {"Live OBD-II", "RPM, coolant, voltage, fuel, codes — real data only"},
                {"Sport Mode", "Timed 0–60 / 0–80 / 0–100 runs, shareable cards"}
        };
        int[] icons = {R.drawable.ic_car, R.drawable.ic_diag, R.drawable.ic_sport};
        for (int i = 0; i < feats.length; i++) {
            LinearLayout box = Ui.col(act);
            box.setBackground(Ui.roundStroke(th.card2, 14f, th.cardStroke, 1f));
            box.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(10f));
            box.addView(Ui.icon(act, icons[i], th.accent, 20f));
            box.addView(space(6f));
            box.addView(Ui.medium(act, feats[i][0], 14f, th.text));
            box.addView(space(2f));
            TextView d = Ui.body(act, feats[i][1], 11.5f, th.textDim);
            d.setMaxLines(3);
            box.addView(d);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i < 2) lp.rightMargin = Ui.u(8f);
            grid.addView(box, lp);
        }
        content.addView(grid);
        content.addView(space(12f));
        TextView freeNote = Ui.body(act, "Free · offline-first · no account needed", 12f, th.textDim);
        content.addView(freeNote);
    }

    private void stepTheme() {
        content.addView(Ui.body(act, "Seven hand-tuned themes. Each has a dark night palette and a light day palette that can follow sunset in your city or your headlights.", 13f, th.textDim), matchWrap());
        content.addView(space(12f));
        themeRow = new LinearLayout(act);
        themeRow.setOrientation(LinearLayout.VERTICAL);
        content.addView(themeRow, matchWrap());
        rebuildThemeGrid();
        content.addView(space(12f));
        Preview(Theme.of(prefs.theme(), th.night));
        TextView hint = Ui.body(act, "Tap a theme to preview it instantly. You can switch anytime in Settings → Appearance.", 11.5f, th.textDim);
        content.addView(hint, matchWrap());
    }

    private void rebuildThemeGrid() {
        themeRow.removeAllViews();
        for (int r = 0; r < 4; r++) {
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            row.setGravity(Gravity.TOP);
            for (int c = 0; c < 2; c++) {
                int idx = r * 2 + c;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(Ui.u(4f), Ui.u(4f), Ui.u(4f), Ui.u(4f));
                if (idx >= Theme.NAMES.length) { row.addView(new View(act), lp); continue; }
                final int ti = idx;
                Theme sample = Theme.of(idx, th.night);
                boolean sel = prefs.theme() == idx;
                LinearLayout cell = Ui.col(act);
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(10f));
                cell.setBackground(sel ? Ui.roundStroke(sample.accentAlpha(34), 15f, sample.accent, 1.8f) : Ui.ripple(Ui.roundStroke(th.card2, 15f, th.cardStroke, 1f), th.accentAlpha(50)));
                LinearLayout head = Ui.row(act);
                View dot = new View(act);
                dot.setBackground(Ui.round(sample.accent, 999f));
                head.addView(dot, new LinearLayout.LayoutParams(Ui.u(16f), Ui.u(16f)));
                head.addView(hSpace(9f));
                TextView n = Ui.title(act, Theme.NAMES[idx], 17f, th.text);
                head.addView(n);
                head.addView(Ui.spacer(act));
                if (sel) head.addView(Ui.icon(act, R.drawable.ic_check, sample.accent, 16f));
                cell.addView(head);
                cell.addView(space(3f));
                TextView tag = Ui.body(act, Theme.TAGLINES[idx], 11.5f, th.textDim);
                tag.setSingleLine(true);
                tag.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(tag);
                // Swatch strip
                LinearLayout sw = Ui.row(act);
                sw.setLayoutParams(matchWrap());
                int[] cols = {sample.accent, sample.accentGlow, sample.bg0, sample.card2, sample.textDim};
                for (int s = 0; s < cols.length; s++) {
                    View v = new View(act);
                    LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(0, Ui.u(5f), 1f);
                    if (s < cols.length - 1) vlp.rightMargin = Ui.u(3f);
                    v.setLayoutParams(vlp);
                    v.setBackground(Ui.round(cols[s], 999f));
                    sw.addView(v);
                }
                cell.addView(space(8f));
                cell.addView(sw);
                cell.setOnClickListener(v -> {
                    prefs.setTheme(ti);
                    sResumeStep = step;
                    act.forceRebuild();
                });
                row.addView(cell, lp);
            }
            themeRow.addView(row);
        }
    }

    private void Preview(Theme sample) {
        LinearLayout box = Ui.row(act);
        box.setBackground(Ui.roundStroke(sample.bg1, 15f, sample.accentAlpha(120), 1.2f));
        box.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(10f));
        box.setLayoutParams(matchWrap());
        box.addView(Ui.icon(act, R.drawable.ic_speed, sample.accent, 22f));
        box.addView(Ui.vSpace(act, 10f));
        LinearLayout col = Ui.col(act);
        col.addView(Ui.medium(act, sample.name + (sample.night ? " · night" : " · day") + " preview", 12.5f, sample.text));
        col.addView(Ui.body(act, "Cards, text and glow respond to the selected theme", 11f, sample.textDim));
        box.addView(col);
        content.addView(box);
    }

    private void stepCar() {
        content.addView(Ui.body(act, "Pick the car that greets you every time you start the engine. Thirty-one studio-lit Pakistani favourites — hatchbacks, sedans, SUVs, 4x4s and cult classics.", 13f, th.textDim), matchWrap());
        content.addView(space(10f));

        // Stage
        FrameLayout stage = new FrameLayout(act);
        stage.setBackground(Ui.roundStroke(th.card2, 18f, th.cardStroke, 1f));
        stage.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(Ui.portrait ? 170f : 200f)));
        preview = new StudioCarView(act);
        preview.setTheme(th);
        preview.setClickable(true);
        preview.setOnClickListener(v -> preview.playReveal());
        stage.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        carNameTv = Ui.title(act, "", 20f, 0xFFFFFFFF);
        carNameTv.setShadowLayer(6f, 0f, 1f, 0xCC000000);
        FrameLayout.LayoutParams nlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.gravity = Gravity.BOTTOM | Gravity.START;
        nlp.leftMargin = Ui.u(14f);
        nlp.bottomMargin = Ui.u(10f);
        stage.addView(carNameTv, nlp);
        content.addView(stage);
        content.addView(space(10f));

        carRow = new LinearLayout(act);
        carRow.setOrientation(LinearLayout.VERTICAL);
        content.addView(carRow, matchWrap());
        rebuildCarGrid();
        refreshCarPreview();
    }

    private void rebuildCarGrid() {
        carRow.removeAllViews();
        List<Vehicle> all = VehicleLibrary.all();
        int cols = Ui.portrait ? 2 : 3;
        for (int r = 0; r * cols < all.size(); r++) {
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            row.setGravity(Gravity.TOP);
            for (int c = 0; c < cols; c++) {
                int idx = r * cols + c;
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(Ui.u(3f), Ui.u(3f), Ui.u(3f), Ui.u(3f));
                if (idx >= all.size()) { row.addView(new View(act), lp); continue; }
                final Vehicle v = all.get(idx);
                boolean sel = prefs.customPhotoUri().isEmpty() && v.id.equals(prefs.vehicleId());
                LinearLayout cell = Ui.col(act);
                cell.setClickable(true);
                cell.setFocusable(true);
                cell.setPadding(Ui.u(10f), Ui.u(8f), Ui.u(10f), Ui.u(8f));
                cell.setBackground(sel ? Ui.roundStroke(th.accentAlpha(36), 13f, th.accent, 1.6f) : Ui.ripple(Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f), th.accentAlpha(50)));
                View swatch = new View(act);
                swatch.setBackground(Ui.round(v.defaultColor, 999f));
                cell.addView(swatch, new LinearLayout.LayoutParams(Ui.u(18f), Ui.u(4f)));
                cell.addView(space(5f));
                TextView n = Ui.medium(act, v.name, 13f, sel ? th.accent : th.text);
                n.setSingleLine(true);
                n.setEllipsize(android.text.TextUtils.TruncateAt.END);
                cell.addView(n);
                TextView y = Ui.body(act, v.years, 10.5f, th.textDim);
                y.setSingleLine(true);
                cell.addView(y);
                cell.setOnClickListener(v1 -> {
                    prefs.setCustomPhotoUri("");
                    prefs.setVehicleId(v.id);
                    prefs.setPaint(v.defaultColor);
                    rebuildCarGrid();
                    refreshCarPreview();
                    if (preview != null) preview.playReveal();
                });
                row.addView(cell, lp);
            }
            carRow.addView(row);
        }
    }

    private void refreshCarPreview() {
        if (preview == null) return;
        Vehicle v = currentVehicle();
        preview.setTheme(th);
        preview.setCustomBitmap(null);
        preview.setCar(v, prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
        if (carNameTv != null) carNameTv.setText(v.name);
    }

    private void stepPaint() {
        // Mini stage
        FrameLayout stage = new FrameLayout(act);
        stage.setBackground(Ui.roundStroke(th.card2, 18f, th.cardStroke, 1f));
        stage.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(Ui.portrait ? 150f : 172f)));
        preview = new StudioCarView(act);
        preview.setTheme(th);
        stage.addView(preview, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(stage);
        content.addView(space(10f));
        refreshCarPreview();

        content.addView(sectionHeader("Studio paint"));
        content.addView(space(6f));
        paintRow = new LinearLayout(act);
        paintRow.setOrientation(LinearLayout.VERTICAL);
        content.addView(paintRow, matchWrap());

        content.addView(space(10f));
        content.addView(sectionHeader("Rims"));
        content.addView(space(6f));
        rimRow = Ui.row(act);
        content.addView(rimRow, matchWrap());

        content.addView(space(10f));
        content.addView(sectionHeader("Number plate"));
        content.addView(space(6f));
        provRow = Ui.row(act);
        content.addView(provRow, matchWrap());
        content.addView(space(6f));

        final android.widget.EditText plate = new android.widget.EditText(act);
        plate.setText(prefs.plateText());
        plate.setHint("LEB-1234");
        plate.setSingleLine(true);
        plate.setTextColor(th.text);
        plate.setHintTextColor(th.textFaint);
        plate.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(15f));
        plate.setTypeface(Ui.TF_MED);
        plate.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        plate.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(11), new android.text.InputFilter.AllCaps()});
        plate.setBackground(Ui.roundStroke(th.card2, 12f, th.cardStroke, 1f));
        plate.setPadding(Ui.u(12f), Ui.u(9f), Ui.u(12f), Ui.u(9f));
        plate.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                prefs.setPlateText(s.toString());
                if (preview != null) {
                    Vehicle v = currentVehicle();
                    preview.setCar(v, prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
                }
            }
        });
        content.addView(plate, matchWrap());
        content.addView(space(6f));
        TextView tip = Ui.body(act, "Designs follow Punjab (green), Islamabad (blue), Sindh (yellow) and KPK (charcoal) plate colours.", 11.5f, th.textDim);
        content.addView(tip, matchWrap());
        rebuildPaintControls();
    }

    private void rebuildPaintControls() {
        paintRow.removeAllViews();
        int perRow = 6;
        for (int r = 0; r < 2; r++) {
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            for (int c = 0; c < perRow; c++) {
                final int idx = r * perRow + c;
                if (idx >= VehicleLibrary.PAINTS.length) break;
                final int color = VehicleLibrary.PAINTS[idx];
                boolean sel = prefs.paint() == color;
                FrameLayout wrap = new FrameLayout(act);
                wrap.setLayoutParams(new LinearLayout.LayoutParams(0, Ui.u(40f), 1f));
                wrap.setClickable(true);
                wrap.setFocusable(true);
                wrap.setBackground(sel ? Ui.roundStroke(0x00000000, 999f, th.accent, 2f) : Ui.roundStroke(0x00000000, 999f, 0x00000000, 0f));
                View dot = new View(act);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                        new int[]{Theme.lighten(color, 0.38f), color, Theme.darken(color, 0.35f)});
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                dot.setBackground(g);
                FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(Ui.u(27f), Ui.u(27f));
                dlp.gravity = Gravity.CENTER;
                wrap.addView(dot, dlp);
                wrap.setOnClickListener(v -> {
                    prefs.setPaint(color);
                    rebuildPaintControls();
                    refreshCarPreview();
                });
                row.addView(wrap);
            }
            paintRow.addView(row);
        }

        rimRow.removeAllViews();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, VehicleLibrary.RIM_NAMES[i], prefs.rim() == i, th, 12.5f);
            chip.setOnClickListener(v -> { prefs.setRim(idx); rebuildPaintControls(); refreshCarPreview(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.u(6f) : 0;
            rimRow.addView(chip, lp);
        }

        provRow.removeAllViews();
        for (int i = 0; i < VehicleLibrary.PLATE_PROVINCE.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, VehicleLibrary.PLATE_PROVINCE[i], prefs.plateProvince() == i, th, 12f);
            chip.setOnClickListener(v -> { prefs.setPlateProvince(idx); rebuildPaintControls(); refreshCarPreview(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < VehicleLibrary.PLATE_PROVINCE.length - 1 ? Ui.u(6f) : 0;
            provRow.addView(chip, lp);
        }
    }

    private void stepGreeting() {
        content.addView(Ui.body(act, "Meeru greets you when the head unit wakes and says goodbye on power-off. Sounds mix over your music — they never pause it.", 13f, th.textDim), matchWrap());
        content.addView(space(12f));

        addToggle("Welcome ritual on startup", prefs.welcomeEnabled(), on -> prefs.setWelcomeEnabled(on));
        content.addView(space(10f));

        content.addView(sectionHeader("Greeting sound"));
        content.addView(space(7f));
        greetingRow = Ui.row(act);
        content.addView(greetingRow, matchWrap());
        rebuildGreetingRow();
        content.addView(space(7f));
        TextView gtip = Ui.body(act, "Chime — built-in synth sound · Spoken — TTS says “Welcome back” · Custom — your own clip up to 20 s, loudness-normalised · Silent. You can pick custom audio later in Settings.", 11.5f, th.textDim);
        content.addView(gtip, matchWrap());
        content.addView(space(12f));

        addToggle("Goodbye screen on power-off", prefs.goodbyeEnabled(), on -> prefs.setGoodbyeEnabled(on));
        content.addView(space(10f));

        LinearLayout delay = Ui.row(act);
        delay.setLayoutParams(matchWrap());
        LinearLayout dl = Ui.col(act);
        dl.addView(Ui.medium(act, "Goodbye screen delay", 13.5f, th.text));
        dl.addView(Ui.body(act, "Countdown before the head unit powers down", 11f, th.textDim));
        delay.addView(dl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView val = Ui.title(act, prefs.goodbyeDelaySec() + " s", 20f, th.accentGlow);
        val.setGravity(Gravity.CENTER);
        LinearLayout minus = stepBtn("−", v -> { prefs.setGoodbyeDelaySec(prefs.goodbyeDelaySec() - 1); val.setText(prefs.goodbyeDelaySec() + " s"); });
        delay.addView(minus);
        delay.addView(val, new LinearLayout.LayoutParams(Ui.u(58f), ViewGroup.LayoutParams.WRAP_CONTENT));
        delay.addView(stepBtn("+", v -> { prefs.setGoodbyeDelaySec(prefs.goodbyeDelaySec() + 1); val.setText(prefs.goodbyeDelaySec() + " s"); }));
        content.addView(delay);
    }

    private void rebuildGreetingRow() {
        greetingRow.removeAllViews();
        String[] gmodes = {"Chime", "Spoken", "Custom", "Silent"};
        for (int i = 0; i < gmodes.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, gmodes[i], prefs.greetingMode() == i, th, 12f);
            chip.setOnClickListener(v -> {
                prefs.setGreetingMode(idx);
                rebuildGreetingRow();
                com.carlauncher.home.services.AudioRitual.test(act, idx);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < gmodes.length - 1 ? Ui.u(6f) : 0;
            greetingRow.addView(chip, lp);
        }
    }

    private interface OnToggle { void on(boolean on); }

    private void addToggle(String label, boolean initial, OnToggle cb) {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        row.addView(Ui.medium(act, label, 14f, th.text), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final boolean[] state = {initial};
        TextView chip = Ui.pill(act, initial ? "ON" : "OFF", initial ? Theme.withAlpha(th.ok, 40) : th.card2, initial ? th.ok : th.textDim, 12.5f, 15f, 6f);
        chip.setOnClickListener(v -> {
            state[0] = !state[0];
            chip.setText(state[0] ? "ON" : "OFF");
            chip.setTextColor(state[0] ? th.ok : th.textDim);
            chip.setBackground(Ui.round(state[0] ? Theme.withAlpha(th.ok, 40) : th.card2, 999f));
            cb.on(state[0]);
        });
        row.addView(chip);
        content.addView(row);
    }

    private LinearLayout stepBtn(String label, View.OnClickListener l) {
        TextView tv = Ui.title(act, label, 20f, th.text);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f), th.accentAlpha(60)));
        int s = Ui.u(36f);
        tv.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        tv.setOnClickListener(l);
        LinearLayout h = Ui.row(act);
        h.addView(tv);
        return h;
    }

    private void stepObd() {
        content.addView(Ui.body(act, "Optional. Connect an ELM327 adapter over Bluetooth or Wi-Fi to stream live engine data to your home tiles: RPM, coolant temperature, battery voltage, fuel level, speed and load.", 13f, th.textDim), matchWrap());
        content.addView(space(12f));
        LinearLayout chips = Ui.row(act);
        chips.setLayoutParams(matchWrap());
        String[] types = {"Skip for now", "Bluetooth ELM327", "Wi-Fi ELM327"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, types[i], prefs.obdType() == idx, th, 12.5f);
            chip.setOnClickListener(v -> {
                prefs.setObdType(idx);
                // refresh chip states
                for (int k = 0; k < chips.getChildCount(); k++) {
                    TextView c = (TextView) chips.getChildAt(k);
                    boolean sel = prefs.obdType() == k;
                    c.setTextColor(sel ? th.accent : th.textDim);
                    c.setTypeface(sel ? Ui.TF_BOLD : Ui.TF_MED);
                    c.setBackground(Ui.ripple(sel ? Ui.roundStroke(th.accentAlpha(38), 999f, th.accent, 1.3f) : Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f), th.accentAlpha(60)));
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.u(6f) : 0;
            chips.addView(chip, lp);
        }
        content.addView(chips);
        content.addView(space(12f));

        LinearLayout note = Ui.col(act);
        note.setBackground(Ui.roundStroke(th.card2, 15f, th.cardStroke, 1f));
        note.setPadding(Ui.u(14f), Ui.u(11f), Ui.u(14f), Ui.u(11f));
        String[] lines = {
                "✓  Real ECU data only — any value your car does not report shows “—”, never a guess.",
                "✓  Read live parameters and stored trouble codes explained in plain language.",
                "✓  Clear codes only while parked (0 km/h, engine off). No ECU tuning or coding.",
                "✓  No adapter? Your home screen falls back to trip time, date, weather, GPS speed."
        };
        for (String l : lines) {
            TextView tv = Ui.body(act, l, 12.5f, th.textDim);
            tv.setLayoutParams(matchWrap());
            tv.setPadding(0, Ui.u(3f), 0, Ui.u(3f));
            note.addView(tv);
        }
        content.addView(note, matchWrap());
        content.addView(space(10f));
        TextView tip = Ui.body(act, "Pair the adapter and choose it later in Diagnostics — no need to connect right now.", 11.5f, th.textDim);
        content.addView(tip, matchWrap());
    }

    private void stepBridge() {
        content.addView(Ui.body(act, "Meeru can hand the screen to Android Auto through a third-party bridge. Pick the one installed on your head unit (or skip).", 13f, th.textDim), matchWrap());
        content.addView(space(12f));

        bridgeRow = Ui.row(act);
        content.addView(bridgeRow, matchWrap());
        rebuildBridgeRow();
        content.addView(space(10f));

        LinearLayout warn = Ui.row(act);
        warn.setBackground(Ui.roundStroke(Theme.withAlpha(th.warn, 24), 13f, Theme.withAlpha(th.warn, 90), 1f));
        warn.setPadding(Ui.u(12f), Ui.u(9f), Ui.u(12f), Ui.u(9f));
        warn.setGravity(Gravity.TOP);
        warn.addView(Ui.icon(act, R.drawable.ic_warning, th.warn, 16f));
        warn.addView(Ui.vSpace(act, 8f));
        TextView wt = Ui.body(act, "Open Headunit and DiAuto are unofficial, uncertified third-party bridges, outside Meeru's warranty and support. Meeru never modifies Android Auto itself — it only asks the bridge to connect and otherwise opens the app.\n\nDefault phone for Open Headunit: “" + prefs.openhuDeviceName() + "” · " + prefs.openhuMac() + " (editable in Settings).", 11.5f, th.night ? 0xFFE6D3B0 : th.warn);
        warn.addView(wt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(warn, matchWrap());
        content.addView(space(10f));

        TextView tip = Ui.body(act, "Not sure? Tap Skip for now / None — you can change this later in Settings → Android Auto.", 11.5f, th.textDim);
        content.addView(tip, matchWrap());
    }

    private void rebuildBridgeRow() {
        bridgeRow.removeAllViews();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, AutoBridge.BRIDGE_NAMES[i], prefs.aaBridge() == i, th, 12.5f);
            chip.setOnClickListener(v -> {
                prefs.setAaBridge(idx);
                rebuildBridgeRow();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.u(6f) : 0;
            bridgeRow.addView(chip, lp);
        }
    }

    private void stepFinish() {
        content.addView(Ui.body(act, "Almost there. Grant the permissions that match how you use Meeru — you can skip any of them and enable them later.", 13f, th.textDim), matchWrap());
        content.addView(space(12f));

        String[] permLabels = {"Location", "Bluetooth", "Microphone", "Notifications"};
        String[] permDesc = {
                "GPS speed, trip distance and drive stats for Sport Mode runs.",
                "Connect a Bluetooth ELM327 OBD-II adapter and detect paired devices.",
                "Optional microphone reactivity for the visualizer (never recorded).",
                "Heads-up notifications while Meeru is your home app."
        };
        int icons[] = {R.drawable.ic_location, R.drawable.ic_bluetooth, R.drawable.ic_music, R.drawable.ic_weather_sun};
        for (int i = 0; i < permLabels.length; i++) {
            final int idx = i;
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            row.setPadding(0, Ui.u(5f), 0, Ui.u(5f));
            row.addView(Ui.icon(act, icons[i], th.accent, 18f));
            row.addView(Ui.vSpace(act, 10f));
            LinearLayout col = Ui.col(act);
            col.addView(Ui.medium(act, permLabels[i], 13.5f, th.text));
            col.addView(Ui.body(act, permDesc[i], 11.5f, th.textDim));
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final TextView grant = Ui.pill(act, "Grant", th.accentAlpha(38), th.accent, 11.5f, 12f, 5.5f);
            grant.setClickable(true);
            grant.setOnClickListener(v -> requestOne(idx, grant));
            row.addView(grant);
            content.addView(row);
        }
        content.addView(space(10f));

        LinearLayout go = Ui.row(act);
        go.setLayoutParams(matchWrap());
        LinearLayout grantAll = button("Grant all recommended", R.drawable.ic_check, false, v -> act.requestPerms(() -> act.toast("Permissions updated"), getPerms()));
        go.addView(grantAll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        content.addView(go);
        content.addView(space(12f));

        LinearLayout ready = Ui.col(act);
        ready.setBackground(Ui.roundStroke(th.accentAlpha(26), 15f, th.accentAlpha(110), 1.2f));
        ready.setPadding(Ui.u(14f), Ui.u(11f), Ui.u(14f), Ui.u(11f));
        ready.addView(Ui.medium(act, "You're ready to drive", 15f, th.accentGlow));
        ready.addView(space(3f));
        TextView r = Ui.body(act, "Meeru will open as your home screen and greet you" + (prefs.welcomeEnabled() ? " with the welcome ritual" : "") + ". City set to " + Cities.name(prefs.cityIndex()) + " — change it anytime in Settings.\n\nBy continuing you agree that Meeru is a launcher and driving aid: live data depends on your adapter and phone, Android Auto bridges are third-party, and you remain responsible for safe driving.", 11.5f, th.textDim);
        ready.addView(r, matchWrap());
        content.addView(ready, matchWrap());
    }

    private String[] getPerms() {
        return new String[]{
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.RECORD_AUDIO
        };
    }

    private void requestOne(int idx, TextView grant) {
        String[] perm;
        if (idx == 0) perm = new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
        else if (idx == 1) perm = new String[]{Manifest.permission.BLUETOOTH_CONNECT};
        else if (idx == 2) perm = new String[]{Manifest.permission.RECORD_AUDIO};
        else return; // notifications handled via system settings on Android 8; nothing to request at runtime
        final boolean[] ok = {false};
        act.requestPerms(() -> {
            ok[0] = true;
            if (grant != null) {
                grant.setText("Granted");
                grant.setTextColor(th.ok);
                grant.setBackground(Ui.round(Theme.withAlpha(th.ok, 40), 999f));
            }
            act.toast("Permission updated");
        }, perm);
    }

    @Override public boolean onBack() {
        if (step > 0) { go(-1); return true; }
        return false;
    }

    @Override public void onPermissionsResult() {
        // refresh grants on the finish step when visible
        if (step == STEPS - 1 && built) renderStep();
    }
}
