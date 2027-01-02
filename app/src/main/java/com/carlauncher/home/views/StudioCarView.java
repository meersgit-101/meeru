package com.carlauncher.home.views;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import com.carlauncher.home.core.LightSpots;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;

import java.util.ArrayList;
import java.util.List;

/**
 * Studio-lit car renderer for Meeru.
 * Draws a 31-model vehicle library from parameterized vector silhouettes with glossy studio lighting,
 * reflection-preserving paint repaints, selectable rims, Pakistani province plates, floor reflection,
 * reveal sweep and headlight blink. Also frames custom user photos / Gemini studio renders.
 */
public class StudioCarView extends View {

    // Logical stage
    private static final float SW = 1000f, SH = 460f;
    private static final float GROUND = 352f;

    private Theme theme;
    private Vehicle vehicle = VehicleLibrary.all().get(0);
    private int paintColor = 0xFFD61F2C;
    private int rimStyle = 0;
    private String plateText = "LEB-1234";
    private int plateProvince = 0;
    private boolean backdrop = true;
    private float headlightLevel = 0f;
    private float blinkLevel = 0f; // 0..1 for goodbye blink
    private float sweep = -0.4f;
    private float revealAlpha = 1f;
    private float revealOffset = 0f;

    private Bitmap customBitmap;
    private List<LightSpots.Spot> lightSpots = new ArrayList<>();
    private boolean ambientLights = false;
    private ValueAnimator blinkAnim;
    private ValueAnimator revealAnim;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path tmpPath = new Path();
    private final Path bodyPath = new Path();
    private final Path glassPath = new Path();
    private final Path clipPath = new Path();
    private final RectF tmpRect = new RectF();

    // Cached geometry for current vehicle/size
    private boolean dirty = true;
    private float scale = 1f, offX = 0f, offY = 0f;
    private float L, R, S, yBot, yBelt, yRoof, yGround = GROUND;
    private float rearWheelX, frontWheelX, wheelR;

    public StudioCarView(Context c) { super(c); init(); }
    public StudioCarView(Context c, AttributeSet a) { super(c, a); init(); }
    public StudioCarView(Context c, AttributeSet a, int d) { super(c, a, d); init(); }

    private void init() {
        setLayerType(LAYER_TYPE_HARDWARE, null);
        pText.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
    }

    public void setTheme(Theme t) { this.theme = t; invalidate(); }
    public void setBackdrop(boolean b) { backdrop = b; invalidate(); }

    public void setVehicle(Vehicle v) {
        if (v == null) return;
        this.vehicle = v;
        dirty = true;
        invalidate();
    }

    public void setCar(Vehicle v, int paintColor, int rimStyle, String plate, int province) {
        if (v != null) this.vehicle = v;
        this.paintColor = paintColor;
        this.rimStyle = Math.max(0, Math.min(2, rimStyle));
        this.plateText = plate == null ? "" : plate.toUpperCase();
        this.plateProvince = Math.max(0, Math.min(3, province));
        dirty = true;
        invalidate();
    }

    public void setVehicleOnly(Vehicle v) { setVehicle(v); }
    public Vehicle getVehicle() { return vehicle; }

    public void setCustomBitmap(Bitmap bmp) {
        if (this.customBitmap != null && this.customBitmap != bmp) {
            try { this.customBitmap.recycle(); } catch (Exception ignored) {}
        }
        this.customBitmap = bmp;
        invalidate();
    }

    public void setHeadlights(float level) {
        this.headlightLevel = Math.max(0f, Math.min(1f, level));
        invalidate();
    }

    /** Custom-photo headlight / taillight glow positions (up to 2 white + 2 red). */
    public void setLightSpots(List<LightSpots.Spot> spots) {
        this.lightSpots = LightSpots.copy(spots);
        invalidate();
    }

    /** True in night mode or when the head unit's screen brightness has dropped below 50%. */
    public void setAmbientLights(boolean on) {
        if (this.ambientLights == on) return;
        this.ambientLights = on;
        invalidate();
    }

    /** Animate headlights blinking (used on goodbye screen). */
    public void blinkHeadlights(int times) {
        stopBlink();
        blinkAnim = ValueAnimator.ofFloat(0f, 1f);
        blinkAnim.setDuration(Math.max(1200, times * 520));
        blinkAnim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            float phase = t * times;
            float frac = phase - (float) Math.floor(phase);
            // sharp on/off pulse
            blinkLevel = (frac < 0.5f) ? (float) Math.sin(frac * 2 * Math.PI) : 0f;
            if (frac < 0.5f) blinkLevel = 1f - Math.abs(frac * 2f - 0.5f) * 2f;
            invalidate();
        });
        blinkAnim.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) { blinkLevel = 0f; invalidate(); }
        });
        blinkAnim.start();
    }

    public void stopBlink() {
        if (blinkAnim != null) { blinkAnim.cancel(); blinkAnim = null; }
        blinkLevel = 0f;
    }

    /** Light-sweep + slide/fade car reveal (welcome ritual / garage selection). */
    public void playReveal() {
        stopReveal();
        revealAnim = ValueAnimator.ofFloat(0f, 1f);
        revealAnim.setDuration(1300);
        revealAnim.setInterpolator(new DecelerateInterpolator(1.6f));
        revealAnim.addUpdateListener(a -> {
            float t = (Float) a.getAnimatedValue();
            sweep = -0.35f + t * 1.85f;
            revealAlpha = Math.min(1f, t * 2.2f);
            revealOffset = (1f - t) * 26f;
            headlightLevel = Math.min(1f, Math.max(0f, (t - 0.55f) * 2.4f));
            invalidate();
        });
        revealAnim.start();
    }

    public void stopReveal() {
        if (revealAnim != null) { revealAnim.cancel(); revealAnim = null; }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopBlink();
        stopReveal();
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        dirty = true;
    }

    private void buildGeometry(int w, int h) {
        scale = Math.min(w / SW, h / SH);
        if (scale <= 0) scale = 1f;
        offX = (w - SW * scale) / 2f;
        offY = (h - SH * scale) / 2f;

        float len = 760f * vehicle.lengthScale;
        L = 500f - len / 2f;
        R = 500f + len / 2f;
        S = len;
        float wheelScale = 1f;
        switch (vehicle.body) {
            case SUV: wheelScale = 1.10f; break;
            case PICKUP: wheelScale = 1.08f; break;
            case CROSSOVER: wheelScale = 1.05f; break;
            case VAN: wheelScale = 0.88f; break;
            case HATCHBACK: wheelScale = 0.95f; break;
            case LIFTBACK: wheelScale = 0.98f; break;
            default: wheelScale = 1.0f;
        }
        wheelR = 54f * wheelScale;
        yGround = GROUND;
        yBot = yGround - vehicle.groundClearance - 12f;
        yBelt = yBot - 92f * vehicle.heightScale;
        float greenhouse = (vehicle.body == Vehicle.Body.VAN || vehicle.body == Vehicle.Body.SUV) ? 70f : 62f;
        yRoof = yBelt - greenhouse * vehicle.heightScale;

        float rearFrac, frontFrac;
        switch (vehicle.body) {
            case VAN: rearFrac = 0.17f; frontFrac = 0.80f; break;
            case HATCHBACK: rearFrac = 0.195f; frontFrac = 0.81f; break;
            case PICKUP: rearFrac = 0.245f; frontFrac = 0.80f; break;
            case SUV: rearFrac = 0.22f; frontFrac = 0.80f; break;
            default: rearFrac = 0.21f; frontFrac = 0.80f; break;
        }
        rearWheelX = L + S * rearFrac;
        frontWheelX = L + S * frontFrac;

        bodyPath.reset();
        buildBodyPath(bodyPath);
        // Cut wheel arches from body
        for (float wx : new float[]{rearWheelX, frontWheelX}) {
            Path arch = new Path();
            arch.addCircle(wx, yGround - wheelR, wheelR + 11f, Path.Direction.CW);
            bodyPath.op(arch, Path.Op.DIFFERENCE);
        }
        glassPath.reset();
        buildGlassPath(glassPath);
        dirty = false;
    }

    private void buildBodyPath(Path b) {
        switch (vehicle.body) {
            case HATCHBACK:
                b.moveTo(L + 2, yBot - 8);
                b.quadTo(L - 2, (yBot + yBelt) / 2f, L + 8, yBelt + 4);
                b.cubicTo(L + 8, yBelt - 14, L + S * 0.10f, yRoof + 14, L + S * 0.22f, yRoof + 2);
                b.quadTo(L + S * 0.36f, yRoof - 2, L + S * 0.54f, yRoof + 3);
                b.cubicTo(L + S * 0.62f, yRoof + 8, L + S * 0.68f, yBelt - 22, L + S * 0.73f, yBelt - 12);
                b.quadTo(L + S * 0.86f, yBelt - 12, R - 6, yBelt - 4);
                b.quadTo(R + 1, yBelt - 2, R, yBelt + 12);
                b.quadTo(R - 2, yBot - 24, R - 8, yBot + 2);
                b.lineTo(L + 14, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 8);
                break;
            case SUV:
                b.moveTo(L + 2, yBot - 6);
                b.quadTo(L - 1, yBelt + 16, L + 4, yBelt - 6);
                b.quadTo(L + S * 0.06f, yRoof + 16, L + S * 0.16f, yRoof + 3);
                b.quadTo(L + S * 0.34f, yRoof - 3, L + S * 0.58f, yRoof + 3);
                b.cubicTo(L + S * 0.66f, yRoof + 7, L + S * 0.72f, yBelt - 26, L + S * 0.77f, yBelt - 12);
                b.quadTo(L + S * 0.88f, yBelt - 12, R - 5, yBelt - 5);
                b.quadTo(R + 1, yBelt - 3, R, yBelt + 12);
                b.quadTo(R - 2, yBot - 24, R - 7, yBot + 2);
                b.lineTo(L + 13, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 6);
                break;
            case CROSSOVER:
                b.moveTo(L + 2, yBot - 6);
                b.quadTo(L - 1, yBelt + 16, L + 6, yBelt - 2);
                b.quadTo(L + S * 0.08f, yRoof + 22, L + S * 0.19f, yRoof + 4);
                b.quadTo(L + S * 0.36f, yRoof - 3, L + S * 0.58f, yRoof + 3);
                b.cubicTo(L + S * 0.66f, yRoof + 7, L + S * 0.72f, yBelt - 26, L + S * 0.77f, yBelt - 12);
                b.quadTo(L + S * 0.88f, yBelt - 12, R - 5, yBelt - 4);
                b.quadTo(R + 1, yBelt - 2, R, yBelt + 12);
                b.quadTo(R - 2, yBot - 24, R - 7, yBot + 2);
                b.lineTo(L + 13, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 6);
                break;
            case PICKUP:
                b.moveTo(L + 2, yBot - 4);
                b.lineTo(L + 4, yBelt - 4);
                b.lineTo(L + S * 0.36f, yBelt - 4);
                b.lineTo(L + S * 0.40f, yRoof + 6);
                b.lineTo(L + S * 0.58f, yRoof + 2);
                b.cubicTo(L + S * 0.66f, yRoof + 6, L + S * 0.72f, yBelt - 26, L + S * 0.77f, yBelt - 12);
                b.quadTo(L + S * 0.88f, yBelt - 12, R - 5, yBelt - 5);
                b.quadTo(R + 1, yBelt - 3, R, yBelt + 12);
                b.quadTo(R - 2, yBot - 24, R - 7, yBot + 2);
                b.lineTo(L + 13, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 4);
                break;
            case VAN:
                b.moveTo(L + 2, yBot - 4);
                b.quadTo(L - 1, yBelt + 8, L + 3, yBelt - 2);
                b.quadTo(L + 2, yRoof + 16, L + S * 0.10f, yRoof + 4);
                b.lineTo(L + S * 0.58f, yRoof);
                b.cubicTo(L + S * 0.68f, yRoof + 6, L + S * 0.80f, yBelt - 30, L + S * 0.86f, yBelt - 10);
                b.quadTo(L + S * 0.94f, yBelt - 8, R - 3, yBelt + 2);
                b.quadTo(R + 1, yBot - 30, R - 9, yBot + 2);
                b.lineTo(L + 12, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 4);
                break;
            case LIFTBACK:
                b.moveTo(L + 2, yBot - 8);
                b.quadTo(L - 2, (yBot + yBelt) / 2f, L + 8, yBelt - 2);
                b.cubicTo(L + S * 0.16f, yBelt - 12, L + S * 0.24f, yRoof + 14, L + S * 0.36f, yRoof);
                b.quadTo(L + S * 0.46f, yRoof - 2, L + S * 0.58f, yRoof + 5);
                b.cubicTo(L + S * 0.64f, yRoof + 9, L + S * 0.69f, yBelt - 22, L + S * 0.74f, yBelt - 11);
                b.quadTo(L + S * 0.87f, yBelt - 11, R - 5, yBelt - 2);
                b.quadTo(R + 1, yBelt + 4, R, yBelt + 16);
                b.quadTo(R - 2, yBot - 22, R - 8, yBot + 2);
                b.lineTo(L + 14, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 8);
                break;
            case SEDAN:
            default:
                b.moveTo(L + 2, yBot - 8);
                b.quadTo(L - 2, (yBot + yBelt) / 2f, L + 6, yBelt - 2);
                b.lineTo(L + 10, yBelt - 10);
                b.quadTo(L + S * 0.14f, yBelt - 13, L + S * 0.20f, yBelt - 16);
                b.cubicTo(L + S * 0.26f, yBelt - 30, L + S * 0.31f, yRoof, L + S * 0.38f, yRoof);
                b.quadTo(L + S * 0.48f, yRoof - 2, L + S * 0.58f, yRoof + 4);
                b.cubicTo(L + S * 0.64f, yRoof + 8, L + S * 0.68f, yBelt - 26, L + S * 0.73f, yBelt - 12);
                b.quadTo(L + S * 0.86f, yBelt - 12, R - 6, yBelt - 4);
                b.quadTo(R + 1, yBelt - 2, R, yBelt + 12);
                b.quadTo(R - 2, yBot - 24, R - 8, yBot + 2);
                b.lineTo(L + 14, yBot + 2);
                b.quadTo(L + 2, yBot + 2, L + 2, yBot - 8);
                break;
        }
        b.close();
    }

    private void buildGlassPath(Path g) {
        float insetTop = yRoof + 11f;
        float insetBelt = yBelt - 16f;
        switch (vehicle.body) {
            case HATCHBACK:
                g.moveTo(L + S * 0.14f, yBelt - 8);
                g.cubicTo(L + S * 0.15f, yBelt - 18, L + S * 0.19f, yRoof + 22, L + S * 0.25f, insetTop);
                g.lineTo(L + S * 0.52f, insetTop + 1);
                g.cubicTo(L + S * 0.60f, yRoof + 16, L + S * 0.65f, yBelt - 26, L + S * 0.69f, insetBelt);
                break;
            case SUV:
                g.moveTo(L + S * 0.125f, yBelt - 12);
                g.quadTo(L + S * 0.14f, yRoof + 26, L + S * 0.19f, insetTop);
                g.lineTo(L + S * 0.57f, insetTop + 1);
                g.cubicTo(L + S * 0.64f, yRoof + 16, L + S * 0.69f, yBelt - 28, L + S * 0.73f, insetBelt);
                break;
            case CROSSOVER:
                g.moveTo(L + S * 0.145f, yBelt - 8);
                g.cubicTo(L + S * 0.15f, yBelt - 16, L + S * 0.21f, yRoof + 24, L + S * 0.23f, insetTop);
                g.lineTo(L + S * 0.57f, insetTop + 1);
                g.cubicTo(L + S * 0.64f, yRoof + 16, L + S * 0.69f, yBelt - 28, L + S * 0.73f, insetBelt);
                break;
            case PICKUP:
                g.moveTo(L + S * 0.43f, yBelt - 10);
                g.lineTo(L + S * 0.445f, insetTop);
                g.lineTo(L + S * 0.57f, insetTop + 1);
                g.cubicTo(L + S * 0.64f, yRoof + 16, L + S * 0.69f, yBelt - 28, L + S * 0.72f, insetBelt);
                break;
            case VAN:
                g.moveTo(L + S * 0.125f, yBelt - 14);
                g.quadTo(L + S * 0.13f, yRoof + 26, L + S * 0.18f, insetTop);
                g.lineTo(L + S * 0.57f, insetTop);
                g.cubicTo(L + S * 0.66f, yRoof + 16, L + S * 0.77f, yBelt - 34, L + S * 0.80f, insetBelt);
                break;
            case LIFTBACK:
                g.moveTo(L + S * 0.17f, yBelt - 13);
                g.cubicTo(L + S * 0.24f, yBelt - 24, L + S * 0.31f, yRoof + 20, L + S * 0.37f, insetTop);
                g.lineTo(L + S * 0.56f, insetTop + 1);
                g.cubicTo(L + S * 0.63f, yRoof + 16, L + S * 0.68f, yBelt - 26, L + S * 0.71f, insetBelt);
                break;
            case SEDAN:
            default:
                g.moveTo(L + S * 0.23f, yBelt - 18);
                g.cubicTo(L + S * 0.28f, yBelt - 30, L + S * 0.32f, yRoof + 14, L + S * 0.385f, insetTop);
                g.lineTo(L + S * 0.56f, insetTop + 1);
                g.cubicTo(L + S * 0.62f, yRoof + 16, L + S * 0.66f, yBelt - 26, L + S * 0.70f, insetBelt);
                break;
        }
        g.close();
    }

    private float[] pillarPositions() {
        switch (vehicle.body) {
            case HATCHBACK: return new float[]{L + S * 0.34f, L + S * 0.49f};
            case SUV: return new float[]{L + S * 0.31f, L + S * 0.455f, L + S * 0.59f};
            case CROSSOVER: return new float[]{L + S * 0.35f, L + S * 0.50f};
            case PICKUP: return new float[]{L + S * 0.575f};
            case VAN: return new float[]{L + S * 0.29f, L + S * 0.44f, L + S * 0.585f};
            case LIFTBACK: return new float[]{L + S * 0.41f, L + S * 0.57f};
            default: return new float[]{L + S * 0.345f, L + S * 0.485f};
        }
    }

    private float windshieldBaseX() {
        switch (vehicle.body) {
            case VAN: return L + S * 0.80f;
            case HATCHBACK: return L + S * 0.70f;
            case SUV: case CROSSOVER: case PICKUP: return L + S * 0.74f;
            case LIFTBACK: return L + S * 0.71f;
            default: return L + S * 0.70f;
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w <= 0 || h <= 0) return;
        if (dirty) buildGeometry(w, h);

        canvas.save();
        canvas.translate(offX, offY);
        canvas.scale(scale, scale);

        canvas.saveLayerAlpha(-220, -60, SW + 220, SH + 60, Math.round(revealAlpha * 255f), Canvas.ALL_SAVE_FLAG);
        canvas.translate(revealOffset, 0);

        boolean custom = customBitmap != null && !customBitmap.isRecycled();

        // ---- Studio backdrop ----
        if (backdrop) drawBackdrop(canvas);
        else if (custom) { /* transparent photo card */ }

        if (custom) {
            drawCustomPhoto(canvas);
        } else {
            drawVectorCar(canvas);
        }

        canvas.restore(); // alpha/reveal
        canvas.restore();
    }

    private void drawBackdrop(Canvas canvas) {
        int center = 0xFF1A2532;
        if (theme != null) center = Theme.mix(0xFF151E29, theme.accentDeep, 0.45f);
        int edge = theme != null && !theme.night ? 0xFFE8EDF3 : 0xFF06090E;
        // Wall glow
        p.setShader(new RadialGradient(500f, 235f, 470f,
                new int[]{Theme.mix(center, 0xFF2A3B50, 0.35f), center, edge},
                new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, SW, SH, p);
        // Accent halo behind car
        if (theme != null) {
            p.setShader(new RadialGradient(500f, 230f, 330f,
                    new int[]{theme.glowAlpha(60), theme.accentAlpha(20), 0x00000000},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, SW, SH, p);
        }
        // Floor
        int floorTop = theme != null && !theme.night ? 0xFFD6DEE8 : 0xFF0D141D;
        int floorBot = theme != null && !theme.night ? 0xFFBFCAD8 : 0xFF030508;
        p.setShader(new LinearGradient(0, GROUND - 4, 0, SH, new int[]{floorTop, floorBot}, null, Shader.TileMode.CLAMP));
        canvas.drawRect(0, GROUND - 4, SW, SH, p);
        // Horizon glow line
        int glow = theme != null ? theme.accentGlow : 0xFF7AA7D8;
        p.setShader(new LinearGradient(60, 0, 940, 0,
                new int[]{0x00000000, Theme.withAlpha(glow, 90), Theme.withAlpha(glow, 130), Theme.withAlpha(glow, 90), 0x00000000},
                new float[]{0f, 0.25f, 0.5f, 0.75f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(60, GROUND - 5, 940, GROUND - 2.5f, p);
        p.setShader(null);
        // Back wall soft studio strip lights
        p.setColor(0x14FFFFFF);
        tmpRect.set(130, 30, 190, 250); canvas.drawRoundRect(tmpRect, 30, 30, p);
        tmpRect.set(810, 30, 870, 250); canvas.drawRoundRect(tmpRect, 30, 30, p);
    }

    private void drawCustomPhoto(Canvas canvas) {
        Bitmap b = customBitmap;
        float frameL = 90, frameR = 910, frameT = 26, frameB = 392;
        float fw = frameR - frameL, fh = frameB - frameT;
        float bw = b.getWidth(), bh = b.getHeight();
        float sc = Math.max(fw / bw, fh / bh);
        float dw = bw * sc, dh = bh * sc;
        float dx = frameL + (fw - dw) / 2f, dy = frameT + (fh - dh) / 2f;

        // Floor shadow + reflection
        p.setShader(new RadialGradient(500f, GROUND + 6, 340f,
                new int[]{0xB0000000, 0x40000000, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.save();
        canvas.scale(1f, 0.16f);
        canvas.drawCircle(500f, (GROUND + 6) / 0.16f, 340f, p);
        canvas.restore();

        // Reflection of photo
        canvas.save();
        tmpRect.set(frameL, GROUND + 2, frameR, SH - 2);
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, 18f, 18f, Path.Direction.CW);
        canvas.clipPath(tmpPath);
        canvas.saveLayerAlpha(frameL, GROUND, frameR, SH, 46);
        canvas.translate(0, 2 * (GROUND + 4) - (dy + dh / 2f) * 2f + dh); // flip around horizon
        canvas.scale(1f, -1f, 0, GROUND + 4);
        // Simpler mirrored draw: scale around floor line
        canvas.restore();
        // Actual mirrored rendering
        canvas.restore();
        canvas.save();
        tmpRect.set(frameL - 20, GROUND + 4, frameR + 20, SH + 40);
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, 22f, 22f, Path.Direction.CW);
        canvas.clipPath(tmpPath);
        canvas.saveLayerAlpha(frameL, GROUND, frameR, SH, 52);
        float floorLine = GROUND + 2f;
        canvas.translate(0, 2 * floorLine);
        canvas.scale(1f, -1f);
        tmpRect.set(frameL, frameT, frameR, frameB);
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, 18f, 18f, Path.Direction.CW);
        canvas.clipPath(tmpPath);
        canvas.drawBitmap(b, null, new RectF(dx, dy, dx + dw, dy + dh), pBmp());
        canvas.restore();
        // Fade reflection into floor
        p.setShader(new LinearGradient(0, GROUND, 0, SH, new int[]{0x00000000, 0xE605080D}, null, Shader.TileMode.CLAMP));
        p.setShader(null);
        canvas.drawRect(frameL, GROUND, frameR, SH, fadePaint());
        canvas.restore();

        // Main photo with rounded corners — clean, no red/accent border, tint overlay or studio sweep.
        canvas.save();
        tmpRect.set(frameL, frameT, frameR, frameB);
        tmpPath.reset();
        tmpPath.addRoundRect(tmpRect, 22f, 22f, Path.Direction.CW);
        canvas.clipPath(tmpPath);
        canvas.drawBitmap(b, null, new RectF(dx, dy, dx + dw, dy + dh), pBmp());
        // User-placed headlight / taillight glows (night mode or brightness below 50%, or reveal blink)
        drawCustomLights(canvas, frameL, frameT, frameR, frameB);
        canvas.restore();
    }

    private void drawCustomLights(Canvas canvas, float frameL, float frameT, float frameR, float frameB) {
        if (lightSpots.isEmpty()) return;
        float level = Math.max(ambientLights ? 1f : 0f, Math.max(headlightLevel, blinkLevel));
        if (level <= 0.02f) return;
        float fw = frameR - frameL, fh = frameB - frameT;
        float radius = fw * 0.085f;
        for (LightSpots.Spot s : lightSpots) {
            if (s == null) continue;
            float cx = frameL + LightSpots.clamp01(s.x) * fw;
            float cy = frameT + LightSpots.clamp01(s.y) * fh;
            boolean red = s.kind == LightSpots.RED;
            int core = red ? 0xFFFF3A3A : 0xFFFFFFFF;
            int mid = red ? 0xFFE02020 : 0xFFBFE2FF;
            // Wide soft outer bloom first (Gaussian-like falloff, no hard edge)
            float outerR = radius * (red ? 1.55f : 1.95f);
            p.setShader(new RadialGradient(cx, cy, outerR,
                    new int[]{Theme.withAlpha(mid, (int) (110 * level)),
                            Theme.withAlpha(mid, (int) (45 * level)),
                            Theme.withAlpha(core, (int) (12 * level)),
                            0x00000000},
                    new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, outerR, p);
            // Smooth blurred inner glow: alpha falls off gently from centre, no solid disc
            p.setShader(new RadialGradient(cx, cy, radius,
                    new int[]{Theme.withAlpha(core, (int) (205 * level)),
                            Theme.withAlpha(mid, (int) (135 * level)),
                            Theme.withAlpha(core, (int) (42 * level)),
                            0x00000000},
                    new float[]{0f, 0.18f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, radius, p);
            p.setShader(null);
        }
        p.setAlpha(255);
    }

    private Paint bmpPaint;
    private Paint fadePaintCache;
    private Paint pBmp() {
        if (bmpPaint == null) { bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); }
        return bmpPaint;
    }
    private Paint fadePaint() {
        if (fadePaintCache == null) { fadePaintCache = new Paint(Paint.ANTI_ALIAS_FLAG); }
        fadePaintCache.setShader(new LinearGradient(0, GROUND, 0, SH, new int[]{0x00000000, 0xEE05080D}, null, Shader.TileMode.CLAMP));
        return fadePaintCache;
    }

    private void drawSweepOnRect(Canvas canvas, float l, float t, float r, float b) {
        if (sweep < -0.25f || sweep > 1.25f) return;
        float x = l - 160 + sweep * (r - l + 320);
        p.setShader(new LinearGradient(x - 80, 0, x + 80, 0,
                new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        tmpPath.reset();
        tmpPath.moveTo(x - 40, t); tmpPath.lineTo(x + 60, t); tmpPath.lineTo(x - 20, b); tmpPath.lineTo(x - 120, b); tmpPath.close();
        canvas.drawPath(tmpPath, p);
        p.setShader(null);
    }

    // ---------------------- Vector studio car ----------------------

    private void drawVectorCar(Canvas canvas) {
        // 1. Ground shadow
        p.setShader(new RadialGradient(500f, yGround + 4, S * 0.55f,
                new int[]{0xCC000000, 0x66000000, 0x00000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.save();
        canvas.translate(0, yGround + 3);
        canvas.scale(1f, 0.13f);
        canvas.drawCircle(500f, 0, S * 0.55f, p);
        canvas.restore();
        p.setShader(null);

        // 2. Floor reflection
        if (backdrop) {
            canvas.save();
            canvas.clipRect(0, yGround + 1, SW, SH);
            canvas.saveLayerAlpha(L, yGround - 20, R + 60, yGround + 130, 46);
            canvas.translate(0, 2 * yGround + 8);
            canvas.scale(1f, -0.82f);
            canvas.translate(0, -yGround);
            drawCarBodyOnly(canvas);
            canvas.restore();
            // Fade reflection downwards
            canvas.drawRect(0, yGround + 2, SW, SH, fadePaint());
            canvas.restore();
        }

        // 3. Rear mounted spare wheel (Prado / off-roaders) — drawn behind body
        if (vehicle.rearSpare) {
            drawWheel(canvas, L - 16, yBelt + 32, wheelR * 0.62f, true);
        }

        // 4. Main car
        drawCarBodyOnly(canvas);

        // 5. Details: wheels, plates, lights
        drawWheel(canvas, rearWheelX, yGround - wheelR, wheelR, false);
        drawWheel(canvas, frontWheelX, yGround - wheelR, wheelR, false);

        // Lower diffuser / intake
        p.setColor(0xCC070A0E);
        tmpPath.reset();
        tmpPath.moveTo(R - 46, yBot - 30); tmpPath.lineTo(R - 6, yBot - 28);
        tmpPath.lineTo(R - 7, yBot - 14); tmpPath.lineTo(R - 42, yBot - 16); tmpPath.close();
        canvas.drawPath(tmpPath, p);
        // Rear lower bumper strip
        tmpRect.set(L + 3, yBot - 20, L + 38, yBot - 8);
        canvas.drawRoundRect(tmpRect, 4, 4, p);

        // Taillight
        drawTaillight(canvas);

        // Headlight + beam
        drawHeadlight(canvas);

        // Front plate
        drawPlate(canvas, R - 30, yBelt + 21);
    }

    private void drawCarBodyOnly(Canvas canvas) {
        // Body paint gradient
        int light = Theme.lighten(paintColor, 0.50f);
        int mid = Theme.lighten(paintColor, 0.06f);
        int dark = Theme.darken(paintColor, 0.46f);
        int deep = Theme.darken(paintColor, 0.68f);
        p.setShader(new LinearGradient(0, yRoof, 0, yBot + 4,
                new int[]{light, mid, paintColor, dark, deep},
                new float[]{0f, 0.22f, 0.48f, 0.80f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(bodyPath, p);
        p.setShader(null);

        // ---- Clipped interior reflections ----
        canvas.save();
        canvas.clipPath(bodyPath);

        // Glossy top highlight band
        int hiColor = Theme.withAlpha(Theme.lighten(paintColor, 0.82f), 120);
        p.setShader(new LinearGradient(0, yBelt - 46, 0, yBelt + 4,
                new int[]{0x00FFFFFF, hiColor, 0x22FFFFFF, 0x00FFFFFF},
                new float[]{0f, 0.35f, 0.70f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(L, yBelt - 50, R, yBelt + 6, p);

        // Studio softbox reflections (slanted strips on shoulder line)
        p.setShader(null);
        p.setColor(0x1FFFFFFF);
        float y0 = yRoof + 18;
        canvas.save();
        canvas.rotate(-16f, L + S * 0.30f, yBelt - 30);
        tmpRect.set(L + S * 0.25f, y0, L + S * 0.25f + 46, yBot - 10);
        canvas.drawRoundRect(tmpRect, 16, 16, p);
        tmpRect.set(L + S * 0.56f, y0, L + S * 0.56f + 30, yBot - 10);
        canvas.drawRoundRect(tmpRect, 12, 12, p);
        canvas.restore();
        // Softbox highlight strip on lower body
        p.setColor(0x12FFFFFF);
        canvas.save();
        canvas.rotate(-8f, 500, yBot - 24);
        canvas.drawRect(L + S * 0.12f, yBot - 34, R - S * 0.10f, yBot - 24, p);
        canvas.restore();

        // Lower sculpted crease
        p.setColor(0x55000000);
        canvas.drawRect(L + 24, yBot - 44, R - 20, yBot - 41.5f, p);
        p.setColor(0x18FFFFFF);
        canvas.drawRect(L + 24, yBot - 41.5f, R - 20, yBot - 39.5f, p);

        // Paint sweep glint
        drawSweepOnBody(canvas);

        canvas.restore();

        // ---- Greenhouse glass ----
        boolean isGlass = true;
        p.setShader(new LinearGradient(0, yRoof + 8, 0, yBelt - 10,
                new int[]{0xFF223247, 0xFF0E1722, 0xFF060A10},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawPath(glassPath, p);
        p.setShader(null);
        // Window reflections clipped to glass
        canvas.save();
        canvas.clipPath(glassPath);
        p.setColor(0x2EFFFFFF);
        canvas.save();
        canvas.rotate(-22f, 500, yRoof + 30);
        canvas.drawRect(L + S * 0.30f, yRoof - 10, L + S * 0.30f + 26, yBelt + 10, p);
        canvas.drawRect(L + S * 0.56f, yRoof - 10, L + S * 0.56f + 14, yBelt + 10, p);
        canvas.restore();
        p.setColor(0x15000000);
        canvas.drawRect(L, yBelt - 22, R, yBelt - 12, p);
        canvas.restore();
        // Chrome window trim
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(2.2f);
        pStroke.setColor(0x66E8EEF6);
        canvas.drawPath(glassPath, pStroke);
        pStroke.setStyle(Paint.Style.FILL);

        // B/C pillars
        float[] pillars = pillarPositions();
        float topY = yRoof + 12f, botY = yBelt - 14f;
        for (int i = 0; i < pillars.length; i++) {
            float px = pillars[i];
            // lean pillar slightly like real A/B/C pillars
            p.setColor(Theme.darken(paintColor, 0.22f));
            tmpPath.reset();
            tmpPath.moveTo(px - 4, topY);
            tmpPath.lineTo(px + 4, topY);
            tmpPath.lineTo(px + 6.5f, botY);
            tmpPath.lineTo(px - 1.5f, botY);
            tmpPath.close();
            canvas.drawPath(tmpPath, p);
            tmpPath.reset();
            tmpPath.moveTo(px - 4, topY + 6);
            tmpPath.lineTo(px + 4, topY + 6);
            tmpPath.lineTo(px + 6.5f, botY);
            tmpPath.lineTo(px - 1.5f, botY);
            tmpPath.close();
            canvas.save();
            canvas.clipPath(glassPath);
            canvas.drawPath(tmpPath, p);
            canvas.restore();
        }

        // ---- Door seams + handles ----
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(2.4f);
        pStroke.setColor(0x66000000);
        int doors = (vehicle.body == Vehicle.Body.VAN || vehicle.body == Vehicle.Body.SUV) ? 3 : 2;
        for (int i = 0; i < doors; i++) {
            float dx = pillars[Math.min(i, pillars.length - 1)];
            tmpPath.reset();
            tmpPath.moveTo(dx + 2, yBelt - 4);
            tmpPath.quadTo(dx - 4, (yBelt + yBot) / 2f, dx + 1, yBot - 26);
            canvas.drawPath(tmpPath, pStroke);
            // Handle
            pStroke.setStyle(Paint.Style.FILL);
            pStroke.setColor(Theme.lighten(paintColor, 0.28f));
            tmpRect.set(dx + 10, yBelt + 16, dx + 34, yBelt + 23);
            canvas.drawRoundRect(tmpRect, 3.5f, 3.5f, pStroke);
            pStroke.setColor(0x66000000);
            pStroke.setStyle(Paint.Style.STROKE);
        }
        // Side skirt accent (sporty)
        if (vehicle.sporty) {
            pStroke.setStyle(Paint.Style.FILL);
            pStroke.setColor(Theme.withAlpha(theme != null ? theme.accent : 0xFFFF3B4E, 180));
            tmpRect.set(rearWheelX + wheelR + 18, yBot - 12, frontWheelX - wheelR - 18, yBot - 6);
            canvas.drawRoundRect(tmpRect, 3, 3, pStroke);
        }
        pStroke.setStyle(Paint.Style.FILL);

        // Side mirror
        float mx = windshieldBaseX();
        p.setColor(Theme.darken(paintColor, 0.12f));
        tmpPath.reset();
        tmpPath.moveTo(mx + 4, yBelt - 20);
        tmpPath.lineTo(mx + 20, yBelt - 24);
        tmpPath.lineTo(mx + 24, yBelt - 12);
        tmpPath.lineTo(mx + 8, yBelt - 10);
        tmpPath.close();
        canvas.drawPath(tmpPath, p);
        p.setColor(0x66000000);
        canvas.drawRect(mx + 6, yBelt - 11, mx + 22, yBelt - 8, p);

        // Spoiler
        if (vehicle.spoiler) {
            p.setColor(Theme.darken(paintColor, 0.18f));
            float sx = vehicle.body == Vehicle.Body.LIFTBACK ? L + S * 0.08f : L + S * 0.20f;
            float sy = vehicle.body == Vehicle.Body.LIFTBACK ? yBelt - 8 : yBelt - 16;
            tmpPath.reset();
            tmpPath.moveTo(sx, sy);
            tmpPath.lineTo(sx - 16, sy - 7);
            tmpPath.lineTo(sx - 12, sy + 4);
            tmpPath.lineTo(sx + 28, sy + 6);
            tmpPath.close();
            canvas.drawPath(tmpPath, p);
            p.setColor(0x55000000);
            canvas.drawRect(sx - 2, sy + 5, sx + 24, sy + 8, p);
        }

        // Roof rails
        if (vehicle.roofRails) {
            p.setColor(0xFFB9C4D2);
            tmpRect.set(L + S * 0.22f, yRoof - 5, L + S * 0.56f, yRoof);
            canvas.drawRoundRect(tmpRect, 3, 3, p);
            p.setColor(0x33000000);
            canvas.drawRect(L + S * 0.23f, yRoof + 1, L + S * 0.55f, yRoof + 4, p);
        }

        // Front lip
        if (vehicle.sporty) {
            p.setColor(0xCC070A0E);
            tmpRect.set(R - 40, yBot - 2, R - 4, yBot + 4);
            canvas.drawRoundRect(tmpRect, 2, 2, p);
        }
    }

    private void drawSweepOnBody(Canvas canvas) {
        if (sweep < -0.25f || sweep > 1.25f) return;
        float x = L - 130 + sweep * (S + 260);
        p.setShader(new LinearGradient(x - 70, 0, x + 70, 0,
                new int[]{0x00FFFFFF, 0x3EFFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        tmpPath.reset();
        tmpPath.moveTo(x - 30, yRoof - 10);
        tmpPath.lineTo(x + 55, yRoof - 10);
        tmpPath.lineTo(x - 15, yBot + 10);
        tmpPath.lineTo(x - 100, yBot + 10);
        tmpPath.close();
        canvas.drawPath(tmpPath, p);
        p.setShader(null);
    }

    private void drawWheel(Canvas canvas, float cx, float cy, float r, boolean smallSpare) {
        // Tire
        p.setShader(new RadialGradient(cx - r * 0.3f, cy - r * 0.35f, r * 1.5f,
                new int[]{0xFF232831, 0xFF0C0E12, 0xFF050608},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r, p);
        p.setShader(null);
        // Tire top highlight arc
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(2f, r * 0.07f));
        pStroke.setColor(0x3DFFFFFF);
        tmpRect.set(cx - r * 0.86f, cy - r * 0.86f, cx + r * 0.86f, cy + r * 0.86f);
        canvas.drawArc(tmpRect, 200, 85, false, pStroke);
        pStroke.setStyle(Paint.Style.FILL);

        // Rim
        float rr = r * (smallSpare ? 0.68f : 0.63f);
        boolean darkRim = rimStyle == 2;
        if (darkRim) {
            p.setShader(new RadialGradient(cx - rr * 0.3f, cy - rr * 0.3f, rr * 1.5f,
                    new int[]{0xFF5A616B, 0xFF2D323A, 0xFF14171C},
                    new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        } else {
            p.setShader(new RadialGradient(cx - rr * 0.35f, cy - rr * 0.4f, rr * 1.7f,
                    new int[]{0xFFF4F7FB, 0xFFBFC8D4, 0xFF707A87, 0xFF3C434D},
                    new float[]{0f, 0.42f, 0.8f, 1f}, Shader.TileMode.CLAMP));
        }
        canvas.drawCircle(cx, cy, rr, p);
        p.setShader(null);
        // Rim inner barrel
        p.setColor(darkRim ? 0xFF0E1116 : 0xFF1B2028);
        canvas.drawCircle(cx, cy, rr * 0.82f, p);

        // Spokes
        int spokes = rimStyle == 0 ? 5 : rimStyle == 1 ? 10 : 6;
        float spokeW = rimStyle == 0 ? rr * 0.19f : rimStyle == 1 ? rr * 0.085f : rr * 0.26f;
        p.setColor(darkRim ? 0xFF79828E : rimStyle == 1 ? 0xFFD7DEE8 : 0xFFE4EAF2);
        for (int i = 0; i < spokes; i++) {
            canvas.save();
            canvas.rotate(i * (360f / spokes) + (rimStyle == 0 ? 18f : 0f), cx, cy);
            tmpRect.set(cx - spokeW / 2f, cy - rr * 0.84f, cx + spokeW / 2f, cy - rr * 0.12f);
            canvas.drawRoundRect(tmpRect, spokeW * 0.35f, spokeW * 0.35f, p);
            canvas.restore();
        }
        // Rim lip ring
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(Math.max(1.5f, rr * 0.085f));
        pStroke.setColor(darkRim ? 0xFF8D96A3 : 0xFFF2F6FB);
        canvas.drawCircle(cx, cy, rr * 0.90f, pStroke);
        pStroke.setStyle(Paint.Style.FILL);
        // Center hub
        p.setShader(new RadialGradient(cx - rr * 0.1f, cy - rr * 0.1f, rr * 0.4f,
                new int[]{0xFFF0F4F9, 0xFF8A94A1}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, rr * 0.23f, p);
        p.setShader(null);
        p.setColor(0xFF1A1E25);
        canvas.drawCircle(cx, cy, rr * 0.10f, p);
        if (!smallSpare) {
            // Brake caliper peek (accent on sporty cars)
            p.setColor(vehicle.sporty ? (theme != null ? theme.accent : 0xFFD61F2C) : 0xFF333A44);
            tmpRect.set(cx - rr * 0.42f, cy - rr * 0.22f, cx - rr * 0.24f, cy + rr * 0.24f);
            canvas.drawRoundRect(tmpRect, 3, 3, p);
        }
    }

    private void drawHeadlight(Canvas canvas) {
        float level = Math.max(headlightLevel, blinkLevel);
        // Lens housing
        tmpPath.reset();
        if (vehicle.body == Vehicle.Body.VAN) {
            tmpPath.moveTo(R - 54, yBelt - 10);
            tmpPath.lineTo(R - 12, yBelt - 2);
            tmpPath.lineTo(R - 16, yBelt + 14);
            tmpPath.lineTo(R - 50, yBelt + 8);
        } else {
            tmpPath.moveTo(R - 62, yBelt - 8);
            tmpPath.lineTo(R - 12, yBelt - 4);
            tmpPath.lineTo(R - 14, yBelt + 11);
            tmpPath.lineTo(R - 56, yBelt + 7);
        }
        tmpPath.close();
        int lens = level > 0.02f ? Theme.mix(0xFF9FB6C9, 0xFFF4FBFF, level) : 0xFFA9BCCB;
        p.setColor(lens);
        canvas.drawPath(tmpPath, p);
        // LED daytime strip inside
        p.setColor(level > 0.02f ? 0xFFFFFFFF : 0xFFDDE9F3);
        tmpRect.set(R - 50, yBelt - 2, R - 16, yBelt + 3);
        canvas.drawRoundRect(tmpRect, 2.5f, 2.5f, p);

        if (level > 0.02f) {
            // Glow halo
            p.setShader(new RadialGradient(R - 30, yBelt + 2, 95f,
                    new int[]{Theme.withAlpha(0xFFEAF7FF, (int) (170 * level)), Theme.withAlpha(0xFFBFE4FF, (int) (70 * level)), 0x00FFFFFF},
                    new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(R - 30, yBelt + 2, 95f, p);
            p.setShader(null);
            // Beam cone
            p.setShader(new LinearGradient(R, 0, R + 170, 0,
                    new int[]{Theme.withAlpha(0xFFEAF7FF, (int) (90 * level)), 0x00EAF7FF},
                    null, Shader.TileMode.CLAMP));
            tmpPath.reset();
            tmpPath.moveTo(R - 2, yBelt - 2);
            tmpPath.lineTo(R + 165, yBelt - 36);
            tmpPath.lineTo(R + 165, yBelt + 74);
            tmpPath.lineTo(R - 2, yBelt + 12);
            tmpPath.close();
            canvas.drawPath(tmpPath, p);
            p.setShader(null);
        }
    }

    private void drawTaillight(Canvas canvas) {
        float level = Math.max(headlightLevel, blinkLevel);
        tmpPath.reset();
        if (vehicle.body == Vehicle.Body.VAN) {
            tmpPath.moveTo(L + 3, yBelt - 4);
            tmpPath.lineTo(L + 18, yBelt - 2);
            tmpPath.lineTo(L + 20, yBelt + 30);
            tmpPath.lineTo(L + 3, yBelt + 28);
        } else {
            tmpPath.moveTo(L + 4, yBelt - 4);
            tmpPath.lineTo(L + 34, yBelt - 6);
            tmpPath.lineTo(L + 30, yBelt + 10);
            tmpPath.lineTo(L + 4, yBelt + 12);
        }
        tmpPath.close();
        p.setColor(Theme.mix(0xFFB01622, 0xFFFF3443, Math.max(0.25f, level)));
        canvas.drawPath(tmpPath, p);
        if (level > 0.02f) {
            p.setShader(new RadialGradient(L + 18, yBelt + 4, 80f,
                    new int[]{Theme.withAlpha(0xFFFF3443, (int) (160 * level)), 0x00FF3443},
                    null, Shader.TileMode.CLAMP));
            canvas.drawCircle(L + 18, yBelt + 4, 80f, p);
            p.setShader(null);
        }
    }

    private void drawPlate(Canvas canvas, float cx, float cy) {
        float pw = 76, ph = 24;
        tmpRect.set(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2);
        int bg = VehicleLibrary.PLATE_BG[plateProvince];
        int fg = VehicleLibrary.PLATE_FG[plateProvince];
        p.setColor(bg);
        canvas.drawRoundRect(tmpRect, 4.5f, 4.5f, p);
        pStroke.setStyle(Paint.Style.STROKE);
        pStroke.setStrokeWidth(1.8f);
        pStroke.setColor(Theme.withAlpha(fg, 190));
        canvas.drawRoundRect(tmpRect, 4.5f, 4.5f, pStroke);
        pStroke.setStyle(Paint.Style.FILL);
        // Province strip at top
        p.setColor(Theme.withAlpha(fg, 150));
        tmpRect.set(cx - pw / 2 + 5, cy - ph / 2 + 2.6f, cx + pw / 2 - 5, cy - ph / 2 + 4.6f);
        canvas.drawRoundRect(tmpRect, 1, 1, p);
        // Plate text
        if (plateText != null && !plateText.isEmpty()) {
            pText.setColor(fg);
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(14.5f);
            float tw = pText.measureText(plateText);
            if (tw > pw - 10) pText.setTextSize(14.5f * (pw - 10) / tw);
            Paint.FontMetrics fm = pText.getFontMetrics();
            float baseline = cy + 1.5f - (fm.ascent + fm.descent) / 2f;
            canvas.drawText(plateText, cx, baseline, pText);
        }
    }
}
