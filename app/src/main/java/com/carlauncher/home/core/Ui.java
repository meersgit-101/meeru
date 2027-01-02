package com.carlauncher.home.core;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Density-independent + resolution-adaptive UI helpers for car headunits (1024x600, 1280x720, 1920x720, 1920x1080, portrait). */
public class Ui {
    public static float density = 1f;
    public static float unit = 1f;
    public static int screenW = 1280, screenH = 720;
    public static boolean landscape = true;
    public static boolean ultrawide = false;
    public static boolean portrait = false;

    public static Typeface TF, TF_MED, TF_BOLD, TF_LIGHT, TF_COND, TF_COND_BOLD;

    public static void init(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        density = Math.max(0.75f, dm.density);
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        if (screenW <= 0 || screenH <= 0) { screenW = 1280; screenH = 720; }
        float minDim = Math.min(screenW, screenH);
        float maxDim = Math.max(screenW, screenH);
        // Scale by both physical-like density and resolution so mdpi 1280x720 units stay readable.
        unit = Math.max(density * 0.92f, Math.min(maxDim / 1024f, minDim / 576f));
        // Never let portrait phones shrink below 0.9
        if (unit < 0.9f) unit = 0.9f;
        landscape = screenW >= screenH;
        portrait = !landscape;
        ultrawide = landscape && (screenW / (float) screenH) >= 2.15f;

        TF = Typeface.create("sans-serif", Typeface.NORMAL);
        TF_MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        TF_BOLD = Typeface.create("sans-serif", Typeface.BOLD);
        TF_LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
        TF_COND = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
        TF_COND_BOLD = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    }

    public static int u(float v) { return Math.round(v * unit); }
    public static float uf(float v) { return v * unit; }

    public static int dp(float v) { return u(v); }

    public static TextView text(Context c, CharSequence s, float size, int color, Typeface tf) {
        TextView tv = new TextView(c);
        tv.setText(s);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(size));
        tv.setTypeface(tf != null ? tf : TF);
        tv.setIncludeFontPadding(false);
        tv.setLineSpacing(uf(2f), 1.0f);
        return tv;
    }

    public static TextView title(Context c, CharSequence s, float size, int color) {
        return text(c, s, size, color, TF_COND_BOLD);
    }

    public static TextView body(Context c, CharSequence s, float size, int color) {
        return text(c, s, size, color, TF);
    }

    public static TextView medium(Context c, CharSequence s, float size, int color) {
        return text(c, s, size, color, TF_MED);
    }

    public static GradientDrawable round(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(uf(radius));
        return g;
    }

    public static GradientDrawable roundStroke(int fill, float radius, int strokeColor, float strokeW) {
        GradientDrawable g = round(fill, radius);
        g.setStroke(Math.max(1, u(strokeW)), strokeColor);
        return g;
    }

    public static GradientDrawable roundStrokePx(int fill, float radiusPx, int strokeColor, float strokePx) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        g.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        return g;
    }

    public static GradientDrawable gradient(int top, int bottom, float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, bottom});
        g.setShape(GradientDrawable.RECTANGLE);
        g.setCornerRadius(uf(radius));
        return g;
    }

    public static GradientDrawable gradientStroke(int top, int bottom, float radius, int strokeColor, float strokeW) {
        GradientDrawable g = gradient(top, bottom, radius);
        g.setStroke(Math.max(1, u(strokeW)), strokeColor);
        return g;
    }

    /** Glass card: semi-transparent fill with a thin lighter rim, so the gradient bg shows through. */
    public static GradientDrawable glass(int fill, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.RECTANGLE);
        g.setColor(fill);
        g.setCornerRadius(uf(radius));
        return g;
    }

    public static GradientDrawable glassStroke(int fill, float radius, int strokeColor, float strokeW) {
        GradientDrawable g = glass(fill, radius);
        g.setStroke(Math.max(1, u(strokeW)), strokeColor);
        return g;
    }

    /** Dark gradient background behind widgets so glass transparency/mirror effect reads clearly. */
    public static GradientDrawable darkGradientBg() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF0A121E, 0xFF050A12, 0xFF02050A});
    }

    public static Drawable ripple(Drawable content, int rippleColor) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static View card(Context c, Theme th, float radius) {
        View v = new View(c);
        v.setBackground(roundStroke(th.card, radius, th.cardStroke, 1f));
        return v;
    }

    /** Card container with padding. */
    public static LinearLayout cardBox(Context c, Theme th, float radius, float pad) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundStroke(th.card, radius, th.cardStroke, 1f));
        int p = u(pad);
        box.setPadding(p, p, p, p);
        return box;
    }

    public static void setMargins(View v, int l, int t, int r, int b) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ((ViewGroup.MarginLayoutParams) lp).setMargins(l, t, r, b);
            v.setLayoutParams(lp);
        }
    }

    public static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    public static LinearLayout.LayoutParams lpW(float weight) {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, weight);
    }

    public static LinearLayout.LayoutParams lpWH(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w, h, weight);
    }

    public static LinearLayout.LayoutParams lpMatchWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpWrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static LinearLayout.LayoutParams lpWrap(int gravity) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.gravity = gravity;
        return p;
    }

    public static LinearLayout.LayoutParams marg(LinearLayout.LayoutParams p, int l, int t, int r, int b) {
        p.setMargins(l, t, r, b);
        return p;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout col(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static View spacer(Context c) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        return v;
    }

    public static View vSpace(Context c, float widthDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(u(widthDp), 1));
        return v;
    }

    public static View hSpace(Context c, float heightDp) {
        View v = new View(c);
        v.setLayoutParams(new LinearLayout.LayoutParams(1, u(heightDp)));
        return v;
    }

    public static ImageView icon(Context c, int res, int tint, float sizeDp) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int s = u(sizeDp);
        iv.setLayoutParams(new LinearLayout.LayoutParams(s, s));
        return iv;
    }

    public static ImageView iconPx(Context c, int res, int tint, int sizePx) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(res);
        iv.setColorFilter(tint);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return iv;
    }

    public static TextView pill(Context c, CharSequence s, int bg, int fg, float sizeDp, float padH, float padV) {
        TextView tv = text(c, s, sizeDp, fg, TF_MED);
        tv.setBackground(round(bg, 999f));
        int ph = u(padH), pv = u(padV);
        tv.setPadding(ph, pv, ph, pv);
        tv.setSingleLine(true);
        return tv;
    }

    public static TextView chip(Context c, CharSequence s, boolean selected, Theme th, float sizeDp) {
        TextView tv = text(c, s, sizeDp, selected ? th.accent : th.textDim, selected ? TF_BOLD : TF_MED);
        if (selected) {
            tv.setBackground(roundStroke(th.accentAlpha(38), 999f, th.accent, 1.3f));
        } else {
            tv.setBackground(roundStroke(th.card2, 999f, th.cardStroke, 1f));
        }
        int ph = u(12f), pv = u(6.5f);
        tv.setPadding(ph, pv, ph, pv);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER);
        tv.setClickable(true);
        tv.setFocusable(true);
        Drawable bg = tv.getBackground();
        tv.setBackground(ripple(bg, th.accentAlpha(60)));
        return tv;
    }

    public static void toast(Context c, String msg) {
        if (c != null) Toast.makeText(c, msg, Toast.LENGTH_SHORT).show();
    }

    public static void setVisible(View v, boolean visible) {
        if (v != null) v.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : 0;
    }

    public static void edgeToEdgeFullscreen(Activity a) {
        View d = a.getWindow().getDecorView();
        d.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    /**
     * Responsive text: shrink the text size from maxDp down to minDp so the current text fits in
     * availPx pixels (measured with the TextView's own typeface). Works on every API level.
     */
    public static void fitText(TextView tv, float maxDp, float minDp, float availPx) {
        if (tv == null) return;
        float avail = availPx > 0f ? availPx : screenW * 0.8f;
        CharSequence cs = tv.getText();
        String s = cs == null ? "" : cs.toString();
        if (s.isEmpty()) { tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, uf(maxDp)); return; }
        android.graphics.Paint paint = new android.graphics.Paint(tv.getPaint());
        float sizePx = uf(maxDp);
        paint.setTextSize(sizePx);
        float w = paint.measureText(s) + tv.getLetterSpacing() * s.length() * sizePx;
        if (w > avail && w > 0f) sizePx = sizePx * (avail / w) * 0.97f;
        sizePx = Math.max(uf(minDp), Math.min(uf(maxDp), sizePx));
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, sizePx);
    }

    /** Fit text to a fraction of the screen width (portrait/landscape/ultrawide aware). */
    public static void fitWidth(TextView tv, float maxDp, float minDp, float widthFraction) {
        fitText(tv, maxDp, minDp, screenW * widthFraction);
    }

    public static void setFitText(TextView tv, CharSequence s, float maxDp, float minDp, float availPx) {
        if (tv == null) return;
        tv.setText(s);
        fitText(tv, maxDp, minDp, availPx);
    }

    public static void setFitWidth(TextView tv, CharSequence s, float maxDp, float minDp, float widthFraction) {
        if (tv == null) return;
        tv.setText(s);
        fitWidth(tv, maxDp, minDp, widthFraction);
    }

    /** Platform auto-size (API 26+) as a safety net for multi-line / dynamic labels; no-op on older APIs. */
    public static void autoSize(TextView tv, float minDp, float maxDp) {
        if (tv == null || Build.VERSION.SDK_INT < 26) return;
        try {
            tv.setAutoSizeTextTypeUniformWithConfiguration(
                    Math.max(1, Math.round(uf(minDp))), Math.max(1, Math.round(uf(maxDp))), 1, TypedValue.COMPLEX_UNIT_PX);
        } catch (Throwable ignored) {}
    }

    public static CharSequence ellipsize(CharSequence s, int max) {
        if (s == null) return "";
        return s.length() > max ? TextUtils.concat(s.subSequence(0, Math.max(0, max - 1)), "…") : s;
    }

    public static int blendOnSurface(int color, int surface) {
        return Theme.mix(surface, color, 1f);
    }

    public static int alphaColor(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (color & 0x00FFFFFF) | (a << 24);
    }

    public static boolean isDarkColor(int color) {
        return Color.red(color) * 0.299f + Color.green(color) * 0.587f + Color.blue(color) * 0.114f < 140f;
    }

    public static int contrastText(int bg) {
        return isDarkColor(bg) ? 0xFFFFFFFF : 0xFF111111;
    }

    public static int lighter(int c, float f) { return Theme.lighten(c, f); }
    public static int darker(int c, float f) { return Theme.darken(c, f); }

    public static boolean hasImmersiveFlag() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT;
    }
}
