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
import android.graphics.Typeface;
import android.view.View;
import android.widget.RemoteViews;

/** Большой виджет: время слева, батарейка по центру, погода справа. */
final class Big {
    private static final int W = 228;
    private static final int H = 192;
    private static final float K = H / 256f;
    /** Кадров анимации жидкости: 30 кадров с паузой 70 мс, цикл около 2 секунд. */
    private static final int FRAMES = 30;

    static final String[] DATE_FORMATS = {"EEE, d MMMM", "d MMMM", "dd.MM.yyyy"};
    private static int[] frameIds;

    private static int[] frameIds(Context c) {
        if (frameIds == null) {
            int[] ids = new int[FRAMES];
            for (int i = 0; i < FRAMES; i++) {
                ids[i] = c.getResources().getIdentifier("f" + i, "id", c.getPackageName());
            }
            frameIds = ids;
        }
        return frameIds;
    }

    /** Раз в минуту: переворачиваем карточку минут (обе карточки показывают живое время). */
    static void tick(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            int[] ids = m.getAppWidgetIds(new ComponentName(c, BigWidget.class));
            if (ids.length == 0) return;
            SharedPreferences st = Weather.settings(c);
            if (st.getInt("layout", 0) == 1) return;
            android.content.Intent b = c.registerReceiver(null,
                    new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            int status = b == null ? -1 : b.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
            boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING;
            boolean anim = st.getBoolean("anim", true) && charging;
            RemoteViews v = new RemoteViews(c.getPackageName(),
                    anim ? R.layout.widget_mosaic : R.layout.widget_mosaic_static);
            v.showNext(R.id.mflip);
            m.partiallyUpdateAppWidget(ids, v);
        } catch (Exception ignored) {
            // анимация необязательна
        }
    }

    static void update(Context c, int level, boolean charging) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, BigWidget.class));
        if (ids.length == 0) return;

        SharedPreferences st = Weather.settings(c);
        // батарейка: 0 шар, 1 батарейка с жидкостью, 2 кольцо, 3 песочные часы, 4 стрелочные часы
        // оформление: 0 мозаика из плиток, 1 классика (одна панель)
        // 0 мозаика, 1 классика, 2 графит и лайм, 3 стеклянные плитки (2 и 3 строятся на мозаике)
        int look = st.getInt("layout", 0);
        boolean mosaic = look != 1;
        int style = 5; // единственный вид: 10 цветных делений
        boolean anim = st.getBoolean("anim", true) && charging;
        int layoutRes = mosaic ? (anim ? R.layout.widget_mosaic : R.layout.widget_mosaic_static)
                : (anim ? R.layout.widget_big : R.layout.widget_big_static);
        RemoteViews v = new RemoteViews(c.getPackageName(), layoutRes);

        boolean ticks = st.getBoolean("ticks", true);
        int colorMode = look == 2 ? 9 : st.getInt("colormode", 0);
        boolean pct = st.getBoolean("pct", true);
        if (anim) {
            int[] ids2 = frameIds(c);
            for (int i = 0; i < FRAMES; i++) {
                v.setImageViewBitmap(ids2[i], graphic(level, charging, style, ticks, colorMode, pct, i / (float) FRAMES));
            }
        } else {
            v.setImageViewBitmap(R.id.orb, graphic(level, charging, style, ticks, colorMode, pct, 0f));
        }
        v.setTextViewText(R.id.pct, level + "%" + (charging ? " ⚡" : ""));
        v.setViewVisibility(R.id.pct, pct && style != 2 ? View.VISIBLE : View.GONE);
        boolean analog = style == 4;
        v.setViewVisibility(R.id.aclock, analog ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.time, analog ? View.GONE : View.VISIBLE);

        // время и дата
        String timeFormat = st.getBoolean("h24", true) ? "HH:mm" : "h:mm a";
        if (mosaic) {
            String hf = st.getBoolean("h24", true) ? "HH" : "h";
            v.setCharSequence(R.id.time, "setFormat24Hour", hf);
            v.setCharSequence(R.id.time, "setFormat12Hour", hf);
            v.setCharSequence(R.id.tmin, "setFormat24Hour", "mm");
            v.setCharSequence(R.id.tmin, "setFormat12Hour", "mm");
            v.setCharSequence(R.id.tmin2, "setFormat24Hour", "mm");
            v.setCharSequence(R.id.tmin2, "setFormat12Hour", "mm");
        } else {
            v.setCharSequence(R.id.time, "setFormat24Hour", timeFormat);
            v.setCharSequence(R.id.time, "setFormat12Hour", timeFormat);
        }
        int df = Math.max(0, Math.min(DATE_FORMATS.length - 1, st.getInt("datefmt", 0)));
        v.setCharSequence(R.id.date, "setFormat24Hour", DATE_FORMATS[df]);
        v.setCharSequence(R.id.date, "setFormat12Hour", DATE_FORMATS[df]);
        v.setViewVisibility(R.id.date, st.getBoolean("showdate", true) ? View.VISIBLE : View.GONE);

        // погода
        boolean details = st.getBoolean("details", true);
        SharedPreferences d = Weather.data(c);
        String city = Weather.city(c);
        if (d.getBoolean("has", false)) {
            int t = d.getInt("temp", 0);
            int code = d.getInt("code", 3);
            v.setTextViewText(R.id.temp, (t < 0 ? "−" : "") + Math.abs(t) + "°");
            v.setImageViewResource(R.id.wicon, Weather.icon(code, d.getBoolean("day", true)));
            v.setTextViewText(R.id.wdesc, Weather.describe(code));
            v.setTextViewText(R.id.wcity, city);
            v.setTextViewText(R.id.wfeels, (mosaic ? "Ощущ. " : "Ощущается ") + signed(d.getInt("feels", t)));
            if (d.getBoolean("hastom", false)) {
                v.setTextViewText(R.id.tomorrow, "Завтра " + signed(d.getInt("tmax", 0)) + " / " + signed(d.getInt("tmin", 0)));
            } else {
                v.setTextViewText(R.id.tomorrow, "");
            }
        } else {
            v.setTextViewText(R.id.temp, "—");
            v.setImageViewResource(R.id.wicon, R.drawable.w_cloud);
            v.setTextViewText(R.id.wdesc, "Нет данных о погоде");
            v.setTextViewText(R.id.wcity, city);
            v.setTextViewText(R.id.wfeels, "");
            v.setTextViewText(R.id.tomorrow, "");
        }
        v.setViewVisibility(R.id.wfeels, details ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.tomorrow, details ? View.VISIBLE : View.GONE);

        int transparency = st.getInt("transp2", 50);
        int alpha = (100 - transparency) * 255 / 100;
        v.setInt(R.id.bg, "setImageAlpha", alpha);
        v.setInt(R.id.tb1, "setImageAlpha", alpha);
        v.setInt(R.id.tb2, "setImageAlpha", alpha);
        v.setInt(R.id.tb3, "setImageAlpha", alpha);
        if (look == 2) applyTheme(v, R.drawable.tile_graphite_big, R.drawable.tile_graphite_small,
                0xFFB3B6BD, 0xFFC8E04A, 0xFFC8E04A, 0xFFB3B6BD);
        else if (look == 3) applyTheme(v, R.drawable.tile_glass_big, R.drawable.tile_glass_small,
                0xFFE6E3F5, 0xFFE6E3F5, 0xFFFFFFFF, 0xFFE6E3F5);
        // нажатия: время и дата открывают будильник, батарейка открывает настройки батарейки,
        // погода обновляется по нажатию, шестерёнка открывает настройки; на фон нажатие ничего не делает
        Intent alarm = Clock.alarmIntent(c);
        v.setOnClickPendingIntent(R.id.clock, PendingIntent.getActivity(c, 3, alarm,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        Intent battery = new Intent(c, SettingsActivity.class).putExtra("section", "battery");
        v.setOnClickPendingIntent(R.id.batt, PendingIntent.getActivity(c, 2, battery,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        v.setOnClickPendingIntent(R.id.weather, PendingIntent.getBroadcast(c, 4, new Intent(c, WeatherRefreshReceiver.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        bindButtons(c, v, st);
        v.setOnClickPendingIntent(R.id.gear, PendingIntent.getActivity(c, 1, new Intent(c, SettingsActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        m.updateAppWidget(ids, v);
    }

    private static final int[] NEON = {R.drawable.btn_neon1, R.drawable.btn_neon2, R.drawable.btn_neon3,
            R.drawable.btn_neon4, R.drawable.btn_neon5};
    private static final int[] BTN = {R.id.b1, R.id.b2, R.id.b3, R.id.b4, R.id.b5};
    private static final int[] BTN_ICON = {R.id.bi1, R.id.bi2, R.id.bi3, R.id.bi4, R.id.bi5};
    private static final int[] BTN_TEXT = {R.id.bt1, R.id.bt2, R.id.bt3, R.id.bt4, R.id.bt5};

    /** Пять стеклянных кнопок внизу; у каждой своё приложение. */
    private static void bindButtons(Context c, RemoteViews v, SharedPreferences st) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        boolean names = st.getBoolean("btnnames", true);
        // стиль кнопок: 0 стекло с подписями, 1 круглые, 2 док, 3 неон, 4 минимализм
        int bs = Math.max(0, Math.min(4, st.getInt("btnstyle", 0)));
        v.setInt(R.id.buttons, "setBackgroundResource", bs == 2 ? R.drawable.dock_bg : 0);
        for (int i = 0; i < BTN.length; i++) {
            int bg = bs == 0 ? R.drawable.btn_glass : bs == 1 ? R.drawable.btn_round
                    : bs == 3 ? NEON[i] : R.drawable.btn_none;
            v.setInt(BTN[i], "setBackgroundResource", bg);
            String pkg = st.getString("btn" + (i + 1) + "pkg", "");
            Intent launch = pkg.isEmpty() ? null : pm.getLaunchIntentForPackage(pkg);
            if (launch != null) {
                String label = pkg;
                Bitmap icon = null;
                try {
                    label = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
                    android.graphics.drawable.Drawable d = pm.getApplicationIcon(pkg);
                    icon = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(icon);
                    d.setBounds(0, 0, 64, 64);
                    d.draw(cv);
                } catch (Exception ignored) {
                    // оставляем пакет вместо названия
                }
                if (icon != null) v.setImageViewBitmap(BTN_ICON[i], icon);
                v.setViewVisibility(BTN_ICON[i], icon != null ? View.VISIBLE : View.GONE);
                if (bs == 4) {
                    // минимализм: под иконкой тонкий маркер вместо подписи
                    v.setTextViewText(BTN_TEXT[i], "▬");
                    v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, 8);
                    v.setViewVisibility(BTN_TEXT[i], View.VISIBLE);
                } else {
                    v.setTextViewText(BTN_TEXT[i], label);
                    v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f);
                    v.setViewVisibility(BTN_TEXT[i], bs == 0 && names ? View.VISIBLE : View.GONE);
                }
                v.setContentDescription(BTN[i], label);
                v.setOnClickPendingIntent(BTN[i], PendingIntent.getActivity(c, 11 + i, launch,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                v.setViewVisibility(BTN_ICON[i], View.GONE);
                v.setTextViewText(BTN_TEXT[i], bs == 0 ? "Выбрать" : "+");
                v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, bs == 0 ? 10.5f : 20);
                v.setViewVisibility(BTN_TEXT[i], View.VISIBLE);
                v.setContentDescription(BTN[i], "Выбрать приложение для кнопки");
                v.setOnClickPendingIntent(BTN[i], PendingIntent.getActivity(c, 21 + i,
                        new Intent(c, SettingsActivity.class).putExtra("section", "buttons"),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
        }
    }

    /** Цвета плиток и текста для оформлений на основе мозаики. */
    private static void applyTheme(RemoteViews v, int big, int small, int soft, int tomorrow, int pct, int weatherSoft) {
        v.setImageViewResource(R.id.tb1, big);
        v.setImageViewResource(R.id.tb2, small);
        v.setImageViewResource(R.id.tb3, small);
        v.setTextColor(R.id.date, soft);
        v.setTextColor(R.id.tomorrow, tomorrow);
        v.setTextColor(R.id.pct, pct);
        v.setTextColor(R.id.wcity, weatherSoft);
        v.setTextColor(R.id.wfeels, weatherSoft);
    }

    private static String signed(int t) {
        return (t < 0 ? "−" : "") + Math.abs(t) + "°";
    }

    /** Оттенок: красный до ~20%, оранжевый около 50%, зелёный к 100%; либо один выбранный цвет. */
    static float hue(int level, int colorMode) {
        if (colorMode == 9) return 70;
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

    /** Горизонтальная волна: поверхность на высоте y, период period, размах amp. */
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

    /** Вертикальная волна у края жидкости в батарейке: край на x, область слева закрашена. */
    private static Path edgeWave(float x, boolean right) {
        Path p = new Path();
        p.moveTo(-20, -40);
        p.lineTo(x, -40);
        for (int i = 0; i < 10; i++) {
            float sign = (i % 2 == 0) == right ? 5 : -5;
            float y0 = -40 + 15 * i;
            p.quadTo(x + sign, y0 + 7.5f, x, y0 + 15);
        }
        p.lineTo(-20, 110);
        p.close();
        return p;
    }

    private static Path boltPath(float[] pts) {
        Path bolt = new Path();
        bolt.moveTo(pts[0], pts[1]);
        for (int i = 2; i < pts.length; i += 2) bolt.lineTo(pts[i], pts[i + 1]);
        bolt.close();
        return bolt;
    }


    /** Цвет деления i (0..9): плавно от тёмно-красного к ярко-зелёному. */
    static int segColor(int i) {
        float t = i / 9f;
        return Color.HSVToColor(new float[]{125f * t, 0.9f - 0.05f * t, 0.55f + 0.4f * t});
    }

    /** Батарейка из 10 цветных делений без контура. */
    static Bitmap segments(int level, boolean charging, float phase) {
        final int w = 400, hh = 120;
        Bitmap bm = Bitmap.createBitmap(w, hh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        int n = Math.min(10, (int) Math.ceil(Math.max(0, level) / 10.0));
        if (level > 0 && n == 0) n = 1;
        float pitch = 38f, sw = 32f, top = 22f, bot = 98f, r = 10f;
        float x0 = (w - (pitch * 9 + sw)) / 2f;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        glow.setMaskFilter(new BlurMaskFilter(9f, BlurMaskFilter.Blur.NORMAL));
        for (int i = 0; i < 10; i++) {
            float x = x0 + i * pitch;
            RectF rf = new RectF(x, top, x + sw, bot);
            if (i < n) {
                int col = segColor(i);
                int alpha = 255;
                if (charging && i == n - 1) alpha = (int) (150 + 105 * Math.sin(2 * Math.PI * phase));
                glow.setColor(col);
                glow.setAlpha(alpha * 3 / 4);
                c.drawRoundRect(new RectF(x - 2, top - 2, x + sw + 2, bot + 2), r, r, glow);
                p.setColor(col);
                p.setAlpha(alpha);
                c.drawRoundRect(rf, r, r, p);
                p.setColor(Color.WHITE);
                p.setAlpha(alpha * 70 / 255);
                c.drawRoundRect(new RectF(x + 3, top + 3, x + sw - 3, top + (bot - top) * 0.42f), r - 3, r - 3, p);
            } else {
                p.setColor(Color.WHITE);
                p.setAlpha(36);
                c.drawRoundRect(rf, r, r, p);
            }
        }
        if (charging) {
            Path b = new Path();
            float cx = w / 2f, cy = hh / 2f;
            b.moveTo(cx + 6, cy - 34); b.lineTo(cx - 20, cy + 6); b.lineTo(cx - 3, cy + 6);
            b.lineTo(cx - 8, cy + 34); b.lineTo(cx + 20, cy - 8); b.lineTo(cx + 3, cy - 8); b.close();
            p.setColor(Color.WHITE); p.setAlpha(255);
            c.drawPath(b, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2f); p.setColor(0x99000000);
            c.drawPath(b, p);
            p.setStyle(Paint.Style.FILL);
        }
        return bm;
    }

    /** phase 0..1: положение волн в цикле анимации. style: 0 шар, 1 батарейка, 2 кольцо. */
    static Bitmap graphic(int level, boolean charging, int style, boolean ticks, int colorMode, boolean showPct, float phase) {
        if (style == 5) return segments(level, charging, phase);
        Bitmap bm = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        float h = hue(level, colorMode);
        if (style == 1) {
            float s = W / 100f;
            c.translate(0, (H - 60 * s) / 2f);
            c.scale(s, s);
            drawBattery(c, level, charging, h, ticks, phase);
        } else {
            c.translate((W - H) / 2f, 0);
            c.scale(H / 100f, H / 100f);
            if (style == 2) drawRing(c, level, charging, h, showPct, phase);
            else if (style == 3) drawHourglass(c, level, charging, h, phase);
            else if (style == 4) drawAnalog(c, level, h);
            else drawOrb(c, level, charging, h, ticks, phase);
        }
        return bm;
    }

    private static void bubble(Canvas c, float x, float y0, float y1, float offset, float r, float phase, float surface) {
        float t = (phase + offset) % 1f;
        float cy = y0 + (y1 - y0) * t;
        if (cy < surface + 5) return;
        Paint b = fill(Color.WHITE);
        b.setAlpha((int) (140 * Math.sin(Math.PI * t)));
        c.drawCircle(x, cy, r, b);
    }

    /** Шар в координатах 100x100. */
    private static void drawOrb(Canvas c, int level, boolean charging, float h, boolean ticks, float phase) {
        int top = hsl(h, 0.85f, 0.62f);
        int bot = hsl(h, 0.85f, 0.40f);
        float y = 94 - level * 0.88f;

        Paint glow = fill(hsl(h, 0.85f, 0.55f));
        glow.setAlpha(140);
        glow.setMaskFilter(new BlurMaskFilter(14 * K, BlurMaskFilter.Blur.NORMAL));
        c.drawCircle(50, 50, 42, glow);

        Path circle = new Path();
        circle.addCircle(50, 50, 44, Path.Direction.CW);
        c.save();
        c.clipPath(circle);

        Paint glass = fill(Color.WHITE);
        glass.setAlpha(18);
        c.drawCircle(50, 50, 44, glass);

        // жидкость слегка покачивается, поверхность бежит волной
        c.save();
        c.rotate(4f * (float) Math.sin(2 * Math.PI * phase), 50, 50);
        Shader liquid = new LinearGradient(0, y - 8, 0, 120, top, bot, Shader.TileMode.CLAMP);
        Paint back = fill(Color.WHITE);
        back.setShader(liquid);
        back.setAlpha(140);
        c.save();
        c.translate(-30 + 30 * phase, 0);
        c.drawPath(wave(y - 2.5f, -50, 15, 5, false, 13, 130), back);
        c.restore();

        Paint front = fill(Color.WHITE);
        front.setShader(liquid);
        Paint edge = stroke(Color.WHITE, 1.2f);
        edge.setAlpha(128);
        c.save();
        c.translate(-30 * phase, 0);
        c.drawPath(wave(y, -50, 15, 5, true, 13, 130), front);
        c.drawPath(wave(y, -50, 15, 5, true, 13, 130), edge);
        c.restore();
        c.restore();

        bubble(c, 38, 84, 44, 0f, 3f, phase, y);
        bubble(c, 58, 80, 44, 0.45f, 2f, phase, y);
        bubble(c, 47, 86, 50, 0.75f, 2.4f, phase, y);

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

    /** Батарейка с жидкостью в координатах 100x60: жидкость заполняет её слева направо. */
    private static void drawBattery(Canvas c, int level, boolean charging, float h, boolean ticks, float phase) {
        int top = hsl(h, 0.85f, 0.62f);
        int bot = hsl(h, 0.85f, 0.40f);
        float fx = 6 + 80 * level / 100f;
        RectF body = new RectF(6, 8, 86, 52);

        Paint glow = fill(hsl(h, 0.85f, 0.55f));
        glow.setAlpha(140);
        glow.setMaskFilter(new BlurMaskFilter(12 * K, BlurMaskFilter.Blur.NORMAL));
        c.drawRoundRect(body, 12, 12, glow);

        Path clip = new Path();
        clip.addRoundRect(body, 12, 12, Path.Direction.CW);
        c.save();
        c.clipPath(clip);

        Paint glass = fill(Color.WHITE);
        glass.setAlpha(18);
        c.drawRect(body, glass);

        Shader liquid = new LinearGradient(0, 8, 0, 52, top, bot, Shader.TileMode.CLAMP);
        Paint back = fill(Color.WHITE);
        back.setShader(liquid);
        back.setAlpha(140);
        c.save();
        c.translate(0, -30 + 30 * phase);
        c.drawPath(edgeWave(fx - 4, false), back);
        c.restore();

        Paint front = fill(Color.WHITE);
        front.setShader(liquid);
        Paint edge = stroke(Color.WHITE, 1.2f);
        edge.setAlpha(128);
        c.save();
        c.translate(0, -30 * phase);
        c.drawPath(edgeWave(fx, true), front);
        c.drawPath(edgeWave(fx, true), edge);
        c.restore();

        // пузырьки поднимаются вверх, пока под жидкостью
        for (float[] b : new float[][]{{24, 0f, 2.4f}, {42, 0.5f, 1.8f}}) {
            float t = (phase + b[1]) % 1f;
            float cy = 50 + (14 - 50) * t;
            if (b[0] < fx - 6) {
                Paint p = fill(Color.WHITE);
                p.setAlpha((int) (140 * Math.sin(Math.PI * t)));
                c.drawCircle(b[0], cy, b[2], p);
            }
        }

        if (ticks) {
            Paint tick = stroke(Color.WHITE, 1.2f);
            tick.setAlpha(115);
            for (float tx : new float[]{22, 38, 54, 70}) c.drawLine(tx, 8, tx, 52, tick);
        }

        Paint shade = fill(Color.BLACK);
        shade.setShader(new LinearGradient(0, 8, 0, 52, new int[]{0x00000000, 0x00000000, 0x66000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(body, shade);

        Paint hl = fill(Color.WHITE);
        hl.setShader(new LinearGradient(0, 11, 0, 18, 0x8CFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(new RectF(12, 11, 80, 18), 3.5f, 3.5f, hl);

        if (charging) {
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(boltPath(new float[]{50, 14, 40, 32, 48, 32, 44, 48, 58, 27, 50, 27}), b);
        }
        c.restore();

        Paint outline = stroke(Color.WHITE, 2f);
        outline.setAlpha(150);
        c.drawRoundRect(body, 12, 12, outline);
        c.drawRoundRect(new RectF(89, 22, 95, 38), 3, 3, fill(0xFFD8D8DE));
    }

    /** Кольцо из 5 сегментов в координатах 100x100; последний неполный сегмент мягко пульсирует. */
    private static void drawRing(Canvas c, int level, boolean charging, float h, boolean showPct, float phase) {
        RectF r = new RectF(12, 12, 88, 88);
        int color = hsl(h, 0.85f, 0.55f);
        Paint track = stroke(0xFF3A3A3C, 10);
        for (int i = 0; i < 5; i++) c.drawArc(r, -86 + 72 * i, 64, false, track);

        for (int i = 0; i < 5; i++) {
            float frac = Math.max(0f, Math.min(1f, level / 20f - i));
            if (frac <= 0f) continue;
            float pulse = frac < 1f ? (float) (0.75 + 0.25 * Math.sin(2 * Math.PI * phase)) : 1f;
            Paint glow = stroke(color, 10);
            glow.setAlpha((int) (110 * pulse));
            glow.setMaskFilter(new BlurMaskFilter(8 * K, BlurMaskFilter.Blur.NORMAL));
            c.drawArc(r, -86 + 72 * i, 64 * frac, false, glow);
            Paint arc = stroke(color, 10);
            arc.setAlpha((int) (255 * pulse));
            c.drawArc(r, -86 + 72 * i, 64 * frac, false, arc);
        }

        if (charging) {
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(boltPath(new float[]{54, 24, 45, 37, 51, 37, 47, 47, 57, 33, 51, 33}), b);
        }
        if (showPct) {
            Paint t = fill(Color.WHITE);
            t.setTextSize(22);
            t.setTextAlign(Paint.Align.CENTER);
            t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            c.drawText(level + "%", 50, charging ? 68 : 58, t);
        }
    }

    /** Песочные часы в координатах 100x100: сверху остаток заряда, снизу уже потраченное. */
    private static void drawHourglass(Canvas c, int level, boolean charging, float h, float phase) {
        int sand = hsl(h, 0.85f, 0.55f);
        Path glass = new Path();
        glass.moveTo(24, 10);
        glass.lineTo(76, 10);
        glass.lineTo(54, 50);
        glass.lineTo(76, 90);
        glass.lineTo(24, 90);
        glass.lineTo(46, 50);
        glass.close();

        Paint glow = fill(sand);
        glow.setAlpha(90);
        glow.setMaskFilter(new BlurMaskFilter(10 * K, BlurMaskFilter.Blur.NORMAL));
        c.drawPath(glass, glow);

        Paint body = fill(Color.WHITE);
        body.setAlpha(20);
        c.drawPath(glass, body);

        c.save();
        c.clipPath(glass);
        float topH = 40f * level / 100f;
        float botH = 40f * (100 - level) / 100f;
        Paint sandPaint = fill(sand);
        c.drawRect(0, 50 - topH, 100, 50, sandPaint);
        if (botH > 0.5f) {
            Path pile = new Path();
            pile.moveTo(0, 90);
            pile.lineTo(0, 90 - botH * 0.6f);
            pile.quadTo(50, 90 - botH * 1.5f, 100, 90 - botH * 0.6f);
            pile.lineTo(100, 90);
            pile.close();
            c.drawPath(pile, sandPaint);
        }
        if (level > 0 && level < 100) {
            Paint stream = stroke(sand, 2f);
            stream.setStrokeCap(Paint.Cap.ROUND);
            stream.setPathEffect(new android.graphics.DashPathEffect(new float[]{3, 3}, phase * 6f));
            c.drawLine(50, 48, 50, 90 - botH * 1.2f, stream);
        }
        c.restore();

        Paint outline = stroke(Color.WHITE, 2f);
        outline.setAlpha(150);
        outline.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(glass, outline);
        Paint cap = fill(0xFFB88A4A);
        c.drawRoundRect(new RectF(18, 5, 82, 11), 3, 3, cap);
        c.drawRoundRect(new RectF(18, 89, 82, 95), 3, 3, cap);
        if (charging) {
            Paint b = fill(Color.WHITE);
            b.setAlpha(235);
            c.drawPath(boltPath(new float[]{53, 22, 45, 34, 50, 34, 47, 42, 56, 30, 51, 30}), b);
        }
    }

    /** Циферблат с дугой заряда по краю; стрелки рисует сама система (AnalogClock). */
    private static void drawAnalog(Canvas c, int level, float h) {
        int color = hsl(h, 0.85f, 0.55f);
        RectF r = new RectF(5, 5, 95, 95);
        Paint glow = stroke(color, 6);
        glow.setAlpha(110);
        glow.setMaskFilter(new BlurMaskFilter(6 * K, BlurMaskFilter.Blur.NORMAL));
        c.drawArc(r, -90, 360f * level / 100f, false, glow);
        c.drawArc(r, 0, 360, false, stroke(0xFF2A2F36, 6));
        Paint arc = stroke(color, 6);
        arc.setStrokeCap(Paint.Cap.ROUND);
        c.drawArc(r, -90, 360f * level / 100f, false, arc);
        c.drawCircle(50, 50, 39, fill(0xFF161A20));
        for (int i = 0; i < 12; i++) {
            Paint t = stroke(Color.WHITE, i % 3 == 0 ? 2.4f : 1.4f);
            t.setAlpha(i % 3 == 0 ? 230 : 120);
            t.setStrokeCap(Paint.Cap.ROUND);
            c.save();
            c.rotate(i * 30f, 50, 50);
            c.drawLine(50, 14.5f, 50, i % 3 == 0 ? 20 : 18, t);
            c.restore();
        }
    }
}
