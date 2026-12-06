package com.example.batterywidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.widget.RemoteViews;

/** Большой виджет: время слева, стеклянный шар с жидкостью по центру, погода справа. */
final class Big {
    private static final int SIZE = 320;

    static void update(Context c, int level, boolean charging) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, BigWidget.class));
        if (ids.length == 0) return;

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_big);
        v.setImageViewBitmap(R.id.orb, orb(level, charging));
        v.setTextViewText(R.id.pct, level + "%" + (charging ? " ⚡" : ""));

        SharedPreferences d = Weather.data(c);
        String city = Weather.city(c);
        if (d.getBoolean("has", false)) {
            int t = d.getInt("temp", 0);
            int code = d.getInt("code", 3);
            v.setTextViewText(R.id.temp, (t < 0 ? "−" : "") + Math.abs(t) + "°");
            v.setImageViewResource(R.id.wicon, Weather.icon(code, d.getBoolean("day", true)));
            v.setTextViewText(R.id.wdesc, Weather.describe(code));
            v.setTextViewText(R.id.wcity, city);
        } else {
            v.setTextViewText(R.id.temp, "—");
            v.setImageViewResource(R.id.wicon, R.drawable.w_cloud);
            v.setTextViewText(R.id.wdesc, "Нет данных о погоде");
            v.setTextViewText(R.id.wcity, city);
        }
        int transparency = Weather.settings(c).getInt("transp", 30);
        v.setInt(R.id.bg, "setImageAlpha", (100 - transparency) * 255 / 100);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        v.setOnClickPendingIntent(R.id.gear, PendingIntent.getActivity(c, 1, new Intent(c, SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids, v);
    }

    /** Оттенок: красный до ~20%, оранжевый около 50%, зелёный к 100%. */
    static float hue(int level) {
        return level <= 50 ? 4 + level / 50f * 26 : 30 + (level - 50) / 50f * 105;
    }

    static int hsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = l - c / 2;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else { r = 0; g = c; b = x; }
        return Color.rgb(Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255));
    }

    private static Paint fill(int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(color);
        return p;
    }

    private static Paint stroke(int color, float width) {
        Paint p = fill(color);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(width);
        return p;
    }

    private static Path wave(float y, float startX, boolean up) {
        Path p = new Path();
        p.moveTo(startX, y);
        float x = startX;
        for (int i = 0; i < 9; i++) {
            boolean upward = (i % 2 == 0) == up;
            p.quadTo(x + 7.5f, y + (upward ? -5 : 5), x + 15, y);
            x += 15;
        }
        p.lineTo(x, 110);
        p.lineTo(startX, 110);
        p.close();
        return p;
    }

    static Bitmap orb(int level, boolean charging) {
        Bitmap bm = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        c.scale(SIZE / 100f, SIZE / 100f);

        float h = hue(level);
        int top = hsl(h, 0.85f, 0.62f);
        int bot = hsl(h, 0.85f, 0.40f);
        float y = 94 - level * 0.88f;

        // свечение
        Paint glow = fill(hsl(h, 0.85f, 0.55f));
        glow.setAlpha(140);
        glow.setMaskFilter(new BlurMaskFilter(16, BlurMaskFilter.Blur.NORMAL));
        c.drawCircle(50, 50, 42, glow);

        Path circle = new Path();
        circle.addCircle(50, 50, 44, Path.Direction.CW);
        c.save();
        c.clipPath(circle);

        Paint glass = fill(Color.WHITE);
        glass.setAlpha(18);
        c.drawCircle(50, 50, 44, glass);

        Shader liquid = new LinearGradient(0, y - 5, 0, 110, top, bot, Shader.TileMode.CLAMP);
        Paint back = fill(Color.WHITE);
        back.setShader(liquid);
        back.setAlpha(140);
        c.drawPath(wave(y - 2.5f, -12, false), back);

        Paint front = fill(Color.WHITE);
        front.setShader(liquid);
        c.drawPath(wave(y, -20, true), front);
        Paint edge = stroke(Color.WHITE, 1.2f);
        edge.setAlpha(128);
        c.drawPath(wave(y, -20, true), edge);

        Paint bubble = fill(Color.WHITE);
        bubble.setAlpha(128);
        if (78 > y + 6) c.drawCircle(38, 78, 3, bubble);
        if (68 > y + 6) c.drawCircle(58, 68, 2, bubble);
        if (56 > y + 6) c.drawCircle(46, 56, 2.4f, bubble);

        Paint tick = stroke(Color.WHITE, 1.2f);
        tick.setAlpha(140);
        for (float ty : new float[]{76.4f, 58.8f, 41.2f, 23.6f}) c.drawLine(72, ty, 84, ty, tick);

        Paint shade = fill(Color.BLACK);
        shade.setShader(new RadialGradient(41.2f, 36.8f, 61.6f,
                new int[]{0x00000000, 0x00000000, 0x80000000}, new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(50, 50, 44, shade);

        c.save();
        c.translate(34, 27);
        c.rotate(-30);
        c.scale(15, 8);
        Paint hl = fill(Color.WHITE);
        hl.setShader(new RadialGradient(0, 0, 1, new int[]{0xB3FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        c.drawCircle(0, 0, 1, hl);
        c.restore();

        if (charging) {
            Path bolt = new Path();
            bolt.moveTo(54, 28);
            bolt.lineTo(38, 54);
            bolt.lineTo(49, 54);
            bolt.lineTo(45, 74);
            bolt.lineTo(63, 46);
            bolt.lineTo(52, 46);
            bolt.close();
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(bolt, b);
        }
        c.restore();

        Paint outline = stroke(Color.WHITE, 2f);
        outline.setAlpha(140);
        c.drawCircle(50, 50, 44, outline);
        return bm;
    }
}
