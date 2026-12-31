package com.carlauncher.home.services;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * In-app update checker/downloader/installer. The update manifest and APK live in Meeru's public
 * repository; the user only ever sees "checking", progress and Android's own install prompt.
 */
public class Updater {
    // Never shown in the UI — the update source stays an implementation detail.
    private static final String VERSION_URL = "https://raw.githubusercontent.com/meersgit-101/meeru/main/version.json";
    private static final String APK_BASE_URL = "https://raw.githubusercontent.com/meersgit-101/meeru/main/";
    private static final String USER_AGENT = "Meeru-Updater";

    public static class Info {
        public final int versionCode;
        public final String versionName;
        public final String apkUrl;
        public final String sha256;
        public final String notes;

        Info(int versionCode, String versionName, String apkUrl, String sha256, String notes) {
            this.versionCode = versionCode;
            this.versionName = versionName == null ? "" : versionName;
            this.apkUrl = apkUrl == null ? "" : apkUrl;
            this.sha256 = sha256 == null ? "" : sha256.trim().toLowerCase();
            this.notes = notes == null ? "" : notes;
        }
    }

    public interface Callback {
        void onChecking();
        void onUpdateAvailable(Info info);
        void onProgress(int percent);
        void onDownloaded(File apk);
        void onUpToDate(String currentVersion);
        void onError(String message);
    }

    private Updater() {}

    public static String currentVersionName(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Exception e) {
            return "";
        }
    }

    public static int currentVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 28) return (int) pi.getLongVersionCode();
            return pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static boolean needsInstallPermission(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return false;
        try {
            return !ctx.getPackageManager().canRequestPackageInstalls();
        } catch (Throwable t) {
            return false;
        }
    }

    public static Intent installPermissionIntent(Context ctx) {
        Intent i = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:" + ctx.getPackageName()));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return i;
    }

    /** Check the update manifest on a background thread and, when newer, download the APK. */
    public static void checkAndDownload(final Context ctx, final Callback cb) {
        final Context app = ctx.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        main.post(cb::onChecking);
        Thread t = new Thread(() -> {
            try {
                Info info = fetchInfo();
                int current = currentVersionCode(app);
                if (info.versionCode <= current) {
                    String cur = currentVersionName(app);
                    main.post(() -> cb.onUpToDate(cur));
                    return;
                }
                if (info.apkUrl.isEmpty()) {
                    main.post(() -> cb.onError("Update information is incomplete. Try again later."));
                    return;
                }
                main.post(() -> cb.onUpdateAvailable(info));
                File out = new File(app.getCacheDir(), "meeru-update-" + info.versionCode + ".apk");
                if (out.exists()) {
                    try { //noinspection ResultOfMethodCallIgnored
                        out.delete();
                    } catch (Exception ignored) {}
                }
                download(info, out, p -> main.post(() -> cb.onProgress(p)));
                if (!info.sha256.isEmpty()) {
                    String actual = sha256(out);
                    if (!info.sha256.equalsIgnoreCase(actual)) {
                        //noinspection ResultOfMethodCallIgnored
                        out.delete();
                        main.post(() -> cb.onError("The downloaded update failed its integrity check. Try again."));
                        return;
                    }
                }
                main.post(() -> cb.onDownloaded(out));
            } catch (Exception e) {
                main.post(() -> cb.onError("Couldn't check for updates. Check your internet connection and try again."));
            }
        }, "meeru-updater");
        t.setDaemon(true);
        t.start();
    }

    private interface Progress { void onPercent(int p); }

    private static Info fetchInfo() throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(VERSION_URL).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", USER_AGENT);
            c.setRequestProperty("Cache-Control", "no-cache");
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    sb.append(line).append('\n');
                    if (sb.length() > 65536) break;
                }
            }
            JSONObject o = new JSONObject(sb.toString());
            int vc = o.optInt("versionCode", 0);
            String vn = o.optString("versionName", "");
            String apk = o.optString("apk", o.optString("url", ""));
            String apkUrl = apk.startsWith("http://") || apk.startsWith("https://") ? apk : (APK_BASE_URL + apk);
            return new Info(vc, vn, apkUrl, o.optString("sha256", ""), o.optString("notes", ""));
        } finally {
            if (c != null) try { c.disconnect(); } catch (Exception ignored) {}
        }
    }

    private static void download(Info info, File out, Progress prog) throws Exception {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(info.apkUrl).openConnection();
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setRequestProperty("User-Agent", USER_AGENT);
            c.setInstanceFollowRedirects(true);
            int code = c.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            long total = c.getContentLengthLong();
            try (InputStream in = c.getInputStream(); OutputStream fo = new FileOutputStream(out)) {
                byte[] buf = new byte[16384];
                long done = 0;
                int lastPct = -1;
                int n;
                while ((n = in.read(buf)) > 0) {
                    fo.write(buf, 0, n);
                    done += n;
                    if (total > 0) {
                        int pct = (int) Math.min(99, done * 100L / total);
                        if (pct >= lastPct + 2) {
                            lastPct = pct;
                            prog.onPercent(pct);
                        }
                    }
                }
                fo.flush();
            }
            prog.onPercent(100);
        } finally {
            if (c != null) try { c.disconnect(); } catch (Exception ignored) {}
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b & 0xFF));
        return sb.toString();
    }

    /**
     * Hand the downloaded APK to Android's PackageInstaller. The system shows its own confirmation
     * prompt; no browser is involved. If "Install unknown apps" is not allowed yet this throws
     * SecurityException and the caller should open {@link #installPermissionIntent(Context)} first.
     */
    public static void install(Context ctx, File apk) throws Exception {
        PackageInstaller pi = ctx.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setSize(apk.length());
        int sessionId = pi.createSession(params);
        PackageInstaller.Session session = pi.openSession(sessionId);
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("meeru-update.apk", 0, apk.length())) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                session.fsync(out);
            }
        } catch (Exception e) {
            try { session.abandon(); } catch (Exception ignored) {}
            throw e;
        } finally {
            try { session.close(); } catch (Exception ignored) {}
        }
        Intent result = new Intent(UpdateInstallReceiver.ACTION_INSTALL_RESULT);
        result.setClass(ctx, UpdateInstallReceiver.class);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
        PendingIntent pending = PendingIntent.getBroadcast(ctx, sessionId, result, flags);
        session.commit(pending.getIntentSender());
    }
}
