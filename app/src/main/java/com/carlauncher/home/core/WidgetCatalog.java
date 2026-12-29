package com.carlauncher.home.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Home-screen widget catalogue + pure list logic (select up to 5, remove, replace, hide OBD-only
 * widgets while no adapter is connected). Kept free of Android imports so it is unit-testable on the JVM.
 */
public class WidgetCatalog {
    public static final int MAX_WIDGETS = 5;
    /** Every selectable widget id, in picker order. */
    public static final String[] IDS = {"rpm", "coolant", "battery", "fuel", "speed", "weather", "trip", "date", "gps"};
    /** Picker names. */
    public static final String[] NAMES = {
            "Engine RPM", "Coolant temp", "Battery voltage", "Fuel level", "Speed (OBD / GPS)",
            "Weather", "Trip time & distance", "Date", "GPS speed"
    };
    /** Classic tile titles. */
    public static final String[] TITLES = {"RPM", "COOLANT", "BATTERY", "FUEL", "SPEED", "WEATHER", "TRIP", "DATE", "GPS SPEED"};
    /** Showroom stage pill titles (outside temperature reads "OUTSIDE" like the reference). */
    public static final String[] STAGE_TITLES = {"RPM", "COOLANT", "BATTERY", "FUEL", "SPEED", "OUTSIDE", "TRIP", "DATE", "GPS SPEED"};
    /** Default widget set: 5 widgets, includes weather + trip so a car without OBD still shows live tiles. */
    public static final String[] DEFAULTS = {"rpm", "coolant", "battery", "weather", "trip"};

    private WidgetCatalog() {}

    public static boolean isValid(String id) {
        if (id == null) return false;
        for (String s : IDS) if (s.equals(id)) return true;
        return false;
    }

    public static boolean isObdDependent(String id) {
        return "rpm".equals(id) || "coolant".equals(id) || "battery".equals(id) || "fuel".equals(id);
    }

    public static int indexOf(String id) {
        for (int i = 0; i < IDS.length; i++) if (IDS[i].equals(id)) return i;
        return -1;
    }

    public static String pickerName(String id) {
        int i = indexOf(id);
        return i < 0 ? id : NAMES[i];
    }

    public static String title(String id) {
        int i = indexOf(id);
        return i < 0 ? (id == null ? "" : id.toUpperCase(java.util.Locale.US)) : TITLES[i];
    }

    public static String stageTitle(String id) {
        int i = indexOf(id);
        return i < 0 ? (id == null ? "" : id.toUpperCase(java.util.Locale.US)) : STAGE_TITLES[i];
    }

    /** Parse a CSV list: valid ids only, no duplicates, at most {@link #MAX_WIDGETS}. Empty result → defaults. */
    public static String[] parse(String csv) {
        List<String> out = new ArrayList<>();
        if (csv != null) {
            for (String part : csv.split(",")) {
                String id = part == null ? "" : part.trim();
                if (isValid(id) && !out.contains(id) && out.size() < MAX_WIDGETS) out.add(id);
            }
        }
        if (out.isEmpty()) return DEFAULTS.clone();
        return out.toArray(new String[0]);
    }

    /** Normalise any array/iterable list of ids (drops invalid + duplicates, caps at max). */
    public static String[] normalize(String[] in) {
        List<String> out = new ArrayList<>();
        if (in != null) {
            for (String raw : in) {
                String id = raw == null ? "" : raw.trim();
                if (isValid(id) && !out.contains(id) && out.size() < MAX_WIDGETS) out.add(id);
            }
        }
        if (out.isEmpty()) return DEFAULTS.clone();
        return out.toArray(new String[0]);
    }

    public static String toCsv(String[] list) {
        StringBuilder sb = new StringBuilder();
        if (list != null) {
            for (String id : list) {
                if (id == null || id.trim().isEmpty()) continue;
                if (sb.length() > 0) sb.append(',');
                sb.append(id.trim());
            }
        }
        return sb.toString();
    }

    public static int count(String[] list) {
        return list == null ? 0 : list.length;
    }

    public static boolean contains(String[] list, String id) {
        if (list == null || id == null) return false;
        for (String s : list) if (id.equals(s)) return true;
        return false;
    }

    /** Add a widget at the end; returns the same list when full, invalid or already present. */
    public static String[] add(String[] list, String id) {
        String[] cur = list == null ? new String[0] : list;
        if (!isValid(id) || contains(cur, id) || cur.length >= MAX_WIDGETS) return cur.clone();
        String[] out = new String[cur.length + 1];
        System.arraycopy(cur, 0, out, 0, cur.length);
        out[cur.length] = id;
        return out;
    }

    public static String[] remove(String[] list, String id) {
        if (list == null) return new String[0];
        List<String> out = new ArrayList<>();
        for (String s : list) if (s != null && !s.equals(id)) out.add(s);
        return out.toArray(new String[0]);
    }

    /**
     * Replace oldId with newId in place. If newId is already shown elsewhere the old slot is removed
     * instead so no widget is ever duplicated.
     */
    public static String[] replace(String[] list, String oldId, String newId) {
        if (!isValid(newId) || list == null) return list == null ? new String[0] : list.clone();
        if (newId.equals(oldId)) return list.clone();
        boolean dup = false;
        List<String> out = new ArrayList<>();
        for (String s : list) {
            if (s == null) continue;
            if (s.equals(oldId)) { out.add(newId); continue; }
            if (s.equals(newId)) { dup = true; continue; }
            out.add(s);
        }
        if (dup) {
            out.clear();
            for (String s : list) if (s != null && !s.equals(oldId)) out.add(s);
        }
        return normalize(out.toArray(new String[0]));
    }

    /** Widgets that can actually be shown right now: OBD-only widgets are skipped while no adapter is connected. */
    public static String[] visible(String[] list, boolean obdConnected) {
        if (list == null) return new String[0];
        List<String> out = new ArrayList<>();
        for (String s : list) {
            if (s == null || s.trim().isEmpty()) continue;
            if (!obdConnected && isObdDependent(s)) continue;
            out.add(s);
        }
        return out.toArray(new String[0]);
    }

    public static int visibleCount(String[] list, boolean obdConnected) {
        return visible(list, obdConnected).length;
    }
}
