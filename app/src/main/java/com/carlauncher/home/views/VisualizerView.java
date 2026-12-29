package com.carlauncher.home.views;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.View;

import com.carlauncher.home.core.Theme;

/**
 * Reactive 3D wave-field music visualizer.
 * Feed real spectrum bands via {@link #setSpectrum(float[])} (from the audio engine), or let it
 * idle with a calm ambient wave when no audio reactivity source is available.
 */
public class VisualizerView extends View implements Runnable {
    private static final int WAVE_COUNT = 7;
    private static final int POINTS = 44;

    private Theme theme;
    private final float[] target = new float[32];
    private final float[] smooth = new float[32];
    private final float[] peaks = new float[32];
    private float energy = 0f;
    private float smoothEnergy = 0f;
    private boolean live = false;
    private volatile boolean running = false;
    private long startMs;
    private float[] wavePhase = new float[WAVE_COUNT];

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final Path fillPath = new Path();

    public VisualizerView(Context c) {
        super(c);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        glow.setStyle(Paint.Style.FILL);
        for (int i = 0; i < WAVE_COUNT; i++) wavePhase[i] = i * 0.9f;
    }

    public void setTheme(Theme t) { theme = t; invalidate(); }

    /** Feed 16..32 frequency bands normalised 0..1. */
    public void setSpectrum(float[] bands) {
        if (bands == null) { live = false; return; }
        live = true;
        int n = Math.min(32, bands.length);
        for (int i = 0; i < n; i++) target[i] = Math.max(0f, Math.min(1f, bands[i]));
        for (int i = n; i < 32; i++) target[i] = 0f;
    }

    public void setLive(boolean l) { live = l; }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        running = true;
        startMs = SystemClock.uptimeMillis();
        postOnAnimation(this);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        running = false;
    }

    @Override public void run() {
        if (!running) return;
        long now = SystemClock.uptimeMillis();
        float dt = 0.016f;
        // Smooth band energy
        float sum = 0f;
        float idleTime = (now - startMs) / 1000f;
        for (int i = 0; i < 32; i++) {
            float t;
            if (live) {
                t = target[i];
            } else {
                // Ambient idle: slow, low-energy ripple so the screen stays alive without pretending to be audio
                float base = 0.10f + 0.07f * (float) Math.sin(idleTime * 0.9f + i * 0.42f);
                float ripple = 0.05f * (float) Math.max(0, Math.sin(idleTime * 1.7f - i * 0.30f));
                t = Math.max(0.03f, base + ripple);
            }
            smooth[i] += (t - smooth[i]) * (live ? 0.34f : 0.06f);
            peaks[i] = Math.max(smooth[i], peaks[i] - dt * 0.55f);
            sum += smooth[i];
        }
        float e = sum / 32f;
        smoothEnergy += (e - smoothEnergy) * 0.16f;
        energy = smoothEnergy;
        for (int w = 0; w < WAVE_COUNT; w++) wavePhase[w] += dt * (0.7f + w * 0.13f) * (live ? 1.4f + energy * 2.2f : 0.55f);
        invalidate();
        postOnAnimation(this);
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        int accent = theme != null ? theme.accent : 0xFFFF3B4E;
        int glowC = theme != null ? theme.accentGlow : 0xFFFF7A88;
        float horizon = h * 0.60f;

        // Background: deep vignette with accent nebula
        fill.setShader(new LinearGradient(0, 0, 0, h,
                new int[]{0xFF05070B, Theme.mix(0xFF070A10, accent, 0.10f + energy * 0.10f), 0xFF030407},
                new float[]{0f, 0.62f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h, fill);
        fill.setShader(null);
        fill.setColor(Theme.withAlpha(glowC, (int) (26 + energy * 70)));
        canvas.drawCircle(w * 0.5f, h * 0.42f, Math.min(w, h) * (0.38f + energy * 0.16f), fill);
        fill.setColor(Theme.withAlpha(accent, (int) (20 + energy * 50)));
        canvas.drawCircle(w * 0.5f, h * 0.42f, Math.min(w, h) * (0.22f + energy * 0.10f), fill);

        // Perspective "3D" waves receding toward the horizon
        for (int wv = 0; wv < WAVE_COUNT; wv++) {
            float depth = 1f - wv / (float) WAVE_COUNT;            // 1 = closest
            float baseY = horizon + (h * 0.30f) * depth * depth + h * 0.03f;
            float amp = (h * 0.045f + h * 0.20f * (0.25f + energy)) * (0.35f + depth * 0.75f);
            int alpha = (int) (235 * (0.20f + depth * 0.80f));
            int col = Theme.mix(accent, glowC, (wv % 2 == 0) ? 0.25f : 0.65f);
            line.setColor(Theme.withAlpha(col, alpha));
            line.setStrokeWidth(Math.max(1.5f, w * 0.0035f * (0.5f + depth)));
            line.setShader(null);

            path.reset();
            fillPath.reset();
            float left = -w * 0.05f, right = w * 1.05f;
            for (int i = 0; i <= POINTS; i++) {
                float t = i / (float) POINTS;
                float x = left + (right - left) * t;
                float band = sampleBand(t);
                float phase = wavePhase[wv];
                float y = baseY
                        - (float) Math.sin(t * 10.5f + phase) * amp * 0.32f
                        - (float) Math.sin(t * 23.0f - phase * 1.7f) * amp * 0.14f
                        - band * amp * (0.55f + 0.45f * (float) Math.sin(t * Math.PI)) * (live ? 1f : 0.65f)
                        + amp;
                if (i == 0) { path.moveTo(x, y); fillPath.moveTo(x, baseY + amp * 0.52f); fillPath.lineTo(x, y); }
                else { path.lineTo(x, y); fillPath.lineTo(x, y); }
            }
            fillPath.lineTo(right, baseY + amp * 0.52f);
            fillPath.close();
            fill.setShader(new LinearGradient(0, baseY - amp, 0, baseY + amp * 0.5f,
                    new int[]{Theme.withAlpha(col, (int) (alpha * 0.34f)), Theme.withAlpha(col, 0)},
                    null, Shader.TileMode.CLAMP));
            canvas.drawPath(fillPath, fill);
            fill.setShader(null);
            // outer glow pass
            glow.setColor(Theme.withAlpha(glowC, (int) (alpha * 0.16f)));
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(line.getStrokeWidth() * 3.2f);
            canvas.drawPath(path, glow);
            canvas.drawPath(path, line);
        }

        // Frequency bars along the horizon (perspective columns)
        int bars = 28;
        float bw = w / (float) bars;
        for (int i = 0; i < bars; i++) {
            int bi = Math.min(31, i * 32 / bars);
            float v = smooth[bi];
            float bh = h * 0.035f + v * h * 0.24f * (live ? 1f : 0.55f);
            float x = i * bw + bw * 0.18f;
            float y = horizon - bh;
            int col = Theme.mix(accent, glowC, v);
            fill.setShader(new LinearGradient(0, horizon, 0, y,
                    new int[]{Theme.withAlpha(col, 24), Theme.withAlpha(col, 150)}, null, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(x, y, x + bw * 0.64f, horizon, bw * 0.2f, bw * 0.2f, fill);
            fill.setShader(null);
            // Peak cap
            float peakY = horizon - (h * 0.035f + peaks[bi] * h * 0.24f * (live ? 1f : 0.55f));
            fill.setColor(Theme.withAlpha(0xFFFFFFFF, 120));
            canvas.drawRoundRect(x, peakY - 2.5f, x + bw * 0.64f, peakY, 2f, 2f, fill);
        }

        // Horizon glow line
        line.setShader(new LinearGradient(0, 0, w, 0,
                new int[]{0x00000000, Theme.withAlpha(glowC, 170), Theme.withAlpha(glowC, 170), 0x00000000},
                new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        line.setStrokeWidth(Math.max(1.5f, h * 0.004f));
        canvas.drawLine(w * 0.08f, horizon, w * 0.92f, horizon, line);
        line.setShader(null);
    }

    private float sampleBand(float t) {
        float pos = t * 31f;
        int i0 = Math.max(0, Math.min(31, (int) pos));
        int i1 = Math.min(31, i0 + 1);
        float f = pos - i0;
        return smooth[i0] * (1f - f) + smooth[i1] * f;
    }

    public float energy() { return energy; }
    public boolean isLive() { return live; }
}
