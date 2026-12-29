package com.carlauncher.home.services;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Lightweight OpenStreetMap tile loader for the home map card.
 * Fetches a small 2x2 tile mosaic (zoom 12), caches it on disk and respects OSM attribution.
 * Falls back to the procedural dark vector map in MapPreviewView when offline.
 */
public class MapTileLoader {
    public interface Callback {
        void onTiles(Bitmap mosaic, boolean network);
    }

    private static final int TILE = 256;
    private static final String UA = "MeeruHeadunit/1.0 (Android car launcher; OpenStreetMap tile client)";

    public static void load(Context ctx, double lat, double lon, int zoom, int cols, int rows, Callback cb) {
        final Context app = ctx.getApplicationContext();
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            Bitmap result = null;
            boolean net = false;
            try {
                double n = Math.pow(2.0, zoom);
                double xf = (lon + 180.0) / 360.0 * n;
                double latRad = Math.toRadians(lat);
                double yf = (1.0 - Math.log(Math.tan(latRad) + 1.0 / Math.cos(latRad)) / Math.PI) / 2.0 * n;
                int cx = (int) Math.floor(xf);
                int cy = (int) Math.floor(yf);
                int x0 = cx - (cols - 1) / 2;
                int y0 = cy - (rows - 1) / 2;
                Bitmap mosaic = Bitmap.createBitmap(cols * TILE, rows * TILE, Bitmap.Config.RGB_565);
                Canvas c = new Canvas(mosaic);
                boolean any = false;
                for (int r = 0; r < rows; r++) {
                    for (int col = 0; col < cols; col++) {
                        Bitmap t = loadTile(app, zoom, x0 + col, y0 + r);
                        if (t != null) {
                            c.drawBitmap(t, col * TILE, r * TILE, null);
                            any = true;
                        }
                    }
                }
                if (any) result = mosaic; else mosaic.recycle();
            } catch (Throwable ignored) {}
            final Bitmap fin = result;
            final boolean finNet = net;
            main.post(() -> cb.onTiles(fin, finNet));
        }, "meeru-osm").start();
    }

    private static Bitmap loadTile(Context ctx, int z, int x, int y) {
        if (x < 0 || y < 0 || x >= (1 << z) || y >= (1 << z)) return null;
        File dir = new File(ctx.getCacheDir(), "osm");
        if (!dir.exists()) dir.mkdirs();
        File f = new File(dir, String.format(Locale.US, "v1_%d_%d_%d.png", z, x, y));
        boolean freshly = false;
        // Use cache if younger than 7 days
        if (f.exists() && f.length() > 200 && System.currentTimeMillis() - f.lastModified() < 7L * 24 * 3600 * 1000) {
            Bitmap b = decode(f.getAbsolutePath());
            if (b != null) return b;
        }
        HttpURLConnection conn = null;
        try {
            URL url = new URL(String.format(Locale.US, "https://tile.openstreetmap.org/%d/%d/%d.png", z, x, y));
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(7000);
            conn.setRequestProperty("User-Agent", UA);
            if (conn.getResponseCode() == 200) {
                File tmp = new File(dir, f.getName() + ".tmp");
                try (InputStream in = conn.getInputStream(); FileOutputStream out = new FileOutputStream(tmp)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                if (tmp.length() > 200) {
                    if (f.exists()) f.delete();
                    tmp.renameTo(f);
                    freshly = true;
                } else tmp.delete();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        if ((freshly || f.exists()) && f.length() > 200) return decode(f.getAbsolutePath());
        return null;
    }

    private static Bitmap decode(String path) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeFile(path, o);
        } catch (Throwable t) {
            return null;
        }
    }
}
