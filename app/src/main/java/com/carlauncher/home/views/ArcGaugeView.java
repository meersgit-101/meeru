package com.carlauncher.home.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import java.util.Locale;

/**
 * Sport Mode arc gauge (reference: blue gradient arc with a glowing tip, inner scale ticks and a large
 * numeric readout). Values are never fabricated: a null value renders "—" with only the dark track.
 */
public class ArcGaugeView extends View {
    private static final int BLUE_DEEP = 0xFF1D5CFF;
    private static final int BLUE_MID = 0xFF39A8FF;
    private static final int BLUE_LIGHT = 0xFF9BE4FF;
    private static final int TRACK = 0xFF1C222B;
    private static final int TICK = 0xFF9AA5B4;
    private static final int READOUT = 0xFFF5F8FC;
    private static final float START_ANGLE = 135f;
    private static final float SWEEP = 270f;

    private float min = 0f, max = 240f, valueDivisor = 1f, labelStep = 40f;
    private int minorPerMajor = 2;
    private int decimals = 0;
    private String unit = "KM/H", sub = "";
    private Float lastRaw = null;
    private float displayValue = 0f;
    private boolean hasValue = false;
    private ValueAnimator anim;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arcRect = new RectF();

    public ArcGaugeView(Context c) {
        super(c);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeCap(Paint.Cap.ROUND);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public void configure(float min, float max, float valueDivisor, float labelStep, int minorPerMajor,
                          int decimals, String unit, String sub) {
        this.min = min; this.max = max; this.valueDivisor = valueDivisor; this.labelStep = labelStep;
        this.minorPerMajor = Math.max(1, minorPerMajor); this.decimals = decimals;
        this.unit = unit == null ? "" : unit; this.sub = sub == null ? "" : sub;
        invalidate();
    }

    /** Set raw value (speed km/h or rpm); null / NaN shows the unreported "—" state. */
    public void setValue(Float raw) {
        if (raw == null || Float.isNaN(raw)) {
            hasValue = false;
            lastRaw = null;
            if (anim != null) { anim.cancel(); anim = null; }
            displayValue = min;
            invalidate();
            return;
        }
        float gauge = raw / Math.max(0.0001f, valueDivisor);
        float target = Math.max(min, Math.min(max, gauge));
        boolean wasNull = !hasValue;
        hasValue = true;
        lastRaw = raw;
        if (wasNull) displayValue = target;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(displayValue, target);
        anim.setDuration(280);
        anim.setInterpolator(new DecelerateInterpolator(1.5f));
        anim.addUpdateListener(a -> { displayValue = (Float) a.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    public void snap(Float raw) {
        if (raw == null || Float.isNaN(raw)) {
            hasValue = false; lastRaw = null; displayValue = min;
        } else {
            float gauge = raw / Math.max(0.0001f, valueDivisor);
            displayValue = Math.max(min, Math.min(max, gauge));
            hasValue = true; lastRaw = raw;
        }
        invalidate();
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (anim != null) anim.cancel();
    }

    private static int blend(int a, int b, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return 0xFF000000 | ((int) (ar + (br - ar) * t) << 16) | ((int) (ag + (bg - ag) * t) << 8) | (int) (ab + (bb - ab) * t);
    }

    private static int arcColorAt(float t) {
        t = Math.max(0f, Math.min(1f, t));
        if (t < 0.55f) return blend(BLUE_DEEP, BLUE_MID, t / 0.55f);
        return blend(BLUE_MID, BLUE_LIGHT, (t - 0.55f) / 0.45f);
    }

    private Shader arcShader(float cx, float cy) {
        // Map gauge progress t (0..1) to SweepGradient positions (SweepGradient starts at 3 o'clock, 0°).
        float posStart = (START_ANGLE % 360f) / 360f;                       // 0.375
        float posMid = ((START_ANGLE + SWEEP * 0.5f) % 360f) / 360f;         // 0.75
        float posEnd = ((START_ANGLE + SWEEP) % 360f) / 360f;                // 0.125
        // Sorted positions: 0, posEnd(0.125), posStart(0.375), posMid(0.75), 1
        int cWrap = arcColorAt((360f + posEnd * 360f - START_ANGLE) / SWEEP); // colour at angle 0°
        return new SweepGradient(cx, cy,
                new int[]{cWrap, arcColorAt(1f), arcColorAt(0f), arcColorAt(0.5f), cWrap},
                new float[]{0f, posEnd, posStart, posMid, 1f});
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float radius = Math.min(w, h) * 0.5f;
        float trackR = radius * 0.80f;
        float sw = Math.max(6f, radius * 0.072f);
        arcRect.set(cx - trackR, cy - trackR, cx + trackR, cy + trackR);

        // Track (full sweep)
        ps.setShader(null);
        ps.setStrokeCap(Paint.Cap.ROUND);
        ps.setStrokeWidth(sw);
        ps.setColor(TRACK);
        canvas.drawArc(arcRect, START_ANGLE, SWEEP, false, ps);

        float frac = (displayValue - min) / Math.max(0.0001f, max - min);
        frac = Math.max(0f, Math.min(1f, frac));

        if (hasValue && frac > 0.004f) {
            float sweep = SWEEP * frac;
            // Outer glow layers
            ps.setColor(0x1A39A8FF);
            ps.setStrokeWidth(sw * 2.6f);
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, ps);
            ps.setColor(0x4239A8FF);
            ps.setStrokeWidth(sw * 1.65f);
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, ps);
            // Gradient active arc
            ps.setStrokeWidth(sw);
            ps.setShader(arcShader(cx, cy));
            canvas.drawArc(arcRect, START_ANGLE, sweep, false, ps);
            ps.setShader(null);

            // Glowing tip dot
            double endAng = Math.toRadians(START_ANGLE + sweep);
            float tx = cx + (float) Math.cos(endAng) * trackR;
            float ty = cy + (float) Math.sin(endAng) * trackR;
            float glowR = sw * 2.4f;
            p.setShader(new RadialGradient(tx, ty, glowR,
                    new int[]{0xFFFFFFFF, 0xCC9BE4FF, 0x4439A8FF, 0x00000000},
                    new float[]{0f, 0.24f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(tx, ty, glowR, p);
            p.setShader(null);
            p.setColor(0xFFFFFFFF);
            canvas.drawCircle(tx, ty, sw * 0.42f, p);
        }

        // ---- Ticks + scale labels ----
        int majors = Math.max(1, Math.round((max - min) / Math.max(0.0001f, labelStep)));
        int total = majors * minorPerMajor;
        float tickInner = trackR - sw * 2.05f;   // inner end of major tick
        float tickOuter = trackR - sw * 1.10f;   // outer end (just inside the arc)
        pt.setTextSize(radius * 0.105f);
        for (int i = 0; i <= total; i++) {
            boolean major = i % minorPerMajor == 0;
            float t = i / (float) total;
            double a = Math.toRadians(START_ANGLE + SWEEP * t);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float inner = major ? tickInner : tickOuter - (tickOuter - tickInner) * 0.45f;
            ps.setShader(null);
            ps.setColor(major ? 0xD0DDE6F2 : 0x669AA5B4);
            ps.setStrokeWidth(major ? Math.max(2f, radius * 0.024f) : Math.max(1.4f, radius * 0.013f));
            ps.setStrokeCap(Paint.Cap.ROUND);
            canvas.drawLine(cx + cs * inner, cy + sn * inner, cx + cs * tickOuter, cy + sn * tickOuter, ps);
            if (major) {
                float lr = trackR - sw * 3.45f;
                float lx = cx + cs * lr, ly = cy + sn * lr;
                float lv = min + (max - min) * t;
                String label = Math.abs(lv - Math.round(lv)) < 0.01f
                        ? String.valueOf(Math.round(lv))
                        : String.format(Locale.US, "%.1f", lv);
                pt.setColor(TICK);
                Paint.FontMetrics fm = pt.getFontMetrics();
                canvas.drawText(label, lx, ly - (fm.ascent + fm.descent) / 2f, pt);
            }
        }

        // ---- Centre readout ----
        pt.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        String text = hasValue ? String.format(Locale.US, "%." + decimals + "f", displayValue * valueDivisor) : "—";
        float sizeFactor = text.length() >= 4 ? 0.40f : text.length() == 3 ? 0.45f : 0.48f;
        pt.setTextSize(radius * sizeFactor);
        pt.setColor(hasValue ? READOUT : 0x889AA5B4);
        float numY = cy + radius * 0.06f;
        canvas.drawText(text, cx, numY, pt);

        pt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        pt.setTextSize(radius * 0.088f);
        pt.setColor(hasValue ? 0xCCB8C3D2 : 0x779AA5B4);
        canvas.drawText(unit, cx, cy + radius * 0.30f, pt);
        if (!sub.isEmpty()) {
            pt.setTextSize(radius * 0.075f);
            pt.setColor(0xAA9AA5B4);
            canvas.drawText(sub, cx, cy + radius * 0.435f, pt);
        }
    }
}
