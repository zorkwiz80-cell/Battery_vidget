package com.example.batterywidget;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Ответ системного установщика: просит подтверждение или сообщает об ошибке. */
public class UpdateStatusReceiver extends BroadcastReceiver {
    @Override
    @SuppressWarnings("deprecation")
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) return;
            confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            Updater.prefs(c).edit().putString("upd_status", "Подтвердите установку").apply();
            Updater.notify(c, 8, "Обновление готово", "Нажмите, чтобы подтвердить установку.",
                    PendingIntent.getActivity(c, 8, confirm,
                            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            try {
                c.startActivity(confirm);
            } catch (Exception ignored) {
                // из фона системе нельзя открыть окно, остаётся уведомление
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            Updater.prefs(c).edit().putString("upd_status", "").apply();
        } else {
            String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
            Updater.prefs(c).edit().putString("upd_status", "Установка не удалась: " + msg).apply();
        }
    }
}
