package com.carlauncher.home.screens;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.LightSpots;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.services.GeminiConverter;
import com.carlauncher.home.views.StudioCarView;

import java.util.ArrayList;
import java.util.List;

/**
 * Car Library picker (reference ref-3): large preview + colour swatches on the left, 2-column model
 * grid with year ranges on the right, USE THIS CAR / CANCEL actions, plus rims, province plate,
 * custom photo (picked from Gallery/USB and cropped to the studio frame), phone transfer and the
 * optional Gemini studio conversion.
 */
public class GarageScreen extends Screen {
    private StudioCarView stage;
    private TextView nameTv, metaTv, subtitleTv, paintNameTv, customStatus;
    private LinearLayout paintRow, rimRow, provinceRow, customRemoveBtn;
    private GridLayout carGrid;
    private EditText plateEt, customNameEt;
    private final List<LinearLayout> carCells = new ArrayList<>();
    private final List<FrameLayout> paintCells = new ArrayList<>();
    private boolean syncing = false;
    private boolean geminiBusy = false;
    private boolean built = false;

    public GarageScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        LinearLayout root = baseRoot();
        root.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(header("CAR LIBRARY", null));

        subtitleTv = Ui.medium(act, "", 12.5f, th.textDim);
        subtitleTv.setSingleLine(true);
        subtitleTv.setPadding(Ui.u(20f), 0, Ui.u(20f), Ui.u(4f));
        subtitleTv.setLetterSpacing(0.03f);
        Ui.fitWidth(subtitleTv, 12.5f, 9f, 0.9f);
        root.addView(subtitleTv);

        if (Ui.portrait) {
            ScrollView scroll = new ScrollView(act);
            scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout col = Ui.col(act);
            col.setPadding(Ui.u(16f), Ui.u(6f), Ui.u(16f), Ui.u(18f));
            col.addView(buildPreviewCard(Ui.u(228f)), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(228f)));
            col.addView(space(10f));
            col.addView(buildActionsRow(), matchWrap());
            col.addView(space(10f));
            col.addView(buildColourCard(), matchWrap());
            col.addView(space(10f));
            col.addView(buildModelCard(), matchWrap());
            col.addView(space(10f));
            col.addView(buildDetailsCard(), matchWrap());
            col.addView(space(10f));
            col.addView(buildCustomCard(), matchWrap());
            scroll.addView(col);
            root.addView(scroll);
        } else {
            LinearLayout body = Ui.row(act);
            body.setGravity(Gravity.TOP);
            body.setPadding(Ui.u(18f), Ui.u(2f), Ui.u(18f), Ui.u(12f));
            body.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            // ---- Left: preview + colour + details ----
            ScrollView leftScroll = new ScrollView(act);
            leftScroll.setVerticalScrollBarEnabled(false);
            LinearLayout left = Ui.col(act);
            left.setPadding(0, 0, Ui.u(4f), Ui.u(8f));
            left.addView(buildPreviewCard(0), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(206f)));
            left.addView(space(10f));
            left.addView(buildColourCard(), matchWrap());
            left.addView(space(10f));
            left.addView(buildDetailsCard(), matchWrap());
            left.addView(space(10f));
            left.addView(buildCustomCard(), matchWrap());
            leftScroll.addView(left);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.56f);
            llp.rightMargin = Ui.u(14f);
            body.addView(leftScroll, llp);

            // ---- Right: model grid + actions ----
            LinearLayout right = Ui.col(act);
            right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.44f));
            LinearLayout modelHead = Ui.row(act);
            modelHead.setLayoutParams(matchWrap());
            modelHead.addView(sectionHeader("MODEL"));
            modelHead.addView(Ui.spacer(act));
            modelHead.addView(Ui.medium(act, VehicleLibrary.count() + " vehicles", 11f, th.textDim));
            right.addView(modelHead);
            right.addView(space(6f));

            ScrollView gridScroll = new ScrollView(act);
            gridScroll.setVerticalScrollBarEnabled(false);
            gridScroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            carGrid = buildGrid();
            LinearLayout gridWrap = Ui.col(act);
            gridWrap.setPadding(0, 0, Ui.u(2f), Ui.u(8f));
            gridWrap.addView(carGrid, matchWrap());
            gridScroll.addView(gridWrap);
            right.addView(gridScroll);
            right.addView(space(8f));
            right.addView(buildActionsRow(), matchWrap());
            body.addView(right);
            root.addView(body);
        }

        built = true;
        refreshAll();
        return root;
    }

    // ---------------------- Cards ----------------------

    private View buildPreviewCard(int fixedHeight) {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(th.card, 22f, th.cardStroke, 1f));
        card.setClipToOutline(true);
        card.setPadding(Ui.u(12f), Ui.u(8f), Ui.u(12f), Ui.u(10f));

        stage = new StudioCarView(act);
        stage.setTheme(th);
        stage.setClickable(true);
        stage.setOnClickListener(v -> stage.playReveal());
        card.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        nameTv = Ui.title(act, "", 24f, th.text);
        nameTv.setSingleLine(true);
        Ui.fitWidth(nameTv, 24f, 15f, Ui.portrait ? 0.82f : 0.38f);
        card.addView(nameTv);

        metaTv = Ui.body(act, "", 11.5f, th.textDim);
        metaTv.setSingleLine(true);
        metaTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.u(2f);
        card.addView(metaTv, mlp);
        return card;
    }

    private View buildColourCard() {
        LinearLayout card = Ui.cardBox(act, th, 20f, 13f);
        LinearLayout head = Ui.row(act);
        head.setLayoutParams(matchWrap());
        TextView l = label("COLOUR", 11.5f, th.accent);
        head.addView(l);
        head.addView(Ui.spacer(act));
        paintNameTv = Ui.medium(act, "", 11.5f, th.textDim);
        head.addView(paintNameTv);
        card.addView(head);
        card.addView(space(7f));
        paintRow = Ui.col(act);
        card.addView(paintRow, matchWrap());
        return card;
    }

    private View buildDetailsCard() {
        LinearLayout card = Ui.cardBox(act, th, 20f, 13f);
        TextView rl = label("RIMS", 11.5f, th.accent);
        card.addView(rl);
        card.addView(space(6f));
        rimRow = Ui.row(act);
        card.addView(rimRow, matchWrap());
        card.addView(space(10f));

        TextView pl = label("NUMBER PLATE", 11.5f, th.accent);
        card.addView(pl);
        card.addView(space(6f));
        provinceRow = Ui.row(act);
        card.addView(provinceRow, matchWrap());
        card.addView(space(8f));
        LinearLayout plateRow = Ui.row(act);
        plateRow.setLayoutParams(matchWrap());
        plateEt = editText(prefs.plateText(), "LEB-1234", 11, true);
        plateEt.setFilters(new InputFilter[]{new InputFilter.LengthFilter(11), new InputFilter.AllCaps()});
        plateEt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        plateRow.addView(plateEt);
        plateRow.addView(hSpace(10f));
        TextView hint = Ui.body(act, "Plate colours follow Punjab, Islamabad, Sindh or KPK.", 10.5f, th.textDim);
        hint.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));
        plateRow.addView(hint);
        card.addView(plateRow);
        return card;
    }

    private View buildActionsRow() {
        LinearLayout row = Ui.row(act);
        row.setLayoutParams(matchWrap());
        LinearLayout use = button("USE THIS CAR", R.drawable.ic_check, true, v -> useThisCar());
        LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.2f);
        ulp.rightMargin = Ui.u(8f);
        row.addView(use, ulp);
        LinearLayout cancel = button("CANCEL", 0, false, v -> act.goHome());
        row.addView(cancel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return row;
    }

    private GridLayout.LayoutParams gridParams() {
        GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
        glp.width = 0;
        glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
        int m = Ui.u(4f);
        glp.setMargins(m, m, m, m);
        return glp;
    }

    private GridLayout buildGrid() {
        GridLayout grid = new GridLayout(act);
        grid.setColumnCount(2);
        carCells.clear();
        for (Vehicle v : VehicleLibrary.all()) {
            LinearLayout cell = Ui.col(act);
            cell.setPadding(Ui.u(10f), Ui.u(8f), Ui.u(10f), Ui.u(8f));
            cell.setClickable(true);
            cell.setFocusable(true);
            TextView n = Ui.medium(act, v.name, 13f, th.text);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(n);
            TextView y = Ui.body(act, v.years + " · " + v.tagline, 10f, th.textDim);
            y.setSingleLine(true);
            y.setEllipsize(android.text.TextUtils.TruncateAt.END);
            cell.addView(y);
            cell.setOnClickListener(v1 -> {
                if (prefs.customPhotoUri().isEmpty() && prefs.vehicleId().equals(v.id)) {
                    stage.playReveal();
                    return;
                }
                prefs.setCustomPhotoUri("");
                prefs.setVehicleId(v.id);
                prefs.setPaint(v.defaultColor);
                refreshAll();
                stage.playReveal();
            });
            grid.addView(cell, gridParams());
            carCells.add(cell);
        }
        return grid;
    }

    private View buildModelCard() {
        LinearLayout card = Ui.cardBox(act, th, 20f, 13f);
        LinearLayout head = Ui.row(act);
        head.setLayoutParams(matchWrap());
        head.addView(sectionHeader("MODEL"));
        head.addView(Ui.spacer(act));
        head.addView(Ui.medium(act, VehicleLibrary.count() + " vehicles", 11f, th.textDim));
        card.addView(head);
        card.addView(space(8f));
        carGrid = buildGrid();
        card.addView(carGrid, matchWrap());
        return card;
    }

    private View buildCustomCard() {
        LinearLayout card = Ui.cardBox(act, th, 20f, 13f);
        card.addView(sectionHeader("CUSTOM CAR · PHOTO → STUDIO"));
        card.addView(space(6f));
        TextView desc = Ui.body(act, "Use a photo of your own car, crop it to the studio frame, or beam one from your phone over Wi-Fi. Gemini can restyle it with your own API key.", 11f, th.textDim);
        card.addView(desc, matchWrap());
        card.addView(space(8f));

        LinearLayout row1 = Ui.row(act);
        row1.setLayoutParams(matchWrap());
        LinearLayout b1 = button("Gallery / USB", R.drawable.ic_photo, false, v -> act.pickImage(MainActivity.REQ_PHOTO));
        LinearLayout.LayoutParams b1lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b1lp.rightMargin = Ui.u(8f);
        row1.addView(b1, b1lp);
        LinearLayout b2 = button("Phone transfer", R.drawable.ic_qr, false, v -> act.showTransfer());
        row1.addView(b2, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row1);

        card.addView(space(8f));
        LinearLayout row2 = Ui.row(act);
        row2.setLayoutParams(matchWrap());
        LinearLayout b3 = button("Gemini convert", R.drawable.ic_sparkle, false, v -> onGeminiClick());
        LinearLayout.LayoutParams b3lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        b3lp.rightMargin = Ui.u(8f);
        row2.addView(b3, b3lp);
        customRemoveBtn = button("Remove", R.drawable.ic_trash, false, v -> {
            prefs.setCustomPhotoUri("");
            prefs.setCustomCarName("Custom Build");
            prefs.clearLightSpots();
            refreshAll();
            stage.playReveal();
            act.toast("Custom photo removed");
        });
        row2.addView(customRemoveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row2);

        card.addView(space(8f));
        LinearLayout lightsBtn = button("Night light spots", R.drawable.ic_flash, false, v -> {
            if (prefs.customPhotoUri().isEmpty() || !CarBitmaps.hasCustomCar(act, prefs)) {
                act.toast("Add a custom car photo first");
                return;
            }
            act.showLightSpots();
        });
        card.addView(lightsBtn, matchWrap());
        card.addView(space(6f));
        TextView lightsHint = Ui.body(act, "Place up to 2 white headlights and 2 red taillights on your custom photo. They glow when night mode is active or screen brightness is below 50% (e.g. headlights switched on).", 10.5f, th.textDim);
        lightsHint.setLayoutParams(matchWrap());
        card.addView(lightsHint);

        card.addView(space(8f));
        customStatus = Ui.body(act, "", 11f, th.textDim);
        customStatus.setLayoutParams(matchWrap());
        customStatus.setMaxLines(3);
        card.addView(customStatus);

        card.addView(space(8f));
        LinearLayout nameRow = Ui.row(act);
        nameRow.setLayoutParams(matchWrap());
        nameRow.addView(Ui.medium(act, "Car name", 11.5f, th.textDim));
        nameRow.addView(hSpace(8f));
        customNameEt = editText(prefs.customCarName(), "My Custom Build", 28, false);
        customNameEt.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        customNameEt.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (syncing) return;
                prefs.setCustomCarName(s.toString().trim());
                if (!prefs.customPhotoUri().isEmpty()) updateHeaderTexts(true, true);
            }
        });
        nameRow.addView(customNameEt);
        card.addView(nameRow);
        return card;
    }

    // ---------------------- Actions / Refresh ----------------------

    private void useThisCar() {
        prefs.setVehicleId(prefs.vehicleId());
        prefs.setPaint(prefs.paint());
        prefs.setRim(prefs.rim());
        prefs.setPlateProvince(prefs.plateProvince());
        if (plateEt != null) prefs.setPlateText(plateEt.getText().toString());
        if (!prefs.customPhotoUri().isEmpty() && customNameEt != null) prefs.setCustomCarName(customNameEt.getText().toString());
        if (stage != null) stage.playReveal();
        act.toast("Saved · " + carDisplayName() + " is now your car");
        act.goHome();
    }

    private void refreshAll() {
        if (!built) return;
        syncing = true;
        boolean custom = !prefs.customPhotoUri().isEmpty() && CarBitmaps.hasCustomCar(act, prefs);
        if (!prefs.customPhotoUri().isEmpty() && !custom) {
            // Photo file lost (cache cleared) — fall back to vector car
            prefs.setCustomPhotoUri("");
        }
        if (custom) {
            Bitmap bmp = CarBitmaps.loadFromPrefs(act, prefs, 1400);
            stage.setCustomBitmap(bmp);
            stage.setLightSpots(prefs.lightSpots());
            int brightness = -1;
            try { brightness = Settings.System.getInt(act.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, -1); } catch (Throwable ignored) {}
            stage.setAmbientLights(LightSpots.lightsOn(th.night, brightness));
        } else {
            stage.setCustomBitmap(null);
            stage.setLightSpots(prefs.lightSpots());
            stage.setAmbientLights(th.night);
            stage.setCar(currentVehicle(), prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
        }
        updateHeaderTexts(custom, true);

        // Colour swatches (single row of 12 studio paints)
        paintRow.removeAllViews();
        paintCells.clear();
        LinearLayout swRow = Ui.row(act);
        swRow.setLayoutParams(matchWrap());
        swRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < VehicleLibrary.PAINTS.length; i++) {
            final int idx = i;
            final int color = VehicleLibrary.PAINTS[i];
            FrameLayout slot = new FrameLayout(act);
            final boolean sel = !custom && prefs.paint() == color;
            slot.setBackground(sel ? Ui.roundStroke(0x00000000, 999f, th.accent, 1.6f) : null);
            GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{Theme.lighten(color, 0.38f), color, Theme.darken(color, 0.35f)});
            fill.setShape(GradientDrawable.OVAL);
            View dot = new View(act);
            dot.setBackground(fill);
            int ds = Ui.u(20f);
            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(ds, ds);
            dlp.gravity = Gravity.CENTER;
            slot.addView(dot, dlp);
            slot.setClickable(true);
            slot.setFocusable(true);
            slot.setOnClickListener(v -> {
                prefs.setPaint(color);
                if (!prefs.customPhotoUri().isEmpty()) act.toast("Studio paints apply to the 3D car models — your custom photo stays untouched");
                refreshAll();
            });
            slot.setOnLongClickListener(v -> {
                act.toast(VehicleLibrary.PAINT_NAMES[idx]);
                return true;
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Ui.u(28f), Ui.u(28f));
            if (i < VehicleLibrary.PAINTS.length - 1) slp.rightMargin = Ui.u(3f);
            swRow.addView(slot, slp);
            paintCells.add(slot);
        }
        paintRow.addView(swRow);

        // Rims
        rimRow.removeAllViews();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, VehicleLibrary.RIM_NAMES[i], prefs.rim() == i, th, 12f);
            chip.setOnClickListener(v -> { prefs.setRim(idx); refreshAll(); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = i < 2 ? Ui.u(8f) : 0;
            rimRow.addView(chip, clp);
        }

        // Plate provinces
        provinceRow.removeAllViews();
        for (int i = 0; i < VehicleLibrary.PLATE_PROVINCE.length; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, VehicleLibrary.PLATE_PROVINCE[i], prefs.plateProvince() == i, th, 12f);
            chip.setOnClickListener(v -> { prefs.setPlateProvince(idx); refreshAll(); });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            clp.rightMargin = i < VehicleLibrary.PLATE_PROVINCE.length - 1 ? Ui.u(8f) : 0;
            provinceRow.addView(chip, clp);
        }

        // Plate text
        if (plateEt != null && !plateEt.getText().toString().equals(prefs.plateText())) {
            plateEt.setText(prefs.plateText());
            plateEt.setSelection(plateEt.getText().length());
        }
        if (customNameEt != null && !customNameEt.getText().toString().equals(prefs.customCarName())) {
            customNameEt.setText(prefs.customCarName());
        }

        // Vehicle cells
        String vid = prefs.vehicleId();
        for (int i = 0; i < carCells.size(); i++) {
            Vehicle v = VehicleLibrary.all().get(i);
            LinearLayout cell = carCells.get(i);
            boolean sel = !custom && vid.equals(v.id);
            if (sel) cell.setBackground(Ui.roundStroke(th.accentAlpha(34), 13f, th.accent, 1.5f));
            else cell.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 13f, th.cardStroke, 1f), th.accentAlpha(50)));
        }

        updateHeaderTexts(custom, false);

        // Custom UI
        if (customRemoveBtn != null) {
            customRemoveBtn.setVisibility(custom ? View.VISIBLE : View.GONE);
            ViewGroup.LayoutParams lp = customRemoveBtn.getLayoutParams();
            if (lp instanceof LinearLayout.LayoutParams) {
                ((LinearLayout.LayoutParams) lp).weight = custom ? 1f : 0.0001f;
                customRemoveBtn.setLayoutParams(lp);
            }
        }
        if (customStatus != null) {
            if (geminiBusy) {
                customStatus.setText("Gemini is restyling your photo into a studio hero shot… this can take up to a minute.");
                customStatus.setTextColor(th.warn);
            } else {
                int spots = prefs.lightSpots().size();
                customStatus.setText(custom
                        ? "Custom photo active" + (spots > 0 ? " · " + spots + " night light spot" + (spots == 1 ? "" : "s") + " placed" : " · no night lights placed yet") + ". Gemini key: " + (prefs.geminiKey().isEmpty() ? "not saved" : "saved locally") + "."
                        : "No custom photo yet. Gemini key: " + (prefs.geminiKey().isEmpty() ? "not saved (optional)" : "saved locally") + ".");
                customStatus.setTextColor(th.textDim);
            }
        }
        syncing = false;
    }

    private void updateHeaderTexts(boolean custom, boolean refreshSubtitle) {
        Vehicle v = currentVehicle();
        String paintName = VehicleLibrary.PAINT_NAMES[paintIndex(prefs.paint())];
        if (custom) {
            String n = prefs.customCarName();
            nameTv.setText(n == null || n.isEmpty() ? "Custom Build" : n);
            metaTv.setText("Custom photo · " + prefs.plateText() + " · " + VehicleLibrary.PLATE_PROVINCE[prefs.plateProvince()]);
            if (refreshSubtitle && subtitleTv != null) {
                subtitleTv.setText(((n == null || n.isEmpty()) ? "Custom Build" : n) + " · Custom photo · " + prefs.plateText());
            }
        } else {
            nameTv.setText(v.name);
            metaTv.setText(v.years + " · " + v.tagline);
            if (refreshSubtitle && subtitleTv != null) {
                subtitleTv.setText(v.name + " · " + paintName + " · " + v.years);
            }
        }
        if (paintNameTv != null) paintNameTv.setText(custom ? "Tinted custom photo" : paintName);
        Ui.fitText(nameTv, 24f, 15f, Ui.screenW * (Ui.portrait ? 0.82f : 0.38f));
        if (subtitleTv != null) {
            Ui.fitText(subtitleTv, 12.5f, 9f, Ui.screenW * 0.9f);
        }
        // Keep the custom name field in sync when the car (model/custom flag) changes
        if (customNameEt != null && !customNameEt.hasFocus() && !customNameEt.getText().toString().equals(prefs.customCarName())) {
            customNameEt.setText(prefs.customCarName());
        }
    }

    private static int paintIndex(int color) {
        for (int i = 0; i < VehicleLibrary.PAINTS.length; i++) if (VehicleLibrary.PAINTS[i] == color) return i;
        return 0;
    }

    // ---------------------- Custom photo flow ----------------------

    @Override public void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
        if (requestCode == MainActivity.REQ_PHOTO && resultCode == Activity.RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try { act.getContentResolver().takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (Exception ignored) {}
            // Crop to the studio frame's aspect ratio (820:366) before saving.
            act.showCrop(uri.toString());
        }
    }

    private void onGeminiClick() {
        if (geminiBusy) return;
        if (prefs.customPhotoUri().isEmpty()) {
            act.toast("Choose a car photo first (Gallery / USB or Phone transfer)");
            return;
        }
        if (prefs.geminiKey().isEmpty()) {
            promptGeminiKey(false);
            return;
        }
        runGemini();
    }

    private void promptGeminiKey(final boolean badKey) {
        LinearLayout box = Ui.col(act);
        box.setPadding(Ui.u(20f), Ui.u(10f), Ui.u(20f), Ui.u(4f));
        TextView info = Ui.body(act, (badKey ? "That key was rejected. " : "") + "Paste a Google Gemini API key from aistudio.google.com/apikey. It is stored only on this head unit.", 13f, th.textDim);
        box.addView(info, matchWrap());
        box.addView(space(8f));
        final EditText et = new EditText(act);
        et.setHint("AIza…");
        et.setText(prefs.geminiKey());
        et.setTextColor(th.text);
        et.setHintTextColor(th.textFaint);
        et.setTextSize(15f);
        et.setSingleLine(true);
        et.setBackground(Ui.roundStroke(th.card2, 12f, th.cardStroke, 1f));
        et.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(10f));
        box.addView(et, matchWrap());
        new AlertDialog.Builder(act)
                .setTitle("Gemini studio conversion")
                .setView(box)
                .setPositiveButton("Save & convert", (d, w) -> {
                    String key = et.getText().toString().trim();
                    if (key.isEmpty()) { act.toast("No key entered"); return; }
                    prefs.setGeminiKey(key);
                    refreshAll();
                    runGemini();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void runGemini() {
        geminiBusy = true;
        refreshAll();
        Uri photo = Uri.parse(prefs.customPhotoUri());
        GeminiConverter.convert(act, prefs.geminiKey(), photo, (image, error) -> {
            geminiBusy = false;
            if (destroyed) return;
            if (image != null) {
                prefs.setCustomPhotoUri("file://" + image.getAbsolutePath());
                String cur = prefs.customCarName();
                if (cur == null || cur.equals("My Custom Build") || cur.equals("Custom Build")) {
                    prefs.setCustomCarName("Studio Custom Build");
                }
                refreshAll();
                stage.playReveal();
                act.toast("Gemini studio shot ready");
            } else {
                refreshAll();
                String msg = error == null ? "Conversion failed" : error;
                if (msg.length() > 160) msg = msg.substring(0, 157) + "…";
                if (customStatus != null) {
                    customStatus.setText("Gemini: " + msg);
                    customStatus.setTextColor(th.danger);
                }
                boolean keyIssue = msg.toLowerCase().contains("api key") || msg.toLowerCase().contains("api_key") || msg.toLowerCase().contains("permission") || msg.toLowerCase().contains("401") || msg.toLowerCase().contains("403");
                if (keyIssue) promptGeminiKey(true);
                else act.toast("Gemini: " + msg);
            }
        });
    }

    // ---------------------- Helpers ----------------------

    private static abstract class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
    }

    private EditText editText(String value, String hint, int maxLen, boolean caps) {
        final EditText et = new EditText(act);
        et.setText(value == null ? "" : value);
        et.setHint(hint);
        et.setTextColor(th.text);
        et.setHintTextColor(th.textFaint);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(14.5f));
        et.setTypeface(Ui.TF_MED);
        et.setSingleLine(true);
        et.setInputType(InputType.TYPE_CLASS_TEXT | (caps ? InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS : 0));
        et.setFilters(new InputFilter[]{new InputFilter.LengthFilter(maxLen)});
        et.setBackground(Ui.roundStroke(th.card2, 12f, th.cardStroke, 1f));
        int ph = Ui.u(12f), pv = Ui.u(8f);
        et.setPadding(ph, pv, ph, pv);
        if (caps) {
            et.addTextChangedListener(new SimpleWatcher() {
                @Override public void afterTextChanged(Editable s) {
                    if (syncing) return;
                    prefs.setPlateText(s.toString());
                    if (prefs.customPhotoUri().isEmpty() && stage != null) {
                        stage.setCar(currentVehicle(), prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
                    }
                    updateHeaderTexts(false, false);
                }
            });
        }
        return et;
    }
}
