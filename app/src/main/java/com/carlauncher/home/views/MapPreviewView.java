package com.carlauncher.home.views;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.services.MapTileLoader;

/**
 * Home map card. Shows OpenStreetMap tiles (cached offline, attribution shown) around the city
 * with a heading arrow for the car; falls back to a stylised vector city map when tiles are offline.
 */
public class MapPreviewView extends View {
    private Theme theme;
    private int cityIndex = 0;
    private String navTitle = "";
    private String navDetail = "";
    private Bitmap mosaic;
    private boolean networkTiles = false;
    private boolean loading = false;
    private float pulse = 0f;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable pulseTick = new Runnable() {
        @Override public void run() { pulse = (pulse + 0.035f) % 1f; invalidate(); handler.postDelayed(this, 33); }
    };
    private ColorMatrixColorFilter nightFilter;
    private ColorMatrixColorFilter dayFilter;
    private final Runnable loadTask = new Runnable() {
        @Override public void run() { loadTiles(); }
    };

    public MapPreviewView(Context c) {
        super(c);
        text.setTextAlign(Paint.Align.LEFT);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    public void setTheme(Theme t) { theme = t; invalidate(); }

    public void setNavigation(String title, String detail) {
        this.navTitle = title == null ? "" : title;
        this.navDetail = detail == null ? "" : detail;
        invalidate();
    }

    public void setCity(int index) {
        if (index == cityIndex && (mosaic != null || loading)) { invalidate(); return; }
        cityIndex = index;
        mosaic = null;
        handler.removeCallbacks(loadTask);
        handler.postDelayed(loadTask, 120);
        invalidate();
    }

    public void refresh() {
        handler.removeCallbacks(loadTask);
        handler.postDelayed(loadTask, 150);
    }

    private void loadTiles() {
        if (loading) return;
        loading = true;
        int[] c = Cities.coords(cityIndex);
        double lat = c[0] / 1e6, lon = c[1] / 1e6;
        // 2x2 tiles at zoom 14 ≈ street-level context
        MapTileLoader.load(getContext(), lat, lon, 14, 2, 2, (bmp, net) -> {
            loading = false;
            if (bmp != null) { mosaic = bmp; networkTiles = net; invalidate(); }
        });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        handler.post(pulseTick);
        handler.removeCallbacks(loadTask);
        handler.postDelayed(loadTask, 200);
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        handler.removeCallbacks(pulseTick);
        handler.removeCallbacks(loadTask);
    }

    private ColorMatrixColorFilter filter(boolean night) {
        if (night) {
            if (nightFilter == null) {
                ColorMatrix m = new ColorMatrix();
                m.setSaturation(0.80f);
                // Dark-mode map: readable streets/landmarks, not a near-black wash
                ColorMatrix dark = new ColorMatrix(new float[]{
                        0.72f, 0, 0, 0, 18,
                        0, 0.74f, 0, 0, 22,
                        0, 0, 0.78f, 0, 30,
                        0, 0, 0, 1, 0
                });
                m.postConcat(dark);
                nightFilter = new ColorMatrixColorFilter(m);
            }
            return nightFilter;
        }
        if (dayFilter == null) {
            ColorMatrix m = new ColorMatrix();
            m.setSaturation(0.85f);
            dayFilter = new ColorMatrixColorFilter(m);
        }
        return dayFilter;
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        boolean night = theme == null || theme.night;
        int accent = theme != null ? theme.accent : 0xFFFF3B4E;
        int glow = theme != null ? theme.accentGlow : 0xFFFF7A88;
        int textC = theme != null ? theme.text : 0xFFF2F5FA;
        int dim = theme != null ? theme.textDim : 0xFF9BA8BA;
        int stroke = theme != null ? theme.cardStroke : 0xFF1F2B3C;
        float radius = Math.min(w, h) * 0.085f;
        float r = Math.max(10f, Math.min(26f, radius));

        float[] rr = {0, 0, w, h};
        path.reset();
        path.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(path);

        boolean tiles = mosaic != null && !mosaic.isRecycled();
        if (tiles) {
            float bw = mosaic.getWidth(), bh = mosaic.getHeight();
            float scale = Math.max(w / bw, h / bh) * 1.02f; // near full tile view, streets clearly legible
            float dw = bw * scale, dh = bh * scale;
            float dx = (w - dw) / 2f, dy = (h - dh) / 2f;
            bmpPaint.setColorFilter(night ? filter(true) : filter(false));
            bmpPaint.setAlpha(255);
            canvas.drawBitmap(mosaic, null, new RectF(dx, dy, dx + dw, dy + dh), bmpPaint);
            bmpPaint.setColorFilter(null);
            // faint tint wash to blend with theme without hiding the map
            p.setShader(new LinearGradient(0, 0, 0, h,
                    new int[]{Theme.withAlpha(accent, night ? 18 : 8), 0x00000000, 0x22000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            p.setShader(null);
        } else {
            drawFallbackMap(canvas, w, h, night, accent);
        }

        // Light vignette for label legibility
        p.setShader(new LinearGradient(0, 0, 0, h * 0.28f, new int[]{0x77000000, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, w, h * 0.28f, p);
        p.setShader(null);

        // Heading arrow / car marker
        float cx = w * 0.5f, cy = h * 0.52f;
        float pr = Math.max(10f, Math.min(18f, h * 0.075f));
        // pulse ring
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, pr * 0.16f));
        p.setColor(Theme.withAlpha(glow, (int) (190 * (1f - pulse))));
        canvas.drawCircle(cx, cy, pr * (1.1f + pulse * 1.9f), p);
        p.setStyle(Paint.Style.FILL);
        // halo
        p.setShader(new RadialGradient(cx, cy, pr * 2.6f, new int[]{Theme.withAlpha(glow, 130), 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, pr * 2.6f, p);
        p.setShader(null);
        // marker disc
        p.setColor(accent);
        canvas.drawCircle(cx, cy, pr, p);
        p.setColor(0xFFFFFFFF);
        canvas.drawCircle(cx, cy, pr * 0.82f, p);
        // navigation chevron (north-up)
        p.setColor(accent);
        path.reset();
        path.moveTo(cx, cy - pr * 0.60f);
        path.lineTo(cx + pr * 0.44f, cy + pr * 0.42f);
        path.lineTo(cx, cy + pr * 0.18f);
        path.lineTo(cx - pr * 0.44f, cy + pr * 0.42f);
        path.close();
        canvas.drawPath(path, p);

        canvas.restore();

        // Border
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, w * 0.004f));
        p.setColor(stroke);
        path.reset();
        path.addRoundRect(new RectF(0.5f, 0.5f, w - 0.5f, h - 0.5f), r, r, Path.Direction.CW);
        canvas.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);

        // Top gradient for label
        p.setShader(new LinearGradient(0, 0, 0, h * 0.28f, new int[]{0x77000000, 0x00000000}, null, Shader.TileMode.CLAMP));
        canvas.save();
        path.reset();
        path.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        canvas.clipPath(path);
        canvas.drawRect(0, 0, w, h * 0.34f, p);
        p.setShader(null);
        canvas.restore();

        // Live navigation instruction or city label
        float fs = Math.max(12f, Math.min(20f, h * 0.095f));
        text.setTextSize(fs);
        text.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        text.setColor(0xFFFFFFFF);
        float px = fs * 0.8f, py = fs * 1.55f;
        boolean hasNav = !navTitle.isEmpty();
        String headline = hasNav ? navTitle : Cities.name(cityIndex).toUpperCase(java.util.Locale.US);
        if (headline.length() > 42) headline = headline.substring(0, 41) + "…";
        canvas.drawText(headline, px, py, text);
        text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        text.setTextSize(fs * 0.66f);
        text.setColor(0xFFD5DEEA);
        String detailLine = hasNav ? (navDetail.isEmpty() ? "Navigation active" : navDetail) : "Navigate";
        if (detailLine.length() > 56) detailLine = detailLine.substring(0, 55) + "…";
        canvas.drawText(detailLine, px, py + fs * 0.98f, text);

        // Attribution
        text.setTextSize(Math.max(8f, fs * 0.48f));
        text.setFakeBoldText(false);
        text.setColor(0xFFE6ECF3);
        text.setTextAlign(Paint.Align.RIGHT);
        String attr = tiles ? "© OpenStreetMap contributors" : "Offline map preview";
        canvas.drawText(attr, w - px * 0.6f, h - fs * 0.5f, text);
        text.setTextAlign(Paint.Align.LEFT);

        // Bottom beam fade
        p.setShader(new LinearGradient(0, h * 0.82f, 0, h, new int[]{0x00000000, 0x66000000}, null, Shader.TileMode.CLAMP));
        canvas.save();
        path.reset();
        path.addRoundRect(new RectF(0, 0, w, h), r, r, Path.Direction.CW);
        canvas.clipPath(path);
        canvas.drawRect(0, h * 0.78f, w, h, p);
        p.setShader(null);
        canvas.restore();
    }

    /** Stylised offline fallback: dark city blocks, arterial roads, river curve and a pin. */
    private void drawFallbackMap(Canvas canvas, int w, int h, boolean night, int accent) {
        int land = night ? 0xFF0E1722 : 0xFFE9EEF4;
        int block = night ? 0xFF152233 : 0xFFD9E2EC;
        int road = night ? 0xFF243750 : 0xFFB7C4D4;
        int roadHi = night ? 0xFF35506F : 0xFF93A6BD;
        int water = night ? 0xFF0F3550 : 0xFFA8D2EE;
        int park = night ? 0xFF103127 : 0xFFC9E6D2;

        canvas.drawColor(land);

        // City blocks grid (slightly rotated for organic feel)
        p.setColor(block);
        float cw = w / 9f, ch = h / 6f;
        for (int i = -1; i <= 10; i++) {
            for (int j = -1; j <= 7; j++) {
                if ((i * 7 + j * 3) % 5 == 0) continue;
                float x = i * cw + cw * 0.16f, y = j * ch + ch * 0.18f;
                rect.set(x, y, x + cw * 0.68f, y + ch * 0.64f);
                canvas.drawRoundRect(rect, 4f, 4f, p);
            }
        }
        // River curve
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(8f, h * 0.06f));
        p.setColor(water);
        path.reset();
        path.moveTo(-20, h * 0.78f);
        path.cubicTo(w * 0.25f, h * 0.62f, w * 0.42f, h * 1.02f, w * 0.68f, h * 0.84f);
        path.cubicTo(w * 0.84f, h * 0.72f, w * 0.92f, h * 0.86f, w + 20, h * 0.80f);
        canvas.drawPath(path, p);
        // Park patch
        p.setStyle(Paint.Style.FILL);
        p.setColor(park);
        rect.set(w * 0.10f, h * 0.14f, w * 0.10f + cw * 1.7f, h * 0.14f + ch * 1.2f);
        canvas.drawRoundRect(rect, 14f, 14f, p);

        // Roads
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(2f, h * 0.014f));
        p.setColor(road);
        float[] hs = {0.22f, 0.46f, 0.70f, 0.92f};
        for (float yf : hs) {
            path.reset();
            path.moveTo(0, h * yf);
            path.quadTo(w * 0.5f, h * (yf - 0.04f), w, h * (yf + 0.02f));
            canvas.drawPath(path, p);
        }
        float[] vs = {0.16f, 0.36f, 0.56f, 0.76f, 0.92f};
        for (float xf : vs) {
            path.reset();
            path.moveTo(w * xf, 0);
            path.quadTo(w * (xf + 0.05f), h * 0.5f, w * (xf - 0.02f), h);
            canvas.drawPath(path, p);
        }
        // Main highway diagonal
        p.setStrokeWidth(Math.max(3f, h * 0.024f));
        p.setColor(roadHi);
        path.reset();
        path.moveTo(w * 0.02f, h * 0.95f);
        path.quadTo(w * 0.45f, h * 0.55f, w * 0.98f, h * 0.12f);
        canvas.drawPath(path, p);
        // Accent route segment toward a destination
        p.setColor(Theme.mix(accent, 0xFFFFFFFF, 0.15f));
        p.setStrokeWidth(Math.max(3f, h * 0.022f));
        path.reset();
        path.moveTo(w * 0.50f, h * 0.52f);
        path.quadTo(w * 0.58f, h * 0.42f, w * 0.70f, h * 0.36f);
        canvas.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        // Destination dot
        p.setColor(accent);
        canvas.drawCircle(w * 0.70f, h * 0.36f, Math.max(4f, h * 0.026f), p);
        p.setColor(0xFFFFFFFF);
        canvas.drawCircle(w * 0.70f, h * 0.36f, Math.max(2f, h * 0.011f), p);
    }
}
