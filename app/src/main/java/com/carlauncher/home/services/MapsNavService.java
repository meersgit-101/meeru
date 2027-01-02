package com.carlauncher.home.services;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads Google Maps' ongoing navigation notification so the home map widget can show the live
 * instruction / distance / ETA while navigation runs. Only active navigation notifications are
 * kept, in memory; nothing is stored or uploaded. Requires the user to grant Notification access.
 */
public class MapsNavService extends NotificationListenerService {
    public static final String MAPS_PKG = "com.google.android.apps.maps";
    /** Openheadunit / Android Auto navigation host packages (any can drive the live map widget). */
    private static final String[] OTHER_NAV_PACKAGES = {
            "com.google.android.projection.gearhead",      // Android Auto
            "com.openheadunit.app",                        // Openheadunit
            "com.openheadunit",
            "com.waze",
            "com.mapbox.navigation.directions",
            "net.osmand",
            "com.here.app.maps"
    };

    private static boolean isNavPackage(String pkg) {
        if (pkg == null) return false;
        if (MAPS_PKG.equals(pkg)) return true;
        String lower = pkg.toLowerCase(Locale.US);
        if (lower.contains("openheadunit") || lower.contains("androidauto") || lower.contains("gearhead")) return true;
        for (String p : OTHER_NAV_PACKAGES) if (p.equals(pkg)) return true;
        return false;
    }

    @Override public void onListenerConnected() {
        super.onListenerConnected();
        MapsNavStore.clear();
        try {
            StatusBarNotification[] active = getActiveNotifications();
            if (active != null) {
                for (StatusBarNotification sbn : active) onNotificationPosted(sbn);
            }
        } catch (Throwable ignored) {}
    }

    @Override public void onListenerDisconnected() {
        super.onListenerDisconnected();
        MapsNavStore.clear();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || sbn.getNotification() == null) return;
        if (!isNavPackage(sbn.getPackageName())) return;
        Notification n = sbn.getNotification();
        Bundle ex = n.extras;
        String key = sbn.getKey() == null ? "" : sbn.getKey();
        if (!looksLikeNavigation(n, ex)) {
            // A previously navigation-flagged notification from Maps may have been replaced by a
            // non-navigation one under the same key.
            MapsNavStore.remove(key);
            return;
        }
        String title = clean(str(ex, Notification.EXTRA_TITLE_BIG));
        if (title.isEmpty()) title = clean(str(ex, Notification.EXTRA_TITLE));
        String text = clean(str(ex, Notification.EXTRA_TEXT));
        String sub = clean(str(ex, Notification.EXTRA_SUB_TEXT));
        String info = clean(str(ex, Notification.EXTRA_INFO_TEXT));
        String big = clean(str(ex, Notification.EXTRA_BIG_TEXT));
        String lines = joinLines(ex);

        // Google Maps often splits the manoeuvre: title "Turn right", text "onto Main Street".
        List<String> details = new ArrayList<>();
        String combinedTitle = title;
        if (!text.isEmpty()) {
            String lower = text.toLowerCase(Locale.US);
            boolean continuesTitle = !title.isEmpty() && text.length() <= 42
                    && (lower.startsWith("onto ") || lower.startsWith("on ") || lower.startsWith("toward ")
                    || lower.startsWith("towards ") || lower.startsWith("for ") || lower.startsWith("at ")
                    || lower.startsWith("in ") || lower.startsWith("via ") || lower.startsWith("to "));
            if (title.isEmpty()) {
                combinedTitle = text;
            } else if (continuesTitle) {
                combinedTitle = title + " " + text;
            } else {
                details.add(text);
            }
        }
        if (!sub.isEmpty()) details.add(sub);
        if (!info.isEmpty()) details.add(info);
        if (!big.isEmpty() && !big.equals(text) && !big.equals(title) && !big.equals(combinedTitle)) details.add(big);
        if (!lines.isEmpty()) {
            for (String piece : lines.split(" · ")) {
                if (!piece.isEmpty() && !details.contains(piece)) details.add(piece);
            }
        }
        String detail = joinUnique(details, " · ");
        if (combinedTitle.length() > 96) combinedTitle = combinedTitle.substring(0, 95) + "…";
        if (detail.length() > 150) detail = detail.substring(0, 149) + "…";
        MapsNavStore.put(key, combinedTitle, detail, System.currentTimeMillis());
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        if (sbn.getKey() != null) MapsNavStore.remove(sbn.getKey());
    }

    private static boolean looksLikeNavigation(Notification n, Bundle ex) {
        String cat = n.category == null ? "" : n.category.toLowerCase(Locale.US);
        if (Notification.CATEGORY_NAVIGATION.equals(cat) || "navigation".equals(cat) || "cat_navigation".equals(cat)
                || cat.contains("nav")) return true;
        if (ex == null) return false;
        CharSequence template = ex.getCharSequence(Notification.EXTRA_TEMPLATE);
        String tmpl = template == null ? "" : template.toString().toLowerCase(Locale.US);
        if (tmpl.contains("navigation")) return true;
        // Some Maps builds use a custom navigation template without setting the category.
        if ((n.flags & Notification.FLAG_ONGOING_EVENT) == 0) return false;
        String title = str(ex, Notification.EXTRA_TITLE);
        String text = str(ex, Notification.EXTRA_TEXT);
        String info = str(ex, Notification.EXTRA_INFO_TEXT);
        String all = (title + " " + text + " " + info).toLowerCase(Locale.US);
        if (all.trim().isEmpty()) return false;
        boolean cue = all.contains("turn") || all.contains("left") || all.contains("right")
                || all.contains("continue") || all.contains("merge") || all.contains("exit")
                || all.contains("arrive") || all.contains("destination") || all.contains("rerouting")
                || all.contains("head ") || all.contains("keep ") || all.contains("roundabout")
                || all.contains("take the") || all.contains("onto ");
        boolean measure = all.contains(" min") || all.contains(" km") || all.contains(" mi")
                || all.matches(".*\\b\\d+\\s*(m|ft)\\b.*");
        return cue && measure;
    }

    private static String str(Bundle ex, String key) {
        if (ex == null) return "";
        try {
            CharSequence cs = ex.getCharSequence(key);
            return cs == null ? "" : cs.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    private static String joinLines(Bundle ex) {
        if (ex == null) return "";
        try {
            CharSequence[] arr = ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
            if (arr == null) return "";
            List<String> out = new ArrayList<>();
            for (CharSequence cs : arr) {
                String s = clean(cs == null ? "" : cs.toString());
                if (!s.isEmpty() && !out.contains(s)) out.add(s);
            }
            return joinUnique(out, " · ");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String joinUnique(List<String> items, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (s == null || s.isEmpty()) continue;
            if (sb.indexOf(s) >= 0) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(s);
        }
        return sb.toString();
    }

    private static String clean(String s) {
        if (s == null) return "";
        return s.replace('\n', ' ').replace('\r', ' ').replaceAll("\\s+", " ").trim();
    }
}
