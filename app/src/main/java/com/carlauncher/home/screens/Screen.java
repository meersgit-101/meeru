package com.carlauncher.home.screens;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;

/** Base class for Meeru screens: builds a View, manages a 1-second ticker and exposes helpers. */
public abstract class Screen {
    protected final MainActivity act;
    protected final Prefs prefs;
    protected final Theme th;
    protected final Handler handler = new Handler(Looper.getMainLooper());
    protected boolean destroyed = false;
    protected View rootView;

    protected Screen(MainActivity a) {
        this.act = a;
        this.prefs = a.prefs;
        this.th = a.theme;
    }

    public abstract View build();

    public void onDestroy() {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
    }

    public boolean onBack() { return false; }

    public void onActivityResult(int requestCode, int resultCode, Intent data) {}

    public void onPermissionsResult() {}

    /** Called whenever the hosting activity resumes (returning from another app or a settings screen). */
    public void onResume() {}

    /** Start a 1s ticker calling onTick(). */
    protected void startTicker() {
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                if (destroyed) return;
                onTick();
                handler.postDelayed(this, 1000);
            }
        }, 1000);
    }

    protected void onTick() {}

    // ---------- Helper factories ----------

    protected TextView text(CharSequence s, float size, int color, Typeface tf) {
        return Ui.text(act, s, size, color, tf);
    }

    protected TextView title(CharSequence s, float size, int color) {
        return Ui.title(act, s, size, color);
    }

    protected TextView body(CharSequence s, float size, int color) {
        return Ui.body(act, s, size, color);
    }

    protected TextView medium(CharSequence s, float size, int color) {
        return Ui.medium(act, s, size, color);
    }

    protected TextView label(CharSequence s, float size, int color) {
        TextView tv = Ui.medium(act, s, size, color);
        tv.setLetterSpacing(0.12f);
        tv.setAllCaps(true);
        return tv;
    }

    protected View space(float h) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, Ui.u(h)));
        return v;
    }

    protected View hSpace(float w) {
        View v = new View(act);
        v.setLayoutParams(new LinearLayout.LayoutParams(Ui.u(w), 1));
        return v;
    }

    /** Rounded pressable button with optional icon. */
    protected LinearLayout button(String label, int iconRes, boolean primary, View.OnClickListener onClick) {
        LinearLayout b = Ui.row(act);
        b.setGravity(Gravity.CENTER);
        b.setClickable(true);
        b.setFocusable(true);
        int fill = primary ? th.accent : th.card2;
        int stroke = primary ? th.accent : th.cardStroke;
        int fg = primary ? Ui.contrastText(th.accent) : th.text;
        b.setBackground(Ui.ripple(Ui.roundStroke(fill, 14f, stroke, 1.2f), primary ? th.accentAlpha(70) : th.accentAlpha(60)));
        int ph = Ui.u(16f), pv = Ui.u(11f);
        b.setPadding(ph, pv, ph, pv);
        if (iconRes != 0) {
            ImageView iv = Ui.icon(act, iconRes, fg, 18f);
            b.addView(iv);
            b.addView(hSpace(8f));
        }
        TextView tv = Ui.medium(act, label, 15f, fg);
        tv.setSingleLine(true);
        b.addView(tv);
        if (onClick != null) b.setOnClickListener(onClick);
        return b;
    }

    protected LinearLayout.LayoutParams btnLp(LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(Ui.u(l), Ui.u(t), Ui.u(r), Ui.u(b));
        return p;
    }

    protected LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    protected LinearLayout.LayoutParams matchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    protected String carDisplayName() {
        if (!prefs.customPhotoUri().isEmpty()) {
            String n = prefs.customCarName();
            return n == null || n.isEmpty() ? "Custom Build" : n;
        }
        return VehicleLibrary.get(prefs.vehicleId()).name;
    }

    protected Vehicle currentVehicle() {
        return VehicleLibrary.get(prefs.vehicleId());
    }

    /** Apply current car selection (vector or custom photo) to a StudioCarView. */
    protected void applyCarTo(com.carlauncher.home.views.StudioCarView view) {
        view.setTheme(th);
        view.setLightSpots(prefs.lightSpots());
        Bitmap custom = CarBitmaps.loadFromPrefs(act, prefs, 1400);
        if (custom != null) {
            view.setCustomBitmap(custom);
        } else {
            view.setCustomBitmap(null);
            view.setCar(currentVehicle(), prefs.paint(), prefs.rim(), prefs.plateText(), prefs.plateProvince());
        }
    }

    protected int color(String hex) {
        try { return android.graphics.Color.parseColor(hex); } catch (Exception e) { return th.text; }
    }

    /** Common screen root with gradient background. */
    protected LinearLayout baseRoot() {
        LinearLayout root = Ui.col(act);
        root.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{th.bg0, th.bg1}));
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return root;
    }

    /** Simple top header bar with back button (goes home), title and optional right view. */
    protected LinearLayout header(String titleText, View rightView) {
        return header(titleText, rightView, null);
    }

    /** Header bar with a custom back action (for sub-screens that return to their parent list). */
    protected LinearLayout header(String titleText, View rightView, final Runnable onBack) {
        LinearLayout row = Ui.row(act);
        row.setPadding(Ui.u(20f), Ui.u(14f), Ui.u(20f), Ui.u(8f));
        int backIcon = R.drawable.ic_chevron_left;
        LinearLayout back = Ui.row(act);
        back.setGravity(Gravity.CENTER);
        back.setClickable(true);
        back.setFocusable(true);
        back.setBackground(Ui.ripple(Ui.roundStroke(th.card, 12f, th.cardStroke, 1f), th.accentAlpha(60)));
        back.setPadding(Ui.u(9f), Ui.u(9f), Ui.u(9f), Ui.u(9f));
        back.addView(Ui.icon(act, backIcon, th.text, 20f));
        back.setOnClickListener(v -> { if (onBack != null) onBack.run(); else act.goHome(); });
        row.addView(back);
        row.addView(hSpace(12f));
        TextView t = title(titleText, 24f, th.text);
        t.setSingleLine(true);
        t.setLetterSpacing(0.02f);
        Ui.fitText(t, 24f, 15f, Ui.screenW * 0.62f);
        row.addView(t);
        row.addView(Ui.spacer(act));
        if (rightView != null) row.addView(rightView);
        return row;
    }

    /** Section header text with accent bar. */
    protected LinearLayout sectionHeader(String text) {
        LinearLayout row = Ui.row(act);
        View bar = new View(act);
        bar.setBackground(Ui.round(th.accent, 3f));
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(Ui.u(4f), Ui.u(16f));
        bar.setLayoutParams(blp);
        row.addView(bar);
        row.addView(hSpace(8f));
        row.addView(label(text, 13f, th.accent));
        return row;
    }

    protected void setBg(View v, Drawable d) { v.setBackground(d); }
}
