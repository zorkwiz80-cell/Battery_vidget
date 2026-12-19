package com.example.batterywidget;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.Build;
import android.os.IBinder;

/** Служба точного обновления: слушает изменения заряда и включение экрана и сразу перерисовывает виджет. */
public class LiveService extends Service {
    static volatile boolean running;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int polledLevel = -1;
    /** Страховка: раз в минуту читаем заряд напрямую у системы, даже если широковещание не пришло. */
    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            try {
                int cap = getSystemService(BatteryManager.class)
                        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                if (cap != polledLevel) {
                    polledLevel = cap;
                    Widgets.updateAll(LiveService.this);
                }
            } catch (Exception ignored) {
                // повторим через минуту
            }
            handler.postDelayed(this, 60 * 1000L);
        }
    };
    private static int lastLevel = -1;
    private static int lastStatus = -1;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            if (Intent.ACTION_BATTERY_CHANGED.equals(i.getAction())) {
                // температура и напряжение меняются часто, а картинка зависит только от заряда и статуса
                int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                if (level == lastLevel && status == lastStatus) return;
                lastLevel = level;
                lastStatus = status;
                Widgets.updateAll(c, i);
            } else if (Intent.ACTION_TIME_TICK.equals(i.getAction())) {
                Big.tick(c);
            } else {
                Widgets.updateAll(c);
            }
        }
    };

    static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, LiveService.class));
        } catch (Exception ignored) {
            // из фона Android иногда не разрешает запуск; повторим при следующем событии
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        NotificationChannel ch = new NotificationChannel("live", "Обновление виджета",
                NotificationManager.IMPORTANCE_MIN);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        Notification n = new Notification.Builder(this, "live")
                .setSmallIcon(R.drawable.ic_battery)
                .setContentTitle("Виджет батареи обновляется")
                .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } else {
            startForeground(1, n);
        }
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        registerReceiver(receiver, f);
        running = true;
        handler.postDelayed(poll, 60 * 1000L);
        lastLevel = -1;
        Widgets.updateAll(this);
    }

    @Override
    public int onStartCommand(Intent i, int flags, int id) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        running = false;
        handler.removeCallbacks(poll);
        unregisterReceiver(receiver);
        super.onDestroy();
    }

    /** Если приложение смахнули из списка недавних, а система остановила службу, просим перезапуск. */
    @Override
    public void onTaskRemoved(Intent rootIntent) {
        Widgets.scheduleAlarm(this, true);
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent i) {
        return null;
    }
}
