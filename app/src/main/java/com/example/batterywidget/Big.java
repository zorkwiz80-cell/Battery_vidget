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
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.widget.RemoteViews;

/** Большой виджет: время слева, батарейка по центру, погода справа. */
final class Big {
    private static final int W = 380;
    private static final int H = 320;

    static final String[] DATE_FORMATS = {"EEE, d MMMM", "d MMMM", "dd.MM.yyyy"};

    static void update(Context c, int level, boolean charging) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, BigWidget.class));
        if (ids.length == 0) return;

        SharedPreferences st = Weather.settings(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_big);

        // батарейка
        v.setImageViewBitmap(R.id.orb, graphic(level, charging, st.getInt("style", 0),
                st.getBoolean("ticks", true), st.getInt("colormode", 0)));
        v.setTextViewText(R.id.pct, level + "%" + (charging ? " ⚡" : ""));
        v.setViewVisibility(R.id.pct, st.getBoolean("pct", true) ? View.VISIBLE : View.GONE);

        // время и дата
        String timeFormat = st.getBoolean("h24", true) ? "HH:mm" : "h:mm a";
        v.setCharSequence(R.id.time, "setFormat24Hour", timeFormat);
        v.setCharSequence(R.id.time, "setFormat12Hour", timeFormat);
        int df = Math.max(0, Math.min(DATE_FORMATS.length - 1, st.getInt("datefmt", 0)));
        v.setCharSequence(R.id.date, "setFormat24Hour", DATE_FORMATS[df]);
        v.setCharSequence(R.id.date, "setFormat12Hour", DATE_FORMATS[df]);
        v.setViewVisibility(R.id.date, st.getBoolean("showdate", true) ? View.VISIBLE : View.GONE);

        // погода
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

        int transparency = st.getInt("transp", 30);
        v.setInt(R.id.bg, "setImageAlpha", (100 - transparency) * 255 / 100);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, new Intent(c, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        v.setOnClickPendingIntent(R.id.gear, PendingIntent.getActivity(c, 1, new Intent(c, SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids, v);
    }

    /** Оттенок: красный до ~20%, оранжевый около 50%, зелёный к 100%; либо один выбранный цвет. */
    static float hue(int level, int colorMode) {
        if (colorMode == 1) return 135;
        if (colorMode == 2) return 210;
        if (colorMode == 3) return 280;
        return level <= 50 ? 4 + level / 50f * 26 : 30 + (level - 50) / 50f * 105;
    }

    static int hsl(float h, float s, float l) {
        float c = (1 - Math.abs(2 * l - 1)) * s;
        float x = c * (1 - Math.abs((h / 60f) % 2 - 1));
        float m = l - c / 2;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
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

    private static Path wave(float y, float startX, float period, float amp, boolean up, int count, float bottom) {
        Path p = new Path();
        p.moveTo(startX, y);
        float x = startX;
        for (int i = 0; i < count; i++) {
            boolean upward = (i % 2 == 0) == up;
            p.quadTo(x + period / 2, y + (upward ? -amp : amp), x + period, y);
            x += period;
        }
        p.lineTo(x, bottom);
        p.lineTo(startX, bottom);
        p.close();
        return p;
    }

    /** style: 0 шар, 1 горизонтальная пробирка, 2 вертикальная пробирка. */
    static Bitmap graphic(int level, boolean charging, int style, boolean ticks, int colorMode) {
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        float h = hue(level, colorMode);
        if (style == 1) {
            float s = W / 100f;
            c.translate(0, (H - 40 * s) / 2f);
            c.scale(s, s);
            c.translate(100, 0);
            c.rotate(90);
            drawTube(c, level, charging, h, ticks);
        } else if (style == 2) {
            float s = H / 100f;
            c.translate((W - 40 * s) / 2f, 0);
            c.scale(s, s);
            drawTube(c, level, charging, h, ticks);
        } else {
            c.translate((W - H) / 2f, 0);
            c.scale(H / 100f, H / 100f);
            drawOrb(c, level, charging, h, ticks);
        }
        return bm;
    }

    private static Path boltPath(float[] pts) {
        Path bolt = new Path();
        bolt.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) bolt.lineTo(pts[i], pts[i + 1]);
        bolt.close();
        return bolt;
    }

    /** Шар в координатах 100x100. */
    private static void drawOrb(Canvas c, int level, boolean charging, float h, boolean ticks) {
        int top = hsl(h, 0.85f, 0.62f);
        int bot = hsl(h, 0.85f, 0.40f);
        float y = 94 - level * 0.88f;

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
        c.drawPath(wave(y - 2.5f, -12, 15, 5, false, 9, 110), back);

        Paint front = fill(Color.WHITE);
        front.setShader(liquid);
        c.drawPath(wave(y, -20, 15, 5, true, 9, 110), front);
        Paint edge = stroke(Color.WHITE, 1.2f);
        edge.setAlpha(128);
        c.drawPath(wave(y, -20, 15, 5, true, 9, 110), edge);

        Paint bubble = fill(Color.WHITE);
        bubble.setAlpha(128);
        if (78 > y + 6) c.drawCircle(38, 78, 3, bubble);
        if (68 > y + 6) c.drawCircle(58, 68, 2, bubble);
        if (56 > y + 6) c.drawCircle(46, 56, 2.4f, bubble);

        if (ticks) {
            Paint tick = stroke(Color.WHITE, 1.2f);
            tick.setAlpha(140);
            for (float ty : new float[]{76.4f, 58.8f, 41.2f, 23.6f}) c.drawLine(72, ty, 84, ty, tick);
        }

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
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(boltPath(new float[]{54, 28, 38, 54, 49, 54, 45, 74, 63, 46, 52, 46}), b);
        }
        c.restore();

        Paint outline = stroke(Color.WHITE, 2f);
        outline.setAlpha(140);
        c.drawCircle(50, 50, 44, outline);
    }

    /** Пробирка в координатах 40x100 (вертикально). */
    private static void drawTube(Canvas c, int level, boolean charging, float h, boolean ticks) {
        int top = hsl(h, 0.85f, 0.62f);
        int bot = hsl(h, 0.85f, 0.40f);
        float y = 93 - level * 0.85f;

        Path body = new Path();
        body.moveTo(7, 8);
        body.lineTo(7, 80);
        body.arcTo(new RectF(7, 67, 33, 93), 180, -180);
        body.lineTo(33, 8);
        body.close();

        Paint glow = fill(hsl(h, 0.85f, 0.55f));
        glow.setAlpha(140);
        glow.setMaskFilter(new BlurMaskFilter(14, BlurMaskFilter.Blur.NORMAL));
        c.drawPath(body, glow);

        c.save();
        c.clipPath(body);

        Paint glass = fill(Color.WHITE);
        glass.setAlpha(18);
        c.drawPath(body, glass);

        Shader liquid = new LinearGradient(7, 0, 33, 0, top, bot, Shader.TileMode.CLAMP);
        Paint back = fill(Color.WHITE);
        back.setShader(liquid);
        back.setAlpha(140);
        c.drawPath(wave(y - 2.5f, -5, 10, 5, false, 7, 100), back);

        Paint front = fill(Color.WHITE);
        front.setShader(liquid);
        c.drawPath(wave(y, -10, 10, 5, true, 7, 100), front);
        Paint edge = stroke(Color.WHITE, 1f);
        edge.setAlpha(128);
        c.drawPath(wave(y, -10, 10, 5, true, 7, 100), edge);

        Paint bubble = fill(Color.WHITE);
        bubble.setAlpha(128);
        if (82 > y + 5) c.drawCircle(17, 82, 2.2f, bubble);
        if (68 > y + 5) c.drawCircle(24, 68, 1.6f, bubble);
        if (52 > y + 5) c.drawCircle(19, 52, 1.8f, bubble);

        if (ticks) {
            Paint tick = stroke(Color.WHITE, 1f);
            tick.setAlpha(140);
            for (float ty : new float[]{76, 59, 42, 25}) c.drawLine(7, ty, 15, ty, tick);
        }

        Paint hl = fill(Color.WHITE);
        hl.setShader(new LinearGradient(10, 0, 17, 0, 0x99FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(10, 12, 15, 74), 2.5f, 2.5f, hl);

        Paint shade = fill(Color.BLACK);
        shade.setShader(new LinearGradient(7, 0, 33, 0, new int[]{0x00000000, 0x00000000, 0x73000000},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawPath(body, shade);

        if (charging) {
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(boltPath(new float[]{22, 30, 14, 52, 19, 52, 17, 70, 27, 46, 22, 46}), b);
        }
        c.restore();

        Paint outline = stroke(Color.WHITE, 1.6f);
        outline.setAlpha(140);
        c.drawPath(body, outline);
        c.drawRoundRect(new RectF(4, 3, 36, 10), 3.5f, 3.5f, fill(0xFFD8D8DE));
    }
}
