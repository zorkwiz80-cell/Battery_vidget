package com.example.batterywidget;

import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.widget.RemoteViews;

/** Чтение заряда и отрисовка обоих виджетов. */
final class Widgets {
    private static final int JOB_ID = 5;

    static void updateAll(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) updateAll(c, b);
    }

    static void updateAll(Context c, Intent b) {
        c.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
                .putLong("lastupd", System.currentTimeMillis()).apply();
        int raw = b.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int level = scale > 0 ? Math.round(raw * 100f / scale) : 0;
        try {
            BatteryManager bm = c.getSystemService(BatteryManager.class);
            int cap = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
            if (cap >= 1 && cap <= 100) level = cap;
        } catch (Throwable ignored) { }
        int status = b.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
        boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING;
        String state = charging ? "Зарядка ⚡"
                : status == BatteryManager.BATTERY_STATUS_FULL ? "Заряжен" : "От батареи";
        float temp = b.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
        String info = state + " · " + Math.round(temp) + "°C";

        update(c, VerticalWidget.class, drawVertical(level, charging));
        update(c, HorizontalWidget.class, drawHorizontal(level, charging, info));
        Big.update(c, level, charging);
    }

    private static void update(Context c, Class<?> cls, Bitmap bitmap) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, cls));
        if (ids.length == 0) return;
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setImageViewBitmap(R.id.image, bitmap);
        v.setContentDescription(R.id.image, "Заряд батареи");
        Intent open = new Intent(c, MainActivity.class);
        v.setOnClickPendingIntent(R.id.image, PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids, v);
    }

    private static int color(int level, boolean charging) {
        if (charging || level > 50) return Color.rgb(52, 199, 89);
        if (level > 20) return Color.rgb(255, 184, 0);
        return Color.rgb(255, 69, 58);
    }

    private static Paint paint(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static Paint text(float size, int color, boolean bold) {
        Paint p = paint(color);
        p.setTextSize(size);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTypeface(Typeface.create("sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return p;
    }

    private static Canvas background(Bitmap bm) {
        Canvas c = new Canvas(bm);
        c.drawRoundRect(0, 0, bm.getWidth(), bm.getHeight(), 48, 48, paint(0xE61C1C1E));
        return c;
    }

    static Bitmap drawVertical(int level, boolean charging) {
        Bitmap bm = Bitmap.createBitmap(200, 400, Bitmap.Config.ARGB_8888);
        Canvas c = background(bm);
        Paint line = paint(Color.WHITE);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(8);
        c.drawRoundRect(78, 30, 122, 52, 8, 8, paint(Color.WHITE));   // контакт
        c.drawRoundRect(45, 48, 155, 285, 26, 26, line);              // корпус
        float h = 213 * level / 100f;
        c.save();
        c.clipRect(57, 273 - h, 143, 273);                            // уровень снизу вверх
        c.drawRoundRect(57, 60, 143, 273, 16, 16, paint(color(level, charging)));
        c.restore();
        if (charging) c.drawText("⚡", 100, 190, text(80, Color.WHITE, true));
        c.drawText(level + "%", 100, 360, text(60, Color.WHITE, true));
        return bm;
    }

    static Bitmap drawHorizontal(int level, boolean charging, String info) {
        Bitmap bm = Bitmap.createBitmap(500, 220, Bitmap.Config.ARGB_8888);
        Canvas c = background(bm);
        Paint line = paint(Color.WHITE);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(8);
        c.drawRoundRect(30, 40, 255, 135, 24, 24, line);              // корпус
        c.drawRoundRect(260, 68, 280, 107, 7, 7, paint(Color.WHITE)); // контакт
        float w = 201 * level / 100f;
        c.save();
        c.clipRect(42, 52, 42 + w, 123);                              // уровень слева направо
        c.drawRoundRect(42, 52, 243, 123, 14, 14, paint(color(level, charging)));
        c.restore();
        if (charging) c.drawText("⚡", 143, 108, text(60, Color.WHITE, true));
        c.drawText(level + "%", 385, 112, text(72, Color.WHITE, true));
        c.drawText(info, 250, 187, text(30, 0xFFB0B0B5, false));
        return bm;
    }

    /** Фоновое обновление примерно раз в 15 минут (минимум Android). */
    static final String ACTION_TICK = "com.example.batterywidget.TICK";

    private static PendingIntent tickIntent(Context c, int flags) {
        return PendingIntent.getBroadcast(c, 9, new Intent(c, SystemReceiver.class).setAction(ACTION_TICK),
                PendingIntent.FLAG_IMMUTABLE | flags);
    }

    /** Будильник раз в 15 минут (работает и в режиме сна): надёжнее, чем одно периодическое задание. */
    static void scheduleAlarm(Context c, boolean replace) {
        if (!replace && tickIntent(c, PendingIntent.FLAG_NO_CREATE) != null) return;
        android.app.AlarmManager am = c.getSystemService(android.app.AlarmManager.class);
        am.setAndAllowWhileIdle(android.app.AlarmManager.ELAPSED_REALTIME_WAKEUP,
                android.os.SystemClock.elapsedRealtime() + 5 * 60 * 1000L,
                tickIntent(c, PendingIntent.FLAG_UPDATE_CURRENT));
    }

    static void schedule(Context c) {
        scheduleAlarm(c, false);
        JobScheduler s = c.getSystemService(JobScheduler.class);
        s.cancel(1);
        if (s.getPendingJob(JOB_ID) != null) return;
        s.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, UpdateJob.class))
                .setPeriodic(15 * 60 * 1000L, 5 * 60 * 1000L)
                .setPersisted(true)
                .build());
    }

    static boolean liveEnabled(Context c) {
        return c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("live", true);
    }
}
