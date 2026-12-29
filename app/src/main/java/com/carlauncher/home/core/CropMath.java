package com.carlauncher.home.core;

/**
 * Pure geometry helpers for the custom car photo cropper.
 * The studio stage frames custom photos at 820:366 logical units (see StudioCarView.drawCustomPhoto),
 * so photos are cropped to that same aspect ratio and always cover the crop window.
 */
public class CropMath {
    /** Crop aspect ratio (width / height) used by the studio photo frame. */
    public static final float ASPECT = 820f / 366f;
    public static final int OUTPUT_WIDTH = 1600;
    public static final int OUTPUT_HEIGHT = Math.round(OUTPUT_WIDTH / ASPECT);

    private CropMath() {}

    /** Minimum display scale so the bitmap covers a crop window of size cropW x cropH. */
    public static float minScale(float cropW, float cropH, float bmpW, float bmpH) {
        if (bmpW <= 0f || bmpH <= 0f || cropW <= 0f || cropH <= 0f) return 1f;
        return Math.max(cropW / bmpW, cropH / bmpH);
    }

    public static float clampScale(float scale, float minScale, float maxScale) {
        if (Float.isNaN(scale) || scale <= 0f) return minScale;
        return Math.max(minScale, Math.min(maxScale, scale));
    }

    /**
     * Clamp the bitmap centre offset (tx, ty) relative to the view centre so that the bitmap always
     * covers the crop window. All values are in view pixels:
     * bitmap left = cx + tx - bmpW*scale/2, crop centre at (cx, cy) is implied by using cropW/cropH.
     * cropLeft..cropBottom are absolute view coordinates.
     */
    public static float clampTx(float tx, float bmpW, float scale, float cropLeft, float cropRight, float cx) {
        float halfW = bmpW * scale / 2f;
        // left edge <= cropLeft  →  tx <= cropLeft - cx + halfW
        // right edge >= cropRight → tx >= cropRight - cx - halfW
        float max = cropLeft - cx + halfW;
        float min = cropRight - cx - halfW;
        if (min > max) return (min + max) / 2f;
        return Math.max(min, Math.min(max, tx));
    }

    public static float clampTy(float ty, float bmpH, float scale, float cropTop, float cropBottom, float cy) {
        float halfH = bmpH * scale / 2f;
        float max = cropTop - cy + halfH;
        float min = cropBottom - cy - halfH;
        if (min > max) return (min + max) / 2f;
        return Math.max(min, Math.min(max, ty));
    }

    /** X coordinate of bitmap pixel 0 in view space. */
    public static float bitmapLeft(float cx, float tx, float bmpW, float scale) {
        return cx + tx - bmpW * scale / 2f;
    }

    public static float bitmapTop(float cy, float ty, float bmpH, float scale) {
        return cy + ty - bmpH * scale / 2f;
    }

    /** Source rectangle (in bitmap pixels) visible inside the crop window, clamped to the bitmap. */
    public static float[] sourceRect(float cx, float cy, float tx, float ty, float scale,
                                     float bmpW, float bmpH, float cropLeft, float cropTop, float cropRight, float cropBottom) {
        float left = bitmapLeft(cx, tx, bmpW, scale);
        float top = bitmapTop(cy, ty, bmpH, scale);
        float sx = (cropLeft - left) / scale;
        float sy = (cropTop - top) / scale;
        float sw = (cropRight - cropLeft) / scale;
        float sh = (cropBottom - cropTop) / scale;
        sx = Math.max(0f, Math.min(bmpW - 1f, sx));
        sy = Math.max(0f, Math.min(bmpH - 1f, sy));
        sw = Math.max(1f, Math.min(bmpW - sx, sw));
        sh = Math.max(1f, Math.min(bmpH - sy, sh));
        return new float[]{sx, sy, sw, sh};
    }

    /** Output pixel size for the cropped bitmap (fixed studio frame, independent of source size). */
    public static int[] outputSize() {
        return new int[]{OUTPUT_WIDTH, OUTPUT_HEIGHT};
    }

    /** New centre offset when zooming around a focal point (fx, fy) in view pixels. */
    public static float zoomTx(float tx, float newScale, float oldScale, float fx, float cx) {
        if (oldScale <= 0f) return tx;
        return (fx - cx) - (fx - cx - tx) * (newScale / oldScale);
    }

    public static float zoomTy(float ty, float newScale, float oldScale, float fy, float cy) {
        if (oldScale <= 0f) return ty;
        return (fy - cy) - (fy - cy - ty) * (newScale / oldScale);
    }
}
