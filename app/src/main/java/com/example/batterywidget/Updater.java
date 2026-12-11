package com.example.batterywidget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Обновление из релизов GitHub: проверка новой версии и установка через системный установщик. */
final class Updater {
    static final String REPO = "zorkwiz80-cell/Battery_vidget";
    static final String ACTION_STATUS = "com.example.batterywidget.UPDATE_STATUS";
    private static final long CHECK_EVERY = 6 * 60 * 60 * 1000L;
    private static final String CHANNEL = "update";

    static SharedPreferences prefs(Context c) {
        return Weather.settings(c);
    }

    static int currentCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String currentName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Номер сборки из тега вида v0.21b. */
    private static int number(String tag) {
        try {
            return Integer.parseInt(tag.replaceAll("^v?0\\.(\\d+)b$", "$1"));
        } catch (Exception e) {
            return 0;
        }
    }

    static boolean available(Context c) {
        SharedPreferences p = prefs(c);
        return number(p.getString("upd_tag", "")) > currentCode(c) && !p.getString("upd_url", "").isEmpty();
    }

    static String availableName(Context c) {
        return prefs(c).getString("upd_tag", "").replaceFirst("^v", "");
    }

    /** Спрашивает GitHub о последнем релизе. Только в фоновом потоке. Возвращает false при ошибке сети. */
    static boolean check(Context c) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("https://api.github.com/repos/" + REPO
                    + "/releases/latest").openConnection();
            conn.setConnectTimeout(10000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line);
            } finally {
                conn.disconnect();
            }
            JSONObject o = new JSONObject(sb.toString());
            JSONArray assets = o.optJSONArray("assets");
            String url = "";
            long size = 0;
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    if (a.optString("name").endsWith(".apk")) {
                        url = a.getString("browser_download_url");
                        size = a.optLong("size", 0);
                        break;
                    }
                }
            }
            prefs(c).edit().putString("upd_tag", o.optString("tag_name", ""))
                    .putString("upd_url", url).putLong("upd_size", size)
                    .putLong("upd_checked", System.currentTimeMillis()).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Вызывается из фонового задания: проверяет не чаще раза в 6 часов, сообщает и при желании ставит. */
    static void background(Context c) {
        SharedPreferences p = prefs(c);
        if (System.currentTimeMillis() - p.getLong("upd_checked", 0) < CHECK_EVERY) return;
        if (!check(c) || !available(c)) return;
        String tag = p.getString("upd_tag", "");
        boolean auto = p.getBoolean("autoupdate", true);
        if (auto && c.getPackageManager().canRequestPackageInstalls()
                && !tag.equals(p.getString("upd_tried", ""))) {
            p.edit().putString("upd_tried", tag).apply();
            install(c);
            return;
        }
        if (!tag.equals(p.getString("upd_notified", ""))) {
            p.edit().putString("upd_notified", tag).apply();
            notify(c, 7, "Доступна новая версия " + availableName(c),
                    "Нажмите, чтобы открыть приложение и обновить.",
                    PendingIntent.getActivity(c, 7, new Intent(c, MainActivity.class),
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }

    static void notify(Context c, int id, String title, String text, PendingIntent open) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Обновления приложения",
                NotificationManager.IMPORTANCE_DEFAULT));
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_battery)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build();
        nm.notify(id, n);
    }

    /** Скачивает APK и передаёт его системному установщику. Только в фоновом потоке. */
    static void install(Context c) {
        SharedPreferences p = prefs(c);
        String url = p.getString("upd_url", "");
        long size = p.getLong("upd_size", 0);
        if (url.isEmpty()) return;
        try {
            PackageInstaller pi = c.getPackageManager().getPackageInstaller();
            PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                    PackageInstaller.SessionParams.MODE_FULL_INSTALL);
            params.setAppPackageName(c.getPackageName());
            if (Build.VERSION.SDK_INT >= 31) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
            }
            int id = pi.createSession(params);
            PackageInstaller.Session s = pi.openSession(id);
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                try (InputStream in = conn.getInputStream();
                     OutputStream out = s.openWrite("update.apk", 0, size > 0 ? size : -1)) {
                    byte[] buf = new byte[32768];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    s.fsync(out);
                } finally {
                    conn.disconnect();
                }
                PendingIntent result = PendingIntent.getBroadcast(c, id,
                        new Intent(c, UpdateStatusReceiver.class).setAction(ACTION_STATUS),
                        PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                p.edit().putString("upd_status", "Устанавливаю…").apply();
                s.commit(result.getIntentSender());
            } catch (Exception e) {
                s.abandon();
                throw e;
            } finally {
                s.close();
            }
        } catch (Exception e) {
            p.edit().putString("upd_status", "Не удалось скачать обновление: " + e.getMessage()).apply();
        }
    }
}
