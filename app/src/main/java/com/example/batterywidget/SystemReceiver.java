package com.example.batterywidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SystemReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        // сначала следующая точка обновления через 15 минут, чтобы цепочка не прервалась
        Widgets.scheduleAlarm(c, true);
        Widgets.updateAll(c);
        Widgets.schedule(c);
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            if (Widgets.liveEnabled(c)) {
                try {
                    c.startForegroundService(new Intent(c, LiveService.class));
                } catch (Exception ignored) {
                    // система не разрешила запуск службы из фона
                }
            }
        }
    }
}
