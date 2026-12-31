package com.carlauncher.home.services;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * In-memory snapshot of the active Google Maps navigation notification(s), read by the home
 * map widget. Populated by {@link MapsNavService} when the user grants notification access.
 */
public class MapsNavStore {
    public static class NavInfo {
        public final String title;
        public final String detail;
        public final long updatedAt;

        public NavInfo(String title, String detail, long updatedAt) {
            this.title = title == null ? "" : title;
            this.detail = detail == null ? "" : detail;
            this.updatedAt = updatedAt;
        }
    }

    private static final Map<String, NavInfo> ACTIVE = new LinkedHashMap<>();

    private MapsNavStore() {}

    public static synchronized void put(String key, String title, String detail, long updatedAt) {
        String k = key == null ? "" : key;
        ACTIVE.put(k, new NavInfo(title, detail, updatedAt));
    }

    public static synchronized void remove(String key) {
        if (key != null) ACTIVE.remove(key);
    }

    public static synchronized void clear() {
        ACTIVE.clear();
    }

    /** Most recently updated active navigation notification, or null when navigation is not running. */
    public static synchronized NavInfo get() {
        NavInfo best = null;
        for (NavInfo n : ACTIVE.values()) {
            if (best == null || n.updatedAt >= best.updatedAt) best = n;
        }
        return best;
    }
}
