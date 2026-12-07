package com.example.batterywidget;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.AlarmClock;

import java.util.List;
import java.util.Locale;

/** Подбирает, что открыть при нажатии на часы: будильник или выбранное в настройках приложение. */
final class Clock {
    static Intent alarmIntent(Context c) {
        PackageManager pm = c.getPackageManager();

        // 1. приложение, выбранное пользователем
        String chosen = Weather.settings(c).getString("clockpkg", "");
        if (!chosen.isEmpty()) {
            Intent i = pm.getLaunchIntentForPackage(chosen);
            if (i != null) return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }

        // 2. стандартный список будильников
        Intent show = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        ResolveInfo ri = pm.resolveActivity(show, 0);
        if (ri != null && ri.activityInfo != null) {
            show.setComponent(new ComponentName(ri.activityInfo.packageName, ri.activityInfo.name));
            return show.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }

        // 3. ищем приложение «Часы» среди установленных
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        for (ResolveInfo r : apps) {
            String pkg = r.activityInfo.packageName.toLowerCase(Locale.ROOT);
            String label = String.valueOf(r.loadLabel(pm)).toLowerCase(Locale.ROOT);
            boolean match = pkg.contains("alarmclock") || pkg.contains("deskclock") || pkg.contains("clockpackage")
                    || pkg.contains("worldclock") || label.contains("будильник") || label.equals("часы")
                    || label.equals("clock") || label.equals("alarm");
            if (match) {
                Intent i = pm.getLaunchIntentForPackage(r.activityInfo.packageName);
                if (i != null) return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            }
        }

        // 4. ничего не нашли: открываем настройки на выборе приложения
        return new Intent(c, SettingsActivity.class).putExtra("section", "clock")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}
