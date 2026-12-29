package com.carlauncher.home.services;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** Open-Meteo current weather + high/low with offline cache. */
public class WeatherService {

    public static class Weather {
        public float tempC, highC, lowC, windKmh;
        public int code;
        public int cityIndex;
        public long fetchedAt;
        public String description = "";
        public int kind = 0; // 0 = sun, 1 = cloud, 2 = rain

        public String json() {
            try {
                JSONObject o = new JSONObject();
                o.put("temp", tempC); o.put("high", highC); o.put("low", lowC); o.put("wind", windKmh);
                o.put("code", code); o.put("city", cityIndex); o.put("at", fetchedAt);
                o.put("desc", description); o.put("kind", kind);
                return o.toString();
            } catch (Exception e) { return ""; }
        }

        public static Weather fromJson(String s) {
            if (s == null || s.isEmpty()) return null;
            try {
                JSONObject o = new JSONObject(s);
                Weather w = new Weather();
                w.tempC = (float) o.optDouble("temp", 0);
                w.highC = (float) o.optDouble("high", 0);
                w.lowC = (float) o.optDouble("low", 0);
                w.windKmh = (float) o.optDouble("wind", 0);
                w.code = o.optInt("code", 0);
                w.cityIndex = o.optInt("city", 0);
                w.fetchedAt = o.optLong("at", 0);
                w.description = o.optString("desc", "");
                w.kind = o.optInt("kind", 0);
                return w;
            } catch (Exception e) { return null; }
        }
    }

    public interface Callback {
        void onWeather(Weather w, String error);
    }

    public static Weather cached(Context ctx) {
        return Weather.fromJson(Prefs.get(ctx).weatherCache());
    }

    public static void fetch(Context ctx, int cityIndex, Callback cb) {
        Prefs prefs = Prefs.get(ctx);
        int[] coords = Cities.coords(cityIndex);
        double lat = coords[0] / 1e6, lon = coords[1] / 1e6;
        Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                String url = String.format(Locale.US,
                        "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f"
                                + "&current=temperature_2m,weather_code,wind_speed_10m"
                                + "&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
                        lat, lon);
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "MeeruHeadunit/1.0 (Android; Open-Meteo client)");
                int code = conn.getResponseCode();
                if (code != 200) throw new RuntimeException("HTTP " + code);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }
                JSONObject root = new JSONObject(sb.toString());
                JSONObject cur = root.optJSONObject("current");
                JSONObject daily = root.optJSONObject("daily");
                Weather w = new Weather();
                if (cur != null) {
                    w.tempC = (float) cur.optDouble("temperature_2m", 0);
                    w.code = cur.optInt("weather_code", 0);
                    w.windKmh = (float) cur.optDouble("wind_speed_10m", 0);
                }
                if (daily != null) {
                    JSONArray hi = daily.optJSONArray("temperature_2m_max");
                    JSONArray lo = daily.optJSONArray("temperature_2m_min");
                    if (hi != null && hi.length() > 0) w.highC = (float) hi.optDouble(0, w.tempC);
                    if (lo != null && lo.length() > 0) w.lowC = (float) lo.optDouble(0, w.tempC);
                }
                w.cityIndex = cityIndex;
                w.fetchedAt = System.currentTimeMillis();
                w.description = describe(w.code);
                w.kind = kind(w.code);
                prefs.setWeatherCache(w.json());
                main.post(() -> cb.onWeather(w, null));
            } catch (Exception e) {
                main.post(() -> cb.onWeather(null, e.getMessage() == null ? "Weather unavailable" : e.getMessage()));
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "meeru-weather").start();
    }

    public static int kind(int code) {
        if (code == 0 || code == 1) return 0;
        if (code >= 51 && code <= 67 || code >= 80 && code <= 82 || code >= 95) return 2;
        if (code >= 71 && code <= 77 || code == 85 || code == 86) return 2;
        return 1;
    }

    public static String describe(int code) {
        switch (code) {
            case 0: return "Clear sky";
            case 1: return "Mainly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Foggy";
            case 51: case 53: case 55: return "Drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: return "Light snow";
            case 73: case 75: return "Snow";
            case 77: return "Snow grains";
            case 80: return "Light showers";
            case 81: return "Showers";
            case 82: return "Heavy showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Storm with hail";
            default: return "Weather";
        }
    }
}
