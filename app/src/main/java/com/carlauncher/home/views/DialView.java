package com.carlauncher.home.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.carlauncher.home.core.Theme;

/**
 * Circular instrument dial (speedometer / tachometer / trip) drawn with Canvas.
 * Null values render as "—" with the needle at rest (never fabricated).
 */
public class DialView extends View {
    private Theme theme;
    private String label = "SPEED";
    private String unit = "km/h";
    private float min = 0f, max = 220f;
    private float redlineStart = 0.82f; // fraction of range, <=0 disables
    private float value = 0f;
    private boolean hasValue = false;
    private float displayValue = 0f;
    private int decimals = 0;
    private float startAngle = 135f, sweepAngle = 270f;
    private ValueAnimator anim;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    public DialView(Context c) {
        super(c);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeCap(Paint.Cap.ROUND);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setTheme(Theme t) { theme = t; invalidate(); }
    public void configure(String label, String unit, float min, float max, float redlineStart, int decimals) {
        this.label = label; this.unit = unit; this.min = min; this.max = max;
        this.redlineStart = redlineStart; this.decimals = decimals;
        invalidate();
    }

    /** Set numeric value, or NaN/null to show unreported state. */
    public void setValue(Float v) {
        if (v == null || Float.isNaN(v)) {
            hasValue = false;
            value = min;
            if (anim != null) { anim.cancel(); anim = null; }
            displayValue = min;
            invalidate();
            return;
        }
        hasValue = true;
        float target = Math.max(min, Math.min(max, v));
        value = target;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(displayValue, target);
        anim.setDuration(320);
        anim.setInterpolator(new DecelerateInterpolator(1.5f));
        anim.addUpdateListener(a -> {
            displayValue = (Float) a.getAnimatedValue();
            invalidate();
        });
        anim.start();
    }

    public void snap(Float v) {
        if (v == null || Float.isNaN(v)) { hasValue = false; displayValue = min; value = min; }
        else { hasValue = true; value = Math.max(min, Math.min(max, v)); displayValue = value; }
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.cancel();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float radius = Math.min(w, h) * 0.5f;
        int accent = theme != null ? theme.accent : 0xFFFF3B4E;
        int glow = theme != null ? theme.accentGlow : 0xFFFF7A88;
        int text = theme != null ? theme.text : 0xFFF2F5FA;
        int dim = theme != null ? theme.textDim : 0xFF9BA8BA;
        int danger = theme != null ? theme.danger : 0xFFFF4658;
        int card = theme != null ? theme.card : 0xFF111823;
        int stroke = theme != null ? theme.cardStroke : 0xFF1F2B3C;
        boolean night = theme == null || theme.night;

        float frac = (displayValue - min) / Math.max(0.0001f, max - min);
        frac = Math.max(0f, Math.min(1f, frac));
        boolean red = redlineStart > 0 && hasValue && frac >= redlineStart;
        int live = red ? danger : accent;

        // Face
        p.setShader(new RadialGradient(cx - radius * 0.22f, cy - radius * 0.28f, radius * 1.5f,
                new int[]{night ? Theme.mix(card, 0xFF2A3648, 0.55f) : 0xFFFFFFFF, card, night ? Theme.darken(card, 0.45f) : 0xFFE7ECF3},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.94f, p);
        p.setShader(null);
        ps.setStrokeWidth(Math.max(1.5f, radius * 0.02f));
        ps.setColor(stroke);
        canvas.drawCircle(cx, cy, radius * 0.94f, ps);

        // Soft accent glow when at redline / live
        if (hasValue && frac > 0.02f) {
            p.setShader(new RadialGradient(cx, cy, radius * 0.9f,
                    new int[]{Theme.withAlpha(live, 0), Theme.withAlpha(live, (int) (36 * frac)), Theme.withAlpha(live, (int) (70 * frac))},
                    new float[]{0.55f, 0.86f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius * 0.9f, p);
            p.setShader(null);
        }

        float trackR = radius * 0.72f;
        arcRect.set(cx - trackR, cy - trackR, cx + trackR, cy + trackR);
        float sw = Math.max(4f, radius * 0.085f);
        ps.setStrokeWidth(sw);
        ps.setStrokeCap(Paint.Cap.BUTT);

        // Track
        ps.setColor(Theme.withAlpha(dim, 46));
        canvas.drawArc(arcRect, startAngle, sweepAngle, false, ps);

        // Redline zone
        if (redlineStart > 0f && redlineStart < 1f) {
            ps.setColor(Theme.withAlpha(danger, 110));
            canvas.drawArc(arcRect, startAngle + sweepAngle * redlineStart, sweepAngle * (1f - redlineStart), false, ps);
        }

        // Value arc
        if (hasValue && frac > 0.002f) {
            ps.setColor(live);
            canvas.drawArc(arcRect, startAngle, sweepAngle * frac, false, ps);
            // tip dot
            double tipAng = Math.toRadians(startAngle + sweepAngle * frac);
            float tx = cx + (float) Math.cos(tipAng) * trackR;
            float ty = cy + (float) Math.sin(tipAng) * trackR;
            p.setShader(new RadialGradient(tx, ty, radius * 0.16f, new int[]{0xFFFFFFFF, Theme.withAlpha(glow, 150), 0x00FFFFFF}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(tx, ty, radius * 0.16f, p);
            p.setShader(null);
        }

        // Major/minor ticks
        int major = 11;
        for (int i = 0; i <= major * 2; i++) {
            boolean isMajor = i % 2 == 0;
            double a = Math.toRadians(startAngle + sweepAngle * (i / (float) (major * 2)));
            float inner = radius * (isMajor ? 0.60f : 0.635f);
            float outer = radius * 0.665f;
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float f = i / (float) (major * 2);
            boolean tickRed = redlineStart > 0 && f >= redlineStart;
            ps.setColor(tickRed ? Theme.withAlpha(danger, 220) : Theme.withAlpha(text, isMajor ? 170 : 70));
            ps.setStrokeWidth(isMajor ? Math.max(2f, radius * 0.026f) : Math.max(1.2f, radius * 0.014f));
            canvas.drawLine(cx + cs * inner, cy + sn * inner, cx + cs * outer, cy + sn * outer, ps);
        }

        // Scale numbers
        int labels = 6;
        pt.setTextSize(radius * 0.105f);
        pt.setColor(Theme.withAlpha(dim, 220));
        for (int i = 0; i <= labels; i++) {
            float f = i / (float) labels;
            double a = Math.toRadians(startAngle + sweepAngle * f);
            float lr = radius * 0.50f;
            float lx = cx + (float) Math.cos(a) * lr;
            float ly = cy + (float) Math.sin(a) * lr;
            float lv = min + (max - min) * f;
            String s = Math.abs(lv) >= 100 || lv == Math.round(lv) ? String.valueOf(Math.round(lv)) : String.format(java.util.Locale.US, "%.1f", lv);
            Paint.FontMetrics fm = pt.getFontMetrics();
            canvas.drawText(s, lx, ly - (fm.ascent + fm.descent) / 2f, pt);
        }

        // Needle
        double na = Math.toRadians(startAngle + sweepAngle * (hasValue ? frac : 0f));
        float ncs = (float) Math.cos(na), nsn = (float) Math.sin(na);
        ps.setStrokeCap(Paint.Cap.ROUND);
        ps.setStrokeWidth(Math.max(2.5f, radius * 0.035f));
        ps.setColor(hasValue ? Theme.lighten(live, 0.2f) : Theme.withAlpha(dim, 120));
        float nBase = radius * 0.10f, nTip = radius * 0.55f;
        canvas.drawLine(cx - ncs * nBase, cy - nsn * nBase, cx + ncs * nTip, cy + nsn * nTip, ps);
        p.setColor(card);
        canvas.drawCircle(cx, cy, radius * 0.105f, p);
        p.setColor(hasValue ? live : dim);
        canvas.drawCircle(cx, cy, radius * 0.055f, p);

        // Value readout (below centre)
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        pt.setTextSize(radius * 0.30f);
        pt.setColor(hasValue ? text : Theme.withAlpha(dim, 170));
        String val = hasValue ? String.format(java.util.Locale.US, "%." + decimals + "f", displayValue) : "—";
        canvas.drawText(val, cx, cy + radius * 0.50f, pt);
        // Unit + label
        pt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pt.setTextSize(radius * 0.095f);
        pt.setColor(dim);
        canvas.drawText(unit, cx, cy + radius * 0.635f, pt);
        pt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        pt.setTextSize(radius * 0.085f);
        pt.setColor(hasValue ? Theme.withAlpha(live, 235) : Theme.withAlpha(dim, 170));
        pt.setLetterSpacing(0.14f);
        canvas.drawText(label, cx, cy - radius * 0.24f, pt);
        pt.setLetterSpacing(0f);
    }
}
