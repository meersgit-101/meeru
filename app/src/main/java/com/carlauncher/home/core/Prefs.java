package com.carlauncher.home.core;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;

/** Central SharedPreferences store for Meeru. */
public class Prefs {
    private static final String FILE = "meeru_prefs";
    private static Prefs sInstance;
    private final SharedPreferences sp;

    private Prefs(Context ctx) {
        sp = ctx.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
        if (sp.getLong(K_TRIAL_START, 0L) == 0L) {
            sp.edit().putLong(K_TRIAL_START, System.currentTimeMillis()).apply();
        }
    }

    public static synchronized Prefs get(Context ctx) {
        if (sInstance == null) sInstance = new Prefs(ctx);
        return sInstance;
    }

    // Keys
    private static final String K_ONBOARDED = "onboarded";
    private static final String K_THEME = "theme";
    private static final String K_DAY_MODE = "day_mode"; // 0=Auto sunset, 1=Always dark, 2=Always light, 3=Headlight sync
    private static final String K_VEHICLE_ID = "vehicle_id";
    private static final String K_PAINT = "paint_color";
    private static final String K_RIM = "rim_style";
    private static final String K_PLATE_PROV = "plate_province";
    private static final String K_PLATE_TEXT = "plate_text";
    private static final String K_CUSTOM_PHOTO = "custom_photo_uri";
    private static final String K_CUSTOM_NAME = "custom_car_name";
    private static final String K_GEMINI_KEY = "gemini_api_key";
    private static final String K_WELCOME = "welcome_enabled";
    private static final String K_GREETING = "greeting_mode"; // 0=Chime, 1=Spoken, 2=Custom audio, 3=Silent
    private static final String K_CUSTOM_AUDIO = "custom_audio_uri";
    private static final String K_CUSTOM_AUDIO_NAME = "custom_audio_name";
    private static final String K_GOODBYE = "goodbye_enabled";
    private static final String K_GOODBYE_DELAY = "goodbye_delay_sec";
    private static final String K_OBD_TYPE = "obd_type"; // 0=None, 1=Bluetooth, 2=Wi-Fi
    private static final String K_OBD_BT_NAME = "obd_bt_name";
    private static final String K_OBD_BT_MAC = "obd_bt_mac";
    private static final String K_OBD_WIFI_IP = "obd_wifi_ip";
    private static final String K_OBD_WIFI_PORT = "obd_wifi_port";
    private static final String K_AA_BRIDGE = "aa_bridge"; // 0=OpenHeadunit, 1=DiAuto, 2=None
    private static final String K_OPENHU_DEVICE = "openhu_device_name";
    private static final String K_OPENHU_MAC = "openhu_mac";
    private static final String K_AA_CUSTOM_PKG = "aa_custom_package";
    private static final String K_CITY_INDEX = "city_index";
    private static final String K_TILES = "tiles";
    private static final String K_TRIAL_START = "trial_start_ms";
    private static final String K_ACTIVATED = "activated";
    private static final String K_ACTIVATION_CODE = "activation_code";
    private static final String K_BEST_060 = "best_0_60";
    private static final String K_BEST_080 = "best_0_80";
    private static final String K_BEST_100 = "best_0_100";
    private static final String K_VIS_MIC = "visualizer_mic";
    private static final String K_TRANSFER_CODE = "transfer_code";
    private static final String K_WEATHER_CACHE = "weather_cache";
    private static final String K_HEADLIGHT_SYNC = "headlight_sync";
    private static final String K_HOME_STYLE = "home_style"; // 0=Classic, 1=Showroom Stage
    private static final String K_WIDGETS = "home_widgets"; // CSV, max 5
    private static final String K_OWNER_NAME = "owner_name";
    private static final String K_AIRLINE = "ritual_airline";
    private static final String K_GREETING_TEMPLATE = "ritual_greeting_template";
    private static final String K_AA_MODE = "aa_connect_mode"; // 0=USB, 1=USB+wireless, 2=Wireless

    // ----- v3 keys -----
    private static final String K_VIS_SENS = "visualizer_sensitivity";
    private static final String K_FUEL_PRICE = "fuel_price_per_l";
    private static final String K_FUEL_AVG = "fuel_average_kmpl";
    private static final String K_TRIP_VISIBLE = "trip_visible"; // 0=Trip A, 1=Trip B
    private static final String K_RAIL_MUSIC_PKG = "rail_music_pkg";
    private static final String K_RAIL_MUSIC_LABEL = "rail_music_label";
    private static final String K_RAIL_PHONE_PKG = "rail_phone_pkg";
    private static final String K_RAIL_PHONE_LABEL = "rail_phone_label";
    private static final String K_BRAND_LOGO = "startup_brand_logo";
    private static final String K_LIGHT_SPOTS = "custom_light_spots";
    private static final String K_CUSTOM_BRAND = "custom_car_brand";
    private static final String K_CUSTOM_MODEL = "custom_car_model";
    private static final String K_TRANSFER_URL = "transfer_server_url";

    public SharedPreferences raw() { return sp; }

    public boolean isOnboarded() { return sp.getBoolean(K_ONBOARDED, false); }
    public void setOnboarded(boolean v) { sp.edit().putBoolean(K_ONBOARDED, v).apply(); }

    public int theme() { return sp.getInt(K_THEME, 0); }
    public void setTheme(int v) { sp.edit().putInt(K_THEME, clamp(v, 0, 6)).apply(); }

    public int dayMode() { return sp.getInt(K_DAY_MODE, 0); }
    public void setDayMode(int v) { sp.edit().putInt(K_DAY_MODE, clamp(v, 0, 3)).apply(); }

    public String vehicleId() { return sp.getString(K_VEHICLE_ID, "civic_reborn"); }
    public void setVehicleId(String v) { sp.edit().putString(K_VEHICLE_ID, v).apply(); }

    public int paint() { return sp.getInt(K_PAINT, 0xFFD61F2C); }
    public void setPaint(int c) { sp.edit().putInt(K_PAINT, c).apply(); }

    public int rim() { return sp.getInt(K_RIM, 0); }
    public void setRim(int v) { sp.edit().putInt(K_RIM, clamp(v, 0, 2)).apply(); }

    public int plateProvince() { return sp.getInt(K_PLATE_PROV, 0); }
    public void setPlateProvince(int v) { sp.edit().putInt(K_PLATE_PROV, clamp(v, 0, 3)).apply(); }

    public String plateText() { return sp.getString(K_PLATE_TEXT, "LEB-1234"); }
    public void setPlateText(String v) { sp.edit().putString(K_PLATE_TEXT, v == null ? "" : v.trim().toUpperCase()).apply(); }

    public String customPhotoUri() { return sp.getString(K_CUSTOM_PHOTO, ""); }
    public void setCustomPhotoUri(String v) { sp.edit().putString(K_CUSTOM_PHOTO, v == null ? "" : v).apply(); }

    public String customCarName() { return sp.getString(K_CUSTOM_NAME, "Custom Build"); }
    public void setCustomCarName(String v) { sp.edit().putString(K_CUSTOM_NAME, v == null || v.isEmpty() ? "Custom Build" : v).apply(); }

    public String customCarBrand() { return sp.getString(K_CUSTOM_BRAND, ""); }
    public void setCustomCarBrand(String v) { sp.edit().putString(K_CUSTOM_BRAND, v == null ? "" : v.trim()).apply(); }

    public String customCarModel() { return sp.getString(K_CUSTOM_MODEL, ""); }
    public void setCustomCarModel(String v) { sp.edit().putString(K_CUSTOM_MODEL, v == null ? "" : v.trim()).apply(); }

    /** Custom car tag shown beside the photo on Home (falls back to CUSTOM BUILD). */
    public String customCarTag() {
        String brand = customCarBrand().trim();
        String model = customCarModel().trim();
        if (!brand.isEmpty() && !model.isEmpty()) return brand + " " + model;
        if (!brand.isEmpty()) return brand;
        if (!model.isEmpty()) return model;
        String n = customCarName();
        if (n != null && !n.trim().isEmpty() && !n.trim().equalsIgnoreCase("Custom Build")) return n.trim();
        return "CUSTOM BUILD";
    }

    /** Internet upload endpoint for the QR-code custom-car photo transfer (Vercel). */
    public String transferServerUrl() { return sp.getString(K_TRANSFER_URL, ""); }
    public void setTransferServerUrl(String v) { sp.edit().putString(K_TRANSFER_URL, v == null ? "" : v.trim()).apply(); }

    public String geminiKey() { return sp.getString(K_GEMINI_KEY, ""); }
    public void setGeminiKey(String v) { sp.edit().putString(K_GEMINI_KEY, v == null ? "" : v.trim()).apply(); }

    public boolean welcomeEnabled() { return sp.getBoolean(K_WELCOME, true); }
    public void setWelcomeEnabled(boolean v) { sp.edit().putBoolean(K_WELCOME, v).apply(); }

    public int greetingMode() { return sp.getInt(K_GREETING, 1); }
    public void setGreetingMode(int v) { sp.edit().putInt(K_GREETING, clamp(v, 0, 3)).apply(); }

    // ----- v2: home style, widgets, ritual identity, Android Auto USB -----

    public int homeStyle() { return sp.getInt(K_HOME_STYLE, 0); }
    public void setHomeStyle(int v) { sp.edit().putInt(K_HOME_STYLE, clamp(v, 0, 1)).apply(); }

    /** Selected home widgets (max 5). Migrates legacy 6-slot tile list on first read. */
    public String[] widgetList() {
        String raw = sp.getString(K_WIDGETS, "");
        if ("none".equals(raw)) return new String[0];
        if (raw == null || raw.trim().isEmpty()) {
            String legacyRaw = tiles();
            if (legacyRaw == null || legacyRaw.trim().isEmpty()
                    || legacyRaw.trim().equals("rpm,coolant,battery,fuel,speed,weather")) {
                return WidgetCatalog.DEFAULTS.clone();
            }
            String[] legacy = tileList();
            String[] first = new String[Math.min(WidgetCatalog.MAX_WIDGETS, legacy.length)];
            System.arraycopy(legacy, 0, first, 0, first.length);
            return WidgetCatalog.normalize(first);
        }
        return WidgetCatalog.parse(raw);
    }

    public void setWidgets(String[] ids) {
        String[] norm = ids == null || ids.length == 0 ? WidgetCatalog.DEFAULTS.clone() : WidgetCatalog.normalize(ids);
        sp.edit().putString(K_WIDGETS, WidgetCatalog.toCsv(norm)).apply();
    }

    public void addWidget(String id) { setWidgets(WidgetCatalog.add(widgetList(), id)); }

    public void removeWidget(String id) {
        String[] left = WidgetCatalog.remove(widgetList(), id);
        if (left.length == 0) {
            // Explicit "none" marker so the legacy-tile migration does not resurrect defaults.
            sp.edit().putString(K_WIDGETS, "none").apply();
        } else {
            setWidgets(left);
        }
    }

    public void replaceWidget(String oldId, String newId) { setWidgets(WidgetCatalog.replace(widgetList(), oldId, newId)); }

    public void resetWidgets() { sp.edit().putString(K_WIDGETS, WidgetCatalog.toCsv(WidgetCatalog.DEFAULTS)).apply(); }

    public String ownerName() { return RitualText.effectiveOwner(sp.getString(K_OWNER_NAME, "")); }
    public void setOwnerName(String v) {
        String t = v == null ? "" : v.trim();
        sp.edit().putString(K_OWNER_NAME, t.length() > 24 ? t.substring(0, 24) : t).apply();
    }

    public String airlineName() { return RitualText.effectiveAirline(sp.getString(K_AIRLINE, "")); }
    public void setAirlineName(String v) {
        String t = v == null ? "" : v.trim();
        sp.edit().putString(K_AIRLINE, t.length() > 32 ? t.substring(0, 32) : t).apply();
    }

    public String greetingTemplate() { return RitualText.effectiveTemplate(sp.getString(K_GREETING_TEMPLATE, "")); }
    public void setGreetingTemplate(String v) {
        String t = v == null ? "" : v.trim();
        sp.edit().putString(K_GREETING_TEMPLATE, t.length() > 60 ? t.substring(0, 60) : t).apply();
    }

    public String welcomeLine() {
        return RitualText.welcomeLine(greetingTemplate(), airlineName(), ownerName(), customCarName());
    }

    public int aaMode() { return sp.getInt(K_AA_MODE, 0); }
    public void setAaMode(int v) { sp.edit().putInt(K_AA_MODE, clamp(v, 0, 2)).apply(); }

    public String customAudioUri() { return sp.getString(K_CUSTOM_AUDIO, ""); }
    public void setCustomAudioUri(String v) { sp.edit().putString(K_CUSTOM_AUDIO, v == null ? "" : v).apply(); }

    public String customAudioName() { return sp.getString(K_CUSTOM_AUDIO_NAME, ""); }
    public void setCustomAudioName(String v) { sp.edit().putString(K_CUSTOM_AUDIO_NAME, v == null ? "" : v).apply(); }

    public boolean goodbyeEnabled() { return sp.getBoolean(K_GOODBYE, true); }
    public void setGoodbyeEnabled(boolean v) { sp.edit().putBoolean(K_GOODBYE, v).apply(); }

    public int goodbyeDelaySec() { return sp.getInt(K_GOODBYE_DELAY, 5); }
    public void setGoodbyeDelaySec(int v) { sp.edit().putInt(K_GOODBYE_DELAY, clamp(v, 0, 30)).apply(); }

    public int obdType() { return sp.getInt(K_OBD_TYPE, 0); }
    public void setObdType(int v) { sp.edit().putInt(K_OBD_TYPE, clamp(v, 0, 2)).apply(); }

    public String obdBtName() { return sp.getString(K_OBD_BT_NAME, ""); }
    public String obdBtMac() { return sp.getString(K_OBD_BT_MAC, ""); }
    public void setObdBt(String name, String mac) {
        sp.edit().putString(K_OBD_BT_NAME, name == null ? "" : name).putString(K_OBD_BT_MAC, mac == null ? "" : mac).apply();
    }

    public String obdWifiIp() { return sp.getString(K_OBD_WIFI_IP, "192.168.0.10"); }
    public void setObdWifiIp(String v) { sp.edit().putString(K_OBD_WIFI_IP, v == null || v.trim().isEmpty() ? "192.168.0.10" : v.trim()).apply(); }

    public int obdWifiPort() { return sp.getInt(K_OBD_WIFI_PORT, 35000); }
    public void setObdWifiPort(int v) { sp.edit().putInt(K_OBD_WIFI_PORT, v > 0 && v < 65536 ? v : 35000).apply(); }

    public int aaBridge() { return sp.getInt(K_AA_BRIDGE, 0); }
    public void setAaBridge(int v) { sp.edit().putInt(K_AA_BRIDGE, clamp(v, 0, 2)).apply(); }

    public String openhuDeviceName() { return sp.getString(K_OPENHU_DEVICE, "meer's Alto"); }
    public void setOpenhuDeviceName(String v) { sp.edit().putString(K_OPENHU_DEVICE, v == null || v.trim().isEmpty() ? "meer's Alto" : v.trim()).apply(); }

    public String openhuMac() { return sp.getString(K_OPENHU_MAC, "01:1D:B2:52:39:34"); }
    public void setOpenhuMac(String v) { sp.edit().putString(K_OPENHU_MAC, v == null ? "" : v.trim()).apply(); }

    public String aaCustomPkg() { return sp.getString(K_AA_CUSTOM_PKG, ""); }
    public void setAaCustomPkg(String v) { sp.edit().putString(K_AA_CUSTOM_PKG, v == null ? "" : v.trim()).apply(); }

    public int cityIndex() { return sp.getInt(K_CITY_INDEX, 0); }
    public void setCityIndex(int v) { sp.edit().putInt(K_CITY_INDEX, clamp(v, 0, Cities.names.length - 1)).apply(); }

    public String tiles() { return sp.getString(K_TILES, "rpm,coolant,battery,fuel,speed,weather"); }
    public void setTiles(String csv) { sp.edit().putString(K_TILES, csv).apply(); }

    public long trialStart() { return sp.getLong(K_TRIAL_START, System.currentTimeMillis()); }
    public boolean activated() { return sp.getBoolean(K_ACTIVATED, false); }
    public void setActivated(boolean v, String code) {
        sp.edit().putBoolean(K_ACTIVATED, v).putString(K_ACTIVATION_CODE, code == null ? "" : code).apply();
    }
    public String activationCode() { return sp.getString(K_ACTIVATION_CODE, ""); }
    public int trialDaysLeft() {
        long elapsed = System.currentTimeMillis() - trialStart();
        long left = 14L - elapsed / (24L * 3600L * 1000L);
        return (int) Math.max(0, Math.min(14, left));
    }

    public long best(int target) {
        String k = target == 60 ? K_BEST_060 : target == 80 ? K_BEST_080 : K_BEST_100;
        return sp.getLong(k, 0L);
    }
    public void setBest(int target, long ms) {
        String k = target == 60 ? K_BEST_060 : target == 80 ? K_BEST_080 : K_BEST_100;
        sp.edit().putLong(k, ms).apply();
    }

    public boolean visualizerMic() { return sp.getBoolean(K_VIS_MIC, false); }
    public void setVisualizerMic(boolean v) { sp.edit().putBoolean(K_VIS_MIC, v).apply(); }

    public String transferCode() {
        String c = sp.getString(K_TRANSFER_CODE, "");
        if (c == null || c.length() != 6) {
            c = String.valueOf(100000 + new java.util.Random().nextInt(900000));
            sp.edit().putString(K_TRANSFER_CODE, c).apply();
        }
        return c;
    }

    public String weatherCache() { return sp.getString(K_WEATHER_CACHE, ""); }
    public void setWeatherCache(String json) { sp.edit().putString(K_WEATHER_CACHE, json == null ? "" : json).apply(); }

    public boolean headlightSync() { return sp.getBoolean(K_HEADLIGHT_SYNC, true); }
    public void setHeadlightSync(boolean v) { sp.edit().putBoolean(K_HEADLIGHT_SYNC, v).apply(); }

    /** Resolve whether night palette should be active right now. */
    public boolean isNightActive(int[] headlightState) {
        int mode = dayMode();
        if (mode == 1) return true;
        if (mode == 2) return false;
        if (mode == 3) {
            // Headlight sync with sunset fallback when hardware doesn't report lights
            if (headlightState != null && headlightState.length > 0 && headlightState[0] >= 0) {
                return headlightState[0] == 1;
            }
            int[] c = Cities.coords(cityIndex());
            return DayNightManager.isNightNow(c[0] / 1e6f, c[1] / 1e6f);
        }
        int[] c = Cities.coords(cityIndex());
        return DayNightManager.isNightNow(c[0] / 1e6f, c[1] / 1e6f);
    }

    public String[] tileList() {
        String[] parts = tiles().split(",");
        String[] out = new String[6];
        String[] defaults = {"rpm", "coolant", "battery", "fuel", "speed", "weather"};
        for (int i = 0; i < 6; i++) {
            out[i] = i < parts.length && parts[i] != null && !parts[i].trim().isEmpty() ? parts[i].trim() : defaults[i];
        }
        return out;
    }

    public void setTile(int index, String id) {
        String[] list = tileList();
        if (index >= 0 && index < list.length) {
            list[index] = id;
            setTiles(android.text.TextUtils.join(",", Arrays.asList(list)));
        }
    }

    // ----- v3: visualizer sensitivity, trip/fuel, rail shortcuts, startup brand, light spots -----

    public float visualizerSensitivity() {
        return VisualizerMath.clampSensitivity(sp.getFloat(K_VIS_SENS, VisualizerMath.DEFAULT));
    }

    public void setVisualizerSensitivity(float v) {
        sp.edit().putFloat(K_VIS_SENS, VisualizerMath.clampSensitivity(v)).apply();
    }

    public double fuelPricePerL() {
        return TripMath.clampPricePerL(sp.getFloat(K_FUEL_PRICE, (float) TripMath.DEFAULT_FUEL_PRICE_PER_L));
    }

    public void setFuelPricePerL(double v) {
        sp.edit().putFloat(K_FUEL_PRICE, (float) TripMath.clampPricePerL(v)).apply();
    }

    public double fuelAverageKmL() {
        return TripMath.clampAverageKmL(sp.getFloat(K_FUEL_AVG, (float) TripMath.DEFAULT_FUEL_AVERAGE_KML));
    }

    public void setFuelAverageKmL(double v) {
        sp.edit().putFloat(K_FUEL_AVG, (float) TripMath.clampAverageKmL(v)).apply();
    }

    public int tripVisible() { return clamp(sp.getInt(K_TRIP_VISIBLE, 0), 0, 1); }

    public void setTripVisible(int v) { sp.edit().putInt(K_TRIP_VISIBLE, clamp(v, 0, 1)).apply(); }

    public void toggleTripVisible() { setTripVisible(tripVisible() == 0 ? 1 : 0); }

    /** Chosen app for the Showroom Stage Music rail button; empty = default (Visualizer / Music). */
    public String railMusicPkg() { return sp.getString(K_RAIL_MUSIC_PKG, ""); }
    public String railMusicLabel() { return sp.getString(K_RAIL_MUSIC_LABEL, ""); }
    /** Chosen app for the Showroom Stage Phone rail button; empty = default dialer. */
    public String railPhonePkg() { return sp.getString(K_RAIL_PHONE_PKG, ""); }
    public String railPhoneLabel() { return sp.getString(K_RAIL_PHONE_LABEL, ""); }

    public void setRailShortcut(boolean music, String pkg, String label) {
        String p = pkg == null ? "" : pkg.trim();
        String l = label == null ? "" : label.trim();
        if (p.isEmpty()) l = "";
        if (music) {
            sp.edit().putString(K_RAIL_MUSIC_PKG, p).putString(K_RAIL_MUSIC_LABEL, l).apply();
        } else {
            sp.edit().putString(K_RAIL_PHONE_PKG, p).putString(K_RAIL_PHONE_LABEL, l).apply();
        }
    }

    /** "auto" (match car make), "meeru" (default emblem), or a brand id from BrandLogos.IDS. */
    public String brandLogo() {
        String v = sp.getString(K_BRAND_LOGO, BrandLogos.AUTO);
        return BrandLogos.isValidPref(v) ? v : BrandLogos.AUTO;
    }

    public void setBrandLogo(String id) {
        sp.edit().putString(K_BRAND_LOGO, BrandLogos.isValidPref(id) ? id : BrandLogos.AUTO).apply();
    }

    public java.util.List<LightSpots.Spot> lightSpots() {
        return LightSpots.parse(sp.getString(K_LIGHT_SPOTS, ""));
    }

    public void setLightSpots(java.util.List<LightSpots.Spot> spots) {
        sp.edit().putString(K_LIGHT_SPOTS, LightSpots.encode(spots)).apply();
    }

    public void clearLightSpots() {
        sp.edit().remove(K_LIGHT_SPOTS).apply();
    }

    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
