package com.example.batterywidget;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Погода из Open-Meteo (без ключа) и настройки города. */
final class Weather {
    static final int JOB_NOW = 2;

    static SharedPreferences settings(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE);
    }

    static SharedPreferences data(Context c) {
        return c.getSharedPreferences("weather", Context.MODE_PRIVATE);
    }

    static String city(Context c) {
        return settings(c).getString("city", "Самара");
    }

    static String region(Context c) {
        return settings(c).getString("region", "");
    }

    static void saveLocation(Context c, String lat, String lon, String city, String region) {
        settings(c).edit().putString("lat", lat).putString("lon", lon).putString("city", city)
                .putString("region", region).apply();
        data(c).edit().putLong("time", 0).apply();
    }

    private static String get(String address) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(address).openConnection();
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(10000);
        try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            return sb.toString();
        } finally {
            conn.disconnect();
        }
    }

    /** Ищет город по названию. Возвращает {широта, долгота, название} или null. */
    static String[] geocode(String name) {
        try {
            String json = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=ru&format=json&name="
                    + URLEncoder.encode(name, "UTF-8"));
            JSONArray results = new JSONObject(json).optJSONArray("results");
            if (results == null || results.length() == 0) return null;
            JSONObject o = results.getJSONObject(0);
            return new String[]{String.valueOf(o.getDouble("latitude")),
                    String.valueOf(o.getDouble("longitude")), o.optString("name", name)};
        } catch (Exception e) {
            return null;
        }
    }

    /** Ищет места по названию: до 8 вариантов {широта, долгота, название, область и страна}. null при ошибке сети. */
    static java.util.List<String[]> search(String name) {
        try {
            String json = get("https://geocoding-api.open-meteo.com/v1/search?count=8&language=ru&format=json&name="
                    + URLEncoder.encode(name, "UTF-8"));
            JSONArray results = new JSONObject(json).optJSONArray("results");
            java.util.List<String[]> out = new java.util.ArrayList<>();
            if (results == null) return out;
            for (int i = 0; i < results.length(); i++) {
                JSONObject o = results.getJSONObject(i);
                StringBuilder region = new StringBuilder();
                for (String k : new String[]{"admin2", "admin1", "country"}) {
                    String v = o.optString(k, "");
                    if (!v.isEmpty() && region.indexOf(v) < 0) {
                        if (region.length() > 0) region.append(", ");
                        region.append(v);
                    }
                }
                out.add(new String[]{String.valueOf(o.getDouble("latitude")),
                        String.valueOf(o.getDouble("longitude")), o.optString("name", name), region.toString()});
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    /** Загружает погоду, если данные старше 25 минут или force. */
    static void refresh(Context c, boolean force) {
        SharedPreferences d = data(c);
        if (!force && System.currentTimeMillis() - d.getLong("time", 0) < 25 * 60 * 1000L) return;
        SharedPreferences s = settings(c);
        String lat = s.getString("lat", "53.2001");
        String lon = s.getString("lon", "50.15");
        try {
            String json = get("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon
                    + "&current=temperature_2m,apparent_temperature,weather_code,is_day"
                    + "&daily=temperature_2m_max,temperature_2m_min,weather_code&forecast_days=2&timezone=auto");
            JSONObject root = new JSONObject(json);
            JSONObject cur = root.getJSONObject("current");
            SharedPreferences.Editor e = d.edit();
            JSONObject daily = root.optJSONObject("daily");
            if (daily != null && daily.optJSONArray("temperature_2m_max") != null
                    && daily.getJSONArray("temperature_2m_max").length() > 1) {
                e.putInt("tmax", (int) Math.round(daily.getJSONArray("temperature_2m_max").getDouble(1)))
                        .putInt("tmin", (int) Math.round(daily.getJSONArray("temperature_2m_min").getDouble(1)))
                        .putInt("tcode", daily.getJSONArray("weather_code").getInt(1))
                        .putBoolean("hastom", true);
            }
            e.putInt("feels", (int) Math.round(cur.optDouble("apparent_temperature", cur.getDouble("temperature_2m"))));
            e.putInt("temp", (int) Math.round(cur.getDouble("temperature_2m")))
                    .putInt("code", cur.getInt("weather_code"))
                    .putBoolean("day", cur.optInt("is_day", 1) == 1)
                    .putLong("time", System.currentTimeMillis())
                    .putBoolean("has", true)
                    .apply();
        } catch (Exception ignored) {
            // оставляем прежние данные
        }
    }

    /** Просит систему обновить погоду как только появится сеть. */
    static void request(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        js.schedule(new JobInfo.Builder(JOB_NOW, new ComponentName(c, UpdateJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setOverrideDeadline(3000)
                .build());
    }

    static String describe(int code) {
        if (code == 0) return "Ясно";
        if (code == 1 || code == 2) return "Малооблачно";
        if (code == 3) return "Облачно";
        if (code == 45 || code == 48) return "Туман";
        if (code >= 51 && code <= 57) return "Морось";
        if (code >= 61 && code <= 67) return "Дождь";
        if (code >= 71 && code <= 77) return "Снег";
        if (code >= 80 && code <= 82) return "Ливень";
        if (code == 85 || code == 86) return "Снегопад";
        if (code >= 95) return "Гроза";
        return "Облачно";
    }

    static int icon(int code, boolean day) {
        if (code == 0) return day ? R.drawable.w_sun : R.drawable.w_moon;
        if (code == 1 || code == 2) return R.drawable.w_partly;
        if (code == 45 || code == 48) return R.drawable.w_fog;
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return R.drawable.w_rain;
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return R.drawable.w_snow;
        if (code >= 95) return R.drawable.w_thunder;
        return R.drawable.w_cloud;
    }
}
