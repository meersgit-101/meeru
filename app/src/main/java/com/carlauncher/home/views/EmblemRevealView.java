package com.carlauncher.home.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;

import com.carlauncher.home.core.Theme;

/**
 * Welcome ritual intro: a dark emblem illuminates, stretches into a horizontal line of light, then
 * dissolves so the studio car can appear. Progress phases:
 *   0.00–0.30  emblem fades in from dark and lights up
 *   0.34–0.60  emblem flattens/stretches into a wide line of light
 *   0.55–0.64  line of light at full brightness  (car reveal callback fires at 0.60)
 *   0.66–0.82  line fades away as the car + headlights take over
 */
public class EmblemRevealView extends View {
    private int accent = 0xFFFF3B4E;
    private int glow = 0xFFFF7A88;
    private float progress = 0f;
    private ValueAnimator anim;
    private boolean revealFired = false;
    private Runnable onReveal;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ps = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pt = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private Drawable brandDrawable;
    private String brandId = "";

    public EmblemRevealView(Context c) {
        super(c);
        ps.setStyle(Paint.Style.STROKE);
        ps.setStrokeCap(Paint.Cap.ROUND);
        pt.setTextAlign(Paint.Align.CENTER);
        pt.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
    }

    public void setTheme(Theme th) {
        if (th != null) { accent = th.accent; glow = th.accentGlow; }
        invalidate();
    }

    /**
     * Choose the manufacturer mark drawn during the intro (ids from BrandLogos.IDS).
     * An empty/unknown id keeps the default Meeru shield emblem.
     */
    public void setBrand(String id) {
        String wanted = id == null ? "" : id.trim();
        if (wanted.equals(brandId)) return;
        brandId = wanted;
        brandDrawable = null;
        if (!wanted.isEmpty()) {
            try {
                int res = getContext().getResources().getIdentifier("brand_" + wanted, "drawable", getContext().getPackageName());
                if (res != 0) {
                    Drawable d = getContext().getDrawable(res);
                    if (d != null) {
                        d = d.mutate();
                        brandDrawable = d;
                    }
                }
            } catch (Throwable ignored) {
                brandDrawable = null;
            }
        }
        invalidate();
    }

    public void setProgress(float p) {
        progress = Math.max(0f, Math.min(1f, p));
        invalidate();
    }

    public void cancel() {
        if (anim != null) { anim.cancel(); anim = null; }
    }

    /** Run the full sequence; onReveal fires once at 60% (time for the car to fade in with headlights). */
    public void play(long durationMs, Runnable onReveal) {
        cancel();
        this.onReveal = onReveal;
        revealFired = false;
        progress = 0f;
        anim = ValueAnimator.ofFloat(0f, 1f);
        anim.setDuration(Math.max(400, durationMs));
        anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a -> {
            progress = (Float) a.getAnimatedValue();
            invalidate();
            if (!revealFired && progress >= 0.60f) {
                revealFired = true;
                if (this.onReveal != null) this.onReveal.run();
            }
        });
        anim.start();
    }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    private static float smooth(float v) { v = clamp(v); return v * v * (3f - 2f * v); }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancel();
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        float cx = w / 2f, cy = h / 2f;
        float p0 = progress;

        // ---- Phase values ----
        float lightUp = smooth(p0 / 0.30f);
        float stretch = smooth((p0 - 0.34f) / 0.26f);
        float emblemAlpha = lightUp * (1f - clamp((p0 - 0.56f) / 0.10f));
        float lineIn = smooth((p0 - 0.55f) / 0.09f);
        float lineOut = 1f - smooth((p0 - 0.66f) / 0.16f);
        float lineAlpha = lineIn * lineOut;

        float baseH = Math.min(h * 0.46f, w * 0.22f);
        float maxW = w * 0.74f;
        float lineH = Math.max(3f, baseH * 0.035f);

        // ---- Ambient halo while the emblem/lines glow ----
        float haloAlpha = Math.max(lightUp * (1f - stretch) * 0.55f, lineAlpha);
        if (haloAlpha > 0.01f) {
            p.setShader(new RadialGradient(cx, cy, Math.max(w, h) * 0.55f,
                    new int[]{Theme.withAlpha(glow, (int) (90 * haloAlpha)), Theme.withAlpha(accent, (int) (32 * haloAlpha)), 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, Math.max(w, h) * 0.55f, p);
            p.setShader(null);
        }

        // ---- Emblem: rounded shield outline with an "H" inside ----
        if (emblemAlpha > 0.01f) {
            float scaleX = 1f + stretch * ((maxW / Math.max(1f, baseH)) - 1f) * 0.94f;
            float scaleY = 1f - stretch * 0.90f;
            canvas.save();
            canvas.scale(scaleX, scaleY, cx, cy);

            boolean lit = lightUp > 0.05f;
            int core = lit ? Theme.mix(0xFF3A4658, 0xFFFFFFFF, lightUp) : 0xFF3A4658;
            int a = Math.round(255 * emblemAlpha);

            if (brandDrawable != null) {
                // Official manufacturer mark (vector drawable), lit from dark grey to bright white.
                float half = baseH * 0.52f;
                if (lit) {
                    p.setShader(new RadialGradient(cx, cy, half * 1.7f,
                            new int[]{Theme.withAlpha(glow, Math.round(a * 0.30f * lightUp)),
                                    Theme.withAlpha(accent, Math.round(a * 0.12f * lightUp)), 0x00000000},
                            new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                    canvas.drawCircle(cx, cy, half * 1.7f, p);
                    p.setShader(null);
                }
                brandDrawable.setBounds(Math.round(cx - half), Math.round(cy - half), Math.round(cx + half), Math.round(cy + half));
                try {
                    brandDrawable.setTint(core);
                    brandDrawable.setAlpha(a);
                } catch (Throwable ignored) {}
                brandDrawable.draw(canvas);
                if (lit) {
                    // Bright core pass gives the lit-from-within look without changing the mark shape.
                    try {
                        brandDrawable.setTint(0xFFFFFFFF);
                        brandDrawable.setAlpha(Math.round(a * 0.85f * lightUp));
                    } catch (Throwable ignored) {}
                    brandDrawable.draw(canvas);
                }
            } else {
                float halfW = baseH * 0.56f, halfH = baseH * 0.50f;
                rect.set(cx - halfW, cy - halfH, cx + halfW, cy + halfH);
                float rad = baseH * 0.24f;

                // Dark body of the emblem (visible before it lights up)
                p.setColor(0xFF0D1016);
                canvas.drawRoundRect(rect, rad, rad, p);

                // Glow strokes
                int edge = lit ? Theme.mix(0xFF2A3444, glow, lightUp) : 0xFF2A3444;

                ps.setColor(Theme.withAlpha(glow, Math.round(a * 0.16f * lightUp)));
                ps.setStrokeWidth(baseH * 0.22f);
                canvas.drawRoundRect(rect, rad, rad, ps);
                ps.setColor(Theme.withAlpha(glow, Math.round(a * 0.34f * lightUp)));
                ps.setStrokeWidth(baseH * 0.10f);
                canvas.drawRoundRect(rect, rad, rad, ps);
                ps.setColor(Theme.withAlpha(core, Math.round(a * 0.95f)));
                ps.setStrokeWidth(Math.max(2f, baseH * 0.035f));
                canvas.drawRoundRect(rect, rad, rad, ps);

                // "H" mark: two uprights + crossbar
                float hw = halfW * 0.40f, hh = halfH * 0.50f;
                float bar = Math.max(2f, baseH * 0.075f);
                ps.setStrokeWidth(bar);
                ps.setColor(Theme.withAlpha(edge, a));
                canvas.drawLine(cx - hw, cy - hh, cx - hw, cy + hh, ps);
                canvas.drawLine(cx + hw, cy - hh, cx + hw, cy + hh, ps);
                ps.setColor(Theme.withAlpha(core, a));
                canvas.drawLine(cx - hw, cy, cx + hw, cy, ps);

                // Specular glint across the lit emblem
                if (lit) {
                    p.setShader(new LinearGradient(cx - halfW, cy - halfH, cx + halfW, cy + halfH,
                            new int[]{0x00FFFFFF, Theme.withAlpha(glow, Math.round(90 * lightUp * emblemAlpha)), 0x00FFFFFF},
                            new float[]{0.25f, 0.5f, 0.75f}, Shader.TileMode.CLAMP));
                    canvas.drawRoundRect(rect, rad, rad, p);
                    p.setShader(null);
                }
            }
            canvas.restore();
        }

        // ---- Stretched line of light ----
        if (lineAlpha > 0.01f) {
            float lw = maxW * (0.35f + 0.65f * lineIn);
            float x0 = cx - lw / 2f, x1 = cx + lw / 2f;
            // wide soft glow
            ps.setColor(Theme.withAlpha(glow, Math.round(26 * lineAlpha)));
            ps.setStrokeWidth(lineH * 9f);
            canvas.drawLine(x0, cy, x1, cy, ps);
            ps.setColor(Theme.withAlpha(glow, Math.round(80 * lineAlpha)));
            ps.setStrokeWidth(lineH * 3.4f);
            canvas.drawLine(x0, cy, x1, cy, ps);
            // gradient core
            ps.setShader(new LinearGradient(x0, cy, x1, cy,
                    new int[]{0x00FFFFFF, Theme.withAlpha(accent, Math.round(255 * lineAlpha)), 0xFFFFFFFF,
                            Theme.withAlpha(accent, Math.round(255 * lineAlpha)), 0x00FFFFFF},
                    new float[]{0f, 0.18f, 0.5f, 0.82f, 1f}, Shader.TileMode.CLAMP));
            ps.setStrokeWidth(Math.max(2f, lineH));
            canvas.drawLine(x0, cy, x1, cy, ps);
            ps.setShader(null);
            // centre flare
            p.setShader(new RadialGradient(cx, cy, lineH * 10f,
                    new int[]{Theme.withAlpha(0xFFFFFFFF, Math.round(220 * lineAlpha)), Theme.withAlpha(glow, Math.round(90 * lineAlpha)), 0x00000000},
                    new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, lineH * 10f, p);
            p.setShader(null);
        }
    }
}
