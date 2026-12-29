package com.carlauncher.home.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.carlauncher.home.core.Theme;

/**
 * Meeru ignition badge: glowing ring, line-of-light sweep and "M" emblem drawn with Canvas.
 * Used on the welcome ritual, onboarding and settings header.
 */
public class BadgeView extends View {
    private Theme theme;
    private float level = 1f;       // 0..1 ignition intensity
    private float sweep = 0f;       // 0..1 line of light progress
    private float spin = 0f;
    private ValueAnimator anim;
    private ValueAnimator idleSpin;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();

    public BadgeView(Context c) {
        super(c);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeCap(Paint.Cap.ROUND);
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    public void setTheme(Theme t) { this.theme = t; invalidate(); }
    public void setLevel(float l) { this.level = Math.max(0f, Math.min(1f, l)); invalidate(); }
    public float level() { return level; }

    /** Play the ignition sequence: ring lights up, line of light sweeps around, emblem ignites. */
    public void ignite(long durationMs, Runnable onEnd) {
        stop();
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(durationMs);
        anim.setInterpolator(new DecelerateInterpolator(1.4f));
        anim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            sweep = Math.min(1f, t * 1.5f);
            spin = t * 220f;
            level = Math.max(0f, Math.min(1f, (t - 0.18f) * 1.9f));
            invalidate();
        });
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled = false;
            @Override public void onAnimationCancel(android.animation.Animator a) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator a) {
                if (!cancelled && onEnd != null) onEnd.run();
            }
        });
        anim.start();
    }

    /** Gentle breathing pulse for idle states. */
    public void startIdlePulse() {
        stop();
        idleSpin = ValueAnimator.ofFloat(0f, 1f);
        idleSpin.setDuration(3600);
        idleSpin.setRepeatCount(ValueAnimator.INFINITE);
        idleSpin.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            spin = t * 360f;
            invalidate();
        });
        idleSpin.start();
    }

    public void stop() {
        if (anim != null) { anim.cancel(); anim = null; }
        if (idleSpin != null) { idleSpin.cancel(); idleSpin = null; }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float radius = Math.min(w, h) * 0.5f;
        int accent = theme != null ? theme.accent : 0xFFFF3B4E;
        int glow = theme != null ? theme.accentGlow : 0xFFFF7A88;
        int deep = theme != null ? theme.accentDeep : 0xFF2A0A0F;
        int text = theme != null ? theme.text : 0xFFF2F5FA;

        // Back glow
        if (level > 0.01f) {
            p.setShader(new RadialGradient(cx, cy, radius,
                    new int[]{Theme.withAlpha(glow, (int) (110 * level)), Theme.withAlpha(accent, (int) (46 * level)), 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, p);
            p.setShader(null);
        }

        // Badge disc
        float discR = radius * 0.72f;
        p.setShader(new RadialGradient(cx - discR * 0.25f, cy - discR * 0.3f, discR * 1.6f,
                new int[]{Theme.mix(deep, accent, 0.30f * level + 0.08f), deep, Theme.darken(deep, 0.45f)},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, discR, p);
        p.setShader(null);

        // Metallic rim
        ps.setStrokeWidth(Math.max(2f, radius * 0.045f));
        ps.setShader(new LinearGradient(cx - discR, cy - discR, cx + discR, cy + discR,
                new int[]{0xFFF4F7FB, 0xFF8C97A6, Theme.mix(0xFF3C4450, accent, 0.5f * level), 0xFFD9E1EC},
                new float[]{0f, 0.38f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, discR, ps);

        // Outer progress arc (line of light)
        ps.setShader(null);
        float arcR = radius * 0.88f;
        ps.setStrokeWidth(Math.max(2f, radius * 0.032f));
        ps.setColor(Theme.withAlpha(accent, 40));
        r.set(cx - arcR, cy - arcR, cx + arcR, cy + arcR);
        canvas.drawArc(r, 0, 360, false, ps);
        if (sweep > 0.005f) {
            ps.setColor(glow);
            canvas.save();
            canvas.rotate(-90f, cx, cy);
            canvas.drawArc(r, 0, 360f * sweep, false, ps);
            canvas.restore();
            // Travelling dot at the head of the line of light
            double ang = Math.toRadians(-90f + 360f * sweep);
            float dx = cx + (float) Math.cos(ang) * arcR;
            float dy = cy + (float) Math.sin(ang) * arcR;
            p.setShader(new RadialGradient(dx, dy, radius * 0.26f,
                    new int[]{0xFFFFFFFF, Theme.withAlpha(glow, 170), 0x00FFFFFF},
                    new float[]{0f, 0.3f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(dx, dy, radius * 0.26f, p);
            p.setShader(null);
        }

        // Orbit ticks
        ps.setStrokeWidth(Math.max(1.5f, radius * 0.018f));
        for (int i = 0; i < 36; i++) {
            ps.setColor(Theme.withAlpha(text, i % 3 == 0 ? 70 : 28));
            canvas.save();
            canvas.rotate(spin + i * 10f, cx, cy);
            canvas.drawLine(cx, cy - radius * 0.985f, cx, cy - (i % 3 == 0 ? radius * 0.94f : radius * 0.965f), ps);
            canvas.restore();
        }

        // "M" emblem (Meeru monogram)
        drawEmblem(canvas, cx, cy + discR * 0.02f, discR * 0.62f, accent, glow, text, level);
    }

    /** Draw the Meeru "M" emblem: two chrome pillars with a speed-line centre and a dot. */
    public static void drawEmblem(Canvas canvas, float cx, float cy, float s, int accent, int glow, int text, float level) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setStrokeWidth(s * 0.30f);
        p.setShader(new LinearGradient(cx - s, cy - s, cx + s, cy + s,
                new int[]{Theme.lighten(text, 0.45f), text, Theme.mix(text, accent, 0.55f + 0.35f * level)},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        Path m = new Path();
        float left = cx - s * 0.78f, right = cx + s * 0.78f;
        float top = cy - s * 0.62f, bottom = cy + s * 0.62f;
        m.moveTo(left, bottom);
        m.lineTo(left, top);
        m.lineTo(cx, cy + s * 0.10f);
        m.lineTo(right, top);
        m.lineTo(right, bottom);
        canvas.drawPath(m, p);
        // Accent dot under the V (ignition spark)
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(Theme.mix(glow, accent, 0.3f));
        p.setAlpha((int) (255 * Math.max(0.25f, level)));
        canvas.drawCircle(cx, cy + s * 0.42f, s * 0.13f, p);
    }
}
