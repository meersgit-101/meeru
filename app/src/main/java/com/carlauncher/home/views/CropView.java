package com.carlauncher.home.views;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

import com.carlauncher.home.core.CropMath;

/**
 * Interactive crop view for custom car photos. The crop window is fixed to the studio stage's
 * photo frame aspect ratio (820:366, see {@link CropMath#ASPECT}). Drag to pan, pinch to zoom;
 * the bitmap always covers the window so the cropped result never shows empty bars.
 */
public class CropView extends View {
    public interface OnCropChanged { void onChanged(); }

    private Bitmap bitmap;
    private final Matrix matrix = new Matrix();
    private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint dimPaint = new Paint();
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint gridPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF crop = new RectF();
    private final RectF tmpRect = new RectF();
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    private float scale = 1f, minScale = 1f, maxScale = 8f;
    private float tx = 0f, ty = 0f;
    private float cx = 0f, cy = 0f;
    private float lastX = 0f, lastY = 0f;
    private boolean dragging = false;
    private boolean initialized = false;
    private ScaleGestureDetector scaleDetector;
    private OnCropChanged listener;
    private int accent = 0xFF39A8FF;

    public CropView(Context c) {
        super(c);
        dimPaint.setColor(0xCC000000);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setColor(0xFFFFFFFF);
        borderPaint.setStrokeWidth(Math.max(2f, getResources().getDisplayMetrics().density * 2f));
        gridPaint.setStyle(Paint.Style.STROKE);
        gridPaint.setColor(0x55FFFFFF);
        gridPaint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
        scaleDetector = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override public boolean onScale(ScaleGestureDetector d) {
                if (bitmap != null) {
                    zoomAt(d.getScaleFactor(), d.getFocusX(), d.getFocusY());
                }
                return true;
            }
        });
    }

    public void setAccent(int color) { this.accent = color; borderPaint.setColor(color); invalidate(); }

    public void setOnCropChanged(OnCropChanged l) { this.listener = l; }

    public void setBitmap(Bitmap b) {
        this.bitmap = b;
        this.initialized = false;
        if (getWidth() > 0 && getHeight() > 0) {
            updateCropRect(getWidth(), getHeight());
            initTransform();
        }
        invalidate();
    }

    public boolean hasBitmap() { return bitmap != null && !bitmap.isRecycled(); }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        updateCropRect(w, h);
        if (!initialized && hasBitmap()) initTransform();
        else if (hasBitmap()) clampAll();
        invalidate();
    }

    private void updateCropRect(int w, int h) {
        float cw = w * 0.90f;
        float ch = cw / CropMath.ASPECT;
        float maxH = h * 0.86f;
        if (ch > maxH) {
            ch = maxH;
            cw = ch * CropMath.ASPECT;
        }
        float left = (w - cw) / 2f;
        float top = (h - ch) / 2f;
        crop.set(left, top, left + cw, top + ch);
        cx = w / 2f;
        cy = h / 2f;
    }

    private void initTransform() {
        if (!hasBitmap() || crop.isEmpty()) return;
        minScale = CropMath.minScale(crop.width(), crop.height(), bitmap.getWidth(), bitmap.getHeight());
        maxScale = minScale * 6f;
        scale = minScale;
        tx = 0f;
        ty = 0f;
        initialized = true;
        clampAll();
        notifyChanged();
    }

    /** Reset zoom/pan so the whole crop window is filled (default framing). */
    public void reset() {
        if (!hasBitmap()) return;
        scale = minScale;
        tx = 0f;
        ty = 0f;
        clampAll();
        notifyChanged();
    }

    public float getZoomFraction() {
        if (minScale <= 0f) return 1f;
        return scale / minScale;
    }

    /** Zoom by a factor around the crop window centre. */
    public void zoomBy(float factor) {
        if (!hasBitmap()) return;
        float newScale = CropMath.clampScale(scale * factor, minScale, maxScale);
        if (newScale == scale) return;
        float ratio = newScale / scale;
        tx = tx * ratio;
        ty = ty * ratio;
        scale = newScale;
        clampAll();
        notifyChanged();
    }

    private void zoomAt(float factor, float fx, float fy) {
        float newScale = CropMath.clampScale(scale * factor, minScale, maxScale);
        if (newScale == scale) return;
        tx = CropMath.zoomTx(tx, newScale, scale, fx, cx);
        ty = CropMath.zoomTy(ty, newScale, scale, fy, cy);
        scale = newScale;
        clampAll();
        notifyChanged();
    }

    private void clampAll() {
        if (!hasBitmap() || crop.isEmpty()) return;
        tx = CropMath.clampTx(tx, bitmap.getWidth(), scale, crop.left, crop.right, cx);
        ty = CropMath.clampTy(ty, bitmap.getHeight(), scale, crop.top, crop.bottom, cy);
    }

    private void notifyChanged() {
        updateMatrix();
        invalidate();
        if (listener != null) listener.onChanged();
    }

    private void updateMatrix() {
        if (!hasBitmap()) return;
        float left = CropMath.bitmapLeft(cx, tx, bitmap.getWidth(), scale);
        float top = CropMath.bitmapTop(cy, ty, bitmap.getHeight(), scale);
        matrix.setScale(scale, scale);
        matrix.postTranslate(left, top);
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!hasBitmap()) return false;
        scaleDetector.onTouchEvent(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                lastX = e.getX();
                lastY = e.getY();
                dragging = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (!scaleDetector.isInProgress() && dragging && e.getPointerCount() == 1) {
                    float x = e.getX(), y = e.getY();
                    tx += x - lastX;
                    ty += y - lastY;
                    lastX = x;
                    lastY = y;
                    clampAll();
                    notifyChanged();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                dragging = false;
                break;
        }
        return true;
    }

    /** Build the final cropped bitmap at the studio frame's output size. */
    public Bitmap outputBitmap() {
        if (!hasBitmap() || crop.isEmpty()) return null;
        try {
            updateMatrix();
            float[] s = CropMath.sourceRect(cx, cy, tx, ty, scale, bitmap.getWidth(), bitmap.getHeight(),
                    crop.left, crop.top, crop.right, crop.bottom);
            int sx = Math.max(0, Math.round(s[0]));
            int sy = Math.max(0, Math.round(s[1]));
            int sw = Math.max(1, Math.min(bitmap.getWidth() - sx, Math.round(s[2])));
            int sh = Math.max(1, Math.min(bitmap.getHeight() - sy, Math.round(s[3])));
            srcRect.set(sx, sy, sx + sw, sy + sh);
            int[] out = CropMath.outputSize();
            dstRect.set(0, 0, out[0], out[1]);
            Bitmap result = Bitmap.createBitmap(out[0], out[1], Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(result);
            c.drawBitmap(bitmap, srcRect, dstRect, bmpPaint);
            return result;
        } catch (Throwable t) {
            return null;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        canvas.drawColor(0xFF05070B);
        if (!hasBitmap()) return;
        if (!initialized) { updateCropRect(w, h); initTransform(); }
        updateMatrix();
        canvas.drawBitmap(bitmap, matrix, bmpPaint);

        // Dim everything outside the crop window
        canvas.drawRect(0, 0, w, crop.top, dimPaint);
        canvas.drawRect(0, crop.bottom, w, h, dimPaint);
        canvas.drawRect(0, crop.top, crop.left, crop.bottom, dimPaint);
        canvas.drawRect(crop.right, crop.top, w, crop.bottom, dimPaint);

        // Rule-of-thirds grid
        for (int i = 1; i < 3; i++) {
            float gx = crop.left + crop.width() * i / 3f;
            float gy = crop.top + crop.height() * i / 3f;
            canvas.drawLine(gx, crop.top, gx, crop.bottom, gridPaint);
            canvas.drawLine(crop.left, gy, crop.right, gy, gridPaint);
        }

        // Crop frame + corner brackets
        float r = Math.max(8f, crop.height() * 0.06f);
        tmpRect.set(crop);
        borderPaint.setAlpha(230);
        borderPaint.setStrokeWidth(Math.max(2f, getResources().getDisplayMetrics().density * 2f));
        canvas.drawRoundRect(tmpRect, r, r, borderPaint);
        borderPaint.setAlpha(255);
        borderPaint.setColor(accent);
        borderPaint.setStrokeWidth(Math.max(3f, getResources().getDisplayMetrics().density * 3f));
        float len = Math.min(crop.width(), crop.height()) * 0.12f;
        // top-left
        canvas.drawLine(crop.left, crop.top + len, crop.left, crop.top + r, borderPaint);
        canvas.drawLine(crop.left, crop.top, crop.left + r + len * 0.6f, crop.top, borderPaint);
        // top-right
        canvas.drawLine(crop.right - len, crop.top, crop.right - r, crop.top, borderPaint);
        canvas.drawLine(crop.right, crop.top + r, crop.right, crop.top + r + len, borderPaint);
        // bottom-left
        canvas.drawLine(crop.left, crop.bottom - len, crop.left, crop.bottom - r, borderPaint);
        canvas.drawLine(crop.left, crop.bottom, crop.left + r + len, crop.bottom, borderPaint);
        // bottom-right
        canvas.drawLine(crop.right - len, crop.bottom, crop.right - r, crop.bottom, borderPaint);
        canvas.drawLine(crop.right, crop.bottom - r, crop.right, crop.bottom - r - len, borderPaint);
    }
}
