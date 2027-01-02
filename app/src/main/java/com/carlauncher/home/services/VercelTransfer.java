package com.carlauncher.home.services;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.carlauncher.home.core.Prefs;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Internet-based phone -> Meeru car photo transfer via a Vercel serverless endpoint.
 * The head unit shows a public https://... QR with a 6-digit pairing code; the phone opens it
 * in any mobile browser (no shared Wi-Fi needed), uploads a JPEG/PNG, and Meeru polls the
 * endpoint until the photo arrives. No credentials or images are stored on this device beyond
 * the received custom car photo.
 */
public class VercelTransfer {
    public interface Listener {
        void onPhotoReceived(File imageFile);
        void onState(boolean active, String message);
    }

    private final Context ctx;
    private final Prefs prefs;
    private final String code;
    private final String baseUrl;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean running = true;
    private Thread pollThread;

    public VercelTransfer(Context ctx, Prefs prefs, String code, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = prefs;
        this.code = code;
        this.listener = listener;
        String u = prefs.transferServerUrl();
        if (u == null) u = "";
        u = u.trim();
        while (u.endsWith("/")) u = u.substring(0, u.length() - 1);
        this.baseUrl = u;
    }

    public static boolean isConfigured(Prefs prefs) {
        String u = prefs.transferServerUrl();
        return u != null && (u.startsWith("https://") || u.startsWith("http://"));
    }

    public String qrUrl() {
        return baseUrl + "/?c=" + code;
    }

    public void start() {
        if (!isConfigured(prefs)) {
            main.post(() -> listener.onState(false, "Set your Vercel transfer URL in Settings first."));
            return;
        }
        main.post(() -> listener.onState(true, qrUrl()));
        pollThread = new Thread(this::pollLoop, "meeru-vercel-transfer");
        pollThread.setDaemon(true);
        pollThread.start();
    }

    public void stop() { running = false; }

    private void pollLoop() {
        long started = System.currentTimeMillis();
        while (running && System.currentTimeMillis() - started < 15L * 60 * 1000) {
            try {
                String url = baseUrl + "/api/meeru-transfer?c=" + code;
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setRequestMethod("GET");
                c.setConnectTimeout(8000);
                c.setReadTimeout(12000);
                int rc = c.getResponseCode();
                if (rc == 200) {
                    byte[] body = readAll(c.getInputStream());
                    String json = new String(body, StandardCharsets.UTF_8);
                    File img = extractBase64(json);
                    if (img != null) {
                        final File file = img;
                        running = false;
                        main.post(() -> listener.onPhotoReceived(file));
                        return;
                    }
                } else if (rc == 404 || rc == 410) {
                    // Pairing code expired on server; keep waiting or let it time out.
                }
                c.disconnect();
            } catch (Throwable ignored) {}
            try { Thread.sleep(2500); } catch (InterruptedException e) { return; }
        }
        if (running) {
            running = false;
            main.post(() -> listener.onState(false, "Transfer timed out — try again."));
        }
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        try (InputStream s = in) {
            while ((n = s.read(buf)) > 0) out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    /** Parse {"image":"<base64>","mime":"image/png"} (JSON may be wrapped or prefixed). */
    private File extractBase64(String json) {
        if (json == null) return null;
        int i = json.indexOf("\"image\"");
        if (i < 0) return null;
        int colon = json.indexOf(':', i);
        if (colon < 0) return null;
        int q1 = json.indexOf('"', colon);
        if (q1 < 0) return null;
        int q2 = json.indexOf('"', q1 + 1);
        if (q2 < 0) return null;
        String b64 = json.substring(q1 + 1, q2).trim();
        if (b64.isEmpty()) return null;
        try {
            byte[] bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT);
            if (bytes.length < 512 || bytes.length > 25 * 1024 * 1024) return null;
            File f = new File(ctx.getFilesDir(), "custom_car_transfer.img");
            try (FileOutputStream fo = new FileOutputStream(f)) { fo.write(bytes); }
            return f;
        } catch (Throwable t) {
            return null;
        }
    }
}
