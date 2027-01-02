package com.carlauncher.home.core;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;

import java.io.File;
import java.io.InputStream;

/** Loads custom car photos (content://, file:// or plain paths) downscaled for the studio stage. */
public class CarBitmaps {

    public static boolean hasCustomCar(Context ctx, Prefs p) {
        return load(ctx, p.customPhotoUri(), 1) != null;
    }

    public static Bitmap loadFromPrefs(Context ctx, Prefs p, int maxDim) {
        return load(ctx, p.customPhotoUri(), maxDim);
    }

    public static Bitmap load(Context ctx, String uriStr, int maxDim) {
        if (uriStr == null || uriStr.trim().isEmpty()) return null;
        try {
            Uri uri = Uri.parse(uriStr);
            // Fast path for app-private files
            if ("file".equals(uri.getScheme()) || uri.getScheme() == null) {
                File f = new File(uri.getScheme() == null ? uriStr : uri.getPath());
                if (f.exists()) {
                    Bitmap b = decodeFile(f.getAbsolutePath(), maxDim);
                    if (b != null) return b;
                }
            }
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                BitmapFactory.decodeStream(in, null, bounds);
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int m = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim > 0 && m / sample > maxDim) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) return null;
                return BitmapFactory.decodeStream(in, null, opts);
            }
        } catch (Throwable t) {
            return null;
        }
    }

    public static Bitmap decodeFile(String path, int maxDim) {
        try {
            File f = new File(path);
            if (!f.exists()) return null;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null;
            int sample = 1;
            int m = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxDim > 0 && m / sample > maxDim) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            return BitmapFactory.decodeFile(path, opts);
        } catch (Throwable t) {
            return null;
        }
    }

    /** True if the bitmap carries real transparency (PNG with alpha channel). */
    public static boolean hasAlpha(Bitmap b) {
        if (b == null || b.isRecycled()) return false;
        if (!b.hasAlpha()) return false;
        int w = b.getWidth(), h = b.getHeight();
        int step = Math.max(1, Math.min(w, h) / 64);
        for (int y = 0; y < h; y += step) {
            for (int x = 0; x < w; x += step) {
                if ((b.getPixel(x, y) >>> 24) < 250) return true;
            }
        }
        return false;
    }

    /** Write any bitmap to the custom car photo slot, preserving PNG transparency when present. */
    public static File saveBitmap(Context ctx, Bitmap b) {
        if (b == null || b.isRecycled()) return null;
        try {
            File out = new File(ctx.getFilesDir(), "custom_car_photo.img");
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(out)) {
                if (hasAlpha(b)) {
                    b.compress(Bitmap.CompressFormat.PNG, 100, fo);
                } else {
                    b.compress(Bitmap.CompressFormat.JPEG, 92, fo);
                }
            }
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * Apply a cropped custom car photo: saves it and updates prefs (first custom photo also gets a
     * sensible default name). Returns true on success.
     */
    public static boolean applyCroppedPhoto(Context ctx, Prefs p, Bitmap cropped) {
        File saved = saveBitmap(ctx, cropped);
        if (saved == null) return false;
        boolean firstCustom = p.customPhotoUri().isEmpty();
        p.setCustomPhotoUri("file://" + saved.getAbsolutePath());
        if (firstCustom) {
            String n = p.customCarName();
            if (n == null || n.isEmpty() || n.equals("Custom Build")) p.setCustomCarName("My Custom Build");
        }
        return true;
    }

    /** Copy an incoming image stream into app storage as custom_car_photo.img. */
    public static File saveIncoming(Context ctx, Uri uri, int maxDim) {
        try {
            Bitmap b = load(ctx, uri.toString(), maxDim);
            if (b == null) return null;
            File out = new File(ctx.getFilesDir(), "custom_car_photo.img");
            try (java.io.FileOutputStream fo = new java.io.FileOutputStream(out)) {
                if (hasAlpha(b)) b.compress(Bitmap.CompressFormat.PNG, 100, fo);
                else b.compress(Bitmap.CompressFormat.JPEG, 92, fo);
            }
            b.recycle();
            return out;
        } catch (Throwable t) {
            return null;
        }
    }
}
