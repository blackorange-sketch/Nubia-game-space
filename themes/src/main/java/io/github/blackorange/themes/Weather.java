package io.github.blackorange.themes;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import io.github.blackorange.themekit.ThemeClockView;

// Weather for the scripts of themes, from Open-Meteo (free, no key, CC BY 4.0). The user names the town; without one nothing is asked for.
// It is renewed when the lock screen is looked at and the last answer is an hour old
final class Weather {
    static final class Town { String name, more; double lat, lon; }

    private static final long OLD = 3600_000, DEAD = 8 * 3600_000; // to be renewed; too old to be shown
    private static long tried;
    private static boolean busy;

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("weather", Context.MODE_PRIVATE); }
    static String town(Context c) { return prefs(c).getString("town", ""); }
    static void set(Context c, Town t) {
        SharedPreferences.Editor e = prefs(c).edit().clear();
        if (t != null) e.putString("town", t.name).putString("lat", String.format(Locale.US, "%.2f", t.lat)).putString("lon", String.format(Locale.US, "%.2f", t.lon));
        e.commit();
        tried = 0;
    }

    static List<Town> find(String name) throws Exception {
        JSONArray l = new JSONObject(get("https://geocoding-api.open-meteo.com/v1/search?count=8&format=json&language=" + Locale.getDefault().getLanguage() + "&name=" + URLEncoder.encode(name, "UTF-8"))).optJSONArray("results");
        List<Town> r = new ArrayList<>();
        for (int i = 0; l != null && i < l.length(); i++) {
            JSONObject o = l.getJSONObject(i);
            Town t = new Town();
            t.name = o.getString("name"); t.lat = o.getDouble("latitude"); t.lon = o.getDouble("longitude");
            t.more = o.optString("admin1") + (o.has("admin1") && o.has("country") ? ", " : "") + o.optString("country");
            r.add(t);
        }
        return r;
    }

    // asks when it is time to; then runs on another thread, and only when there is something new
    static synchronized void renew(Context c, Runnable then) {
        long now = System.currentTimeMillis();
        SharedPreferences p = prefs(c);
        if (busy || !p.contains("lat") || Math.abs(now - p.getLong("at", 0)) < OLD || Math.abs(now - tried) < 5 * 60_000) return;
        tried = now;
        busy = true;
        new Thread(() -> { try { load(c); if (then != null) then.run(); } catch (Exception ignored) {} finally { busy = false; } }).start();
    }

    static void load(Context c) throws Exception {
        SharedPreferences p = prefs(c);
        String lat = p.getString("lat", ""), lon = p.getString("lon", "");
        String s = get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current=temperature_2m,weather_code,relative_humidity_2m,surface_pressure&daily=weather_code,temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=6");
        new JSONObject(s).getJSONObject("current").getDouble("temperature_2m");
        if (lat.equals(p.getString("lat", ""))) p.edit().putString("data", s).putLong("at", System.currentTimeMillis()).commit(); // the town may have been changed meanwhile
    }

    static long at(Context c) { return prefs(c).getLong("at", 0); }

    // today first; empty when there is none or it is too old
    static List<Map<String, Object>> rows(Context c) {
        List<Map<String, Object>> r = new ArrayList<>();
        SharedPreferences p = prefs(c);
        if (Math.abs(System.currentTimeMillis() - p.getLong("at", 0)) > DEAD) return r;
        try { return rows(p.getString("data", ""), town(c), Locale.getDefault().getLanguage().equals("uk")); } catch (Exception e) { return r; }
    }

    static List<Map<String, Object>> rows(String data, String town, boolean uk) throws Exception {
        List<Map<String, Object>> r = new ArrayList<>();
        JSONObject o = new JSONObject(data), now = o.getJSONObject("current"), d = o.getJSONObject("daily");
        JSONArray code = d.getJSONArray("weather_code"), high = d.getJSONArray("temperature_2m_max"), low = d.getJSONArray("temperature_2m_min");
        for (int i = 0; i < code.length(); i++) {
            int w = i == 0 ? now.getInt("weather_code") : code.getInt(i), hi = (int) Math.round(high.getDouble(i)), lo = (int) Math.round(low.getDouble(i));
            Map<String, Object> m = ThemeClockView.day(town, i == 0 ? (int) Math.round(now.getDouble("temperature_2m")) : hi, lo, hi, words(w, uk), ThemeClockView.weatherType(w));
            if (i == 0) {
                if (now.has("relative_humidity_2m")) m.put("humidity", (int) Math.round(now.getDouble("relative_humidity_2m")));
                if (now.has("surface_pressure")) m.put("pressure", (int) Math.round(now.getDouble("surface_pressure")));
            }
            r.add(m);
        }
        return r;
    }

    static String words(int w, boolean uk) {
        if (w <= 0) return uk ? "Ясно" : "Clear";
        if (w <= 2) return uk ? "Мінлива хмарність" : "Partly cloudy";
        if (w == 3) return uk ? "Хмарно" : "Cloudy";
        if (w <= 48) return uk ? "Туман" : "Fog";
        if (w <= 57) return uk ? "Мряка" : "Drizzle";
        if (w == 66 || w == 67) return uk ? "Крижаний дощ" : "Freezing rain";
        if (w == 65 || w == 82) return uk ? "Сильний дощ" : "Heavy rain";
        if (w <= 65 || w == 80 || w == 81) return uk ? "Дощ" : "Rain";
        if (w <= 77 || w == 85 || w == 86) return uk ? "Сніг" : "Snow";
        return uk ? "Гроза" : "Thunderstorm";
    }

    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(10000);
        try {
            if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
            try (InputStream in = c.getInputStream()) { return new String(Fonts.all(in), StandardCharsets.UTF_8); }
        } finally { c.disconnect(); }
    }
}
