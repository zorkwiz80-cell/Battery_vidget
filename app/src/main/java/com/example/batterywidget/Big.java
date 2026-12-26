package com.example.batterywidget;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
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

/** Большой виджет в стиле «flip-погода»: погода сверху, часы-карточки, 4 кнопки и батарея в выемке снизу. */
final class Big {
    private static final int S = 240; // сторона картинки циферблата, px
    private static final int AMBER = 0xFFFFB347;

    static final String[] DIALS = {"10 делений, проценты под ними", "10 делений, проценты справа",
            "Батарейка с жидкостью", "Шар с жидкостью", "Сегменты по кругу", "Кольцо из 5 сегментов", "Песочные часы"};

    static void update(Context c, int level, boolean charging) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] ids = m.getAppWidgetIds(new ComponentName(c, BigWidget.class));
        if (ids.length == 0) return;

        SharedPreferences st = Weather.settings(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_big);

        // батарея в круглом циферблате
        int dial = Math.max(0, Math.min(DIALS.length - 1, st.getInt("dial", 0)));
        v.setImageViewBitmap(R.id.orb, battery(level, charging, dial, st.getBoolean("pct", true)));

        // время и дата
        boolean h24 = st.getBoolean("h24", true);
        String hf = h24 ? "HH" : "h";
        v.setCharSequence(R.id.time, "setFormat24Hour", hf);
        v.setCharSequence(R.id.time, "setFormat12Hour", hf);
        v.setViewVisibility(R.id.datebox, st.getBoolean("showdate", true) ? View.VISIBLE : View.GONE);

        // погода
        boolean details = st.getBoolean("details", true);
        SharedPreferences d = Weather.data(c);
        String city = Weather.city(c);
        if (d.getBoolean("has", false)) {
            int t = d.getInt("temp", 0);
            int code = d.getInt("code", 3);
            v.setTextViewText(R.id.temp, signed(t));
            v.setImageViewResource(R.id.wicon, Weather.icon(code, d.getBoolean("day", true)));
            v.setTextViewText(R.id.wdesc, Weather.describe(code));
            v.setTextViewText(R.id.wcity, city);
            v.setTextViewText(R.id.wfeels, "Ощущается " + signed(d.getInt("feels", t)));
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

        // прозрачность панели (по умолчанию 50%)
        int transparency = st.getInt("transp3", 50);
        v.setInt(R.id.bg, "setImageAlpha", (100 - transparency) * 255 / 100);

        // нажатия: часы открывают будильник, циферблат открывает настройки батареи,
        // погода обновляется по нажатию, шестерёнка открывает настройки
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

    private static final int[] NEON = {R.drawable.btn_neon1, R.drawable.btn_neon2, R.drawable.btn_neon3, R.drawable.btn_neon4};
    private static final int[] BTN = {R.id.b1, R.id.b2, R.id.b3, R.id.b4};
    private static final int[] BTN_ICON = {R.id.bi1, R.id.bi2, R.id.bi3, R.id.bi4};
    private static final int[] BTN_TEXT = {R.id.bt1, R.id.bt2, R.id.bt3, R.id.bt4};

    /** Четыре кнопки внизу; у каждой своё приложение. */
    private static void bindButtons(Context c, RemoteViews v, SharedPreferences st) {
        android.content.pm.PackageManager pm = c.getPackageManager();
        boolean names = st.getBoolean("btnnames", true);
        // вид кнопок: 0 значок с подписью, 1 стекло с подписью, 2 круглые стеклянные, 3 неон, 4 минимализм
        int bs = Math.max(0, Math.min(4, st.getInt("btnstyle5", 0)));
        for (int i = 0; i < BTN.length; i++) {
            int bg = bs == 1 ? R.drawable.btn_glass : bs == 2 ? R.drawable.btn_round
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
                    v.setTextViewText(BTN_TEXT[i], "▬");
                    v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, 8);
                    v.setViewVisibility(BTN_TEXT[i], View.VISIBLE);
                } else {
                    v.setTextViewText(BTN_TEXT[i], label);
                    v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, 10);
                    v.setViewVisibility(BTN_TEXT[i], (bs <= 1 && names) ? View.VISIBLE : View.GONE);
                }
                v.setContentDescription(BTN[i], label);
                v.setOnClickPendingIntent(BTN[i], PendingIntent.getActivity(c, 11 + i, launch,
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            } else {
                v.setViewVisibility(BTN_ICON[i], View.GONE);
                v.setTextViewText(BTN_TEXT[i], bs <= 1 ? "Выбрать" : "+");
                v.setTextViewTextSize(BTN_TEXT[i], android.util.TypedValue.COMPLEX_UNIT_SP, bs <= 1 ? 10 : 20);
                v.setViewVisibility(BTN_TEXT[i], View.VISIBLE);
                v.setContentDescription(BTN[i], "Выбрать приложение для кнопки");
                v.setOnClickPendingIntent(BTN[i], PendingIntent.getActivity(c, 21 + i,
                        new Intent(c, SettingsActivity.class).putExtra("section", "buttons"),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
            }
        }
    }

    private static String signed(int t) {
        return (t < 0 ? "−" : "") + Math.abs(t) + "°";
    }

    /** Оттенок жидкости: красный до ~20%, оранжевый около 50%, зелёный к 100%. */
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
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return Color.rgb(Math.round((r + m) * 255), Math.round((g + m) * 255), Math.round((b + m) * 255));
    }

    /** Цвет деления i (0..9): плавно от тёмно-красного к ярко-зелёному. */
    static int segColor(int i) {
        float t = i / 9f;
        return Color.HSVToColor(new float[]{125f * t, 0.9f - 0.05f * t, 0.55f + 0.4f * t});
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
        p.setStrokeCap(Paint.Cap.ROUND);
        return p;
    }

    /** Батарея в выемке внизу виджета: картинка 640×200 без круга. */
    static Bitmap battery(int level, boolean charging, int kind, boolean showPct) {
        final int w = 640, h = 200;
        Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        if (kind <= 1) {
            // рисуем в логическом поле 400×125 и растягиваем в 1.6 раза
            final int lw = 400, lh = 125;
            c.scale(1.6f, 1.6f);
            int n = lit(level, 10);
            boolean right = kind == 1;
            float areaW = right ? (showPct ? 262 : 380) : 380;
            float x0 = right ? 10 : 10;
            float barH = right ? 66 : 50;
            float top = right ? (lh - barH) / 2f : (showPct ? 8 : 38);
            float pitch = areaW / 10f;
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            for (int i = 0; i < 10; i++) {
                float x = x0 + i * pitch;
                RectF rf = new RectF(x, top, x + pitch - 7, top + barH);
                p.setColor(i < n ? segColor(i) : 0x24FFFFFF);
                c.drawRoundRect(rf, 8, 8, p);
                if (i < n) {
                    p.setColor(0x47FFFFFF);
                    c.drawRoundRect(new RectF(rf.left, rf.top, rf.right, rf.top + barH * 0.4f), 8, 8, p);
                }
            }
            if (showPct) {
                Paint t = fill(Color.WHITE);
                t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
                t.setShadowLayer(3f, 0, 2, 0xAA000000);
                String txt = level + "%";
                if (right) {
                    t.setTextSize(58);
                    t.setTextAlign(Paint.Align.LEFT);
                    c.drawText(txt, x0 + areaW + 8, lh / 2f + 20, t);
                } else {
                    t.setTextSize(44);
                    t.setTextAlign(Paint.Align.CENTER);
                    c.drawText(txt, lw / 2f + (charging ? 22 : 0), 108, t);
                }
            }
            if (charging) {
                Path b = new Path();
                float bx = right ? lw - 40 : lw / 2f - 52, by = right ? lh / 2f : 86;
                b.moveTo(bx + 8, by - 22); b.lineTo(bx - 10, by + 4); b.lineTo(bx + 1, by + 4);
                b.lineTo(bx - 4, by + 22); b.lineTo(bx + 14, by - 5); b.lineTo(bx + 3, by - 5); b.close();
                c.drawPath(b, fill(Color.WHITE));
            }
            return bm;
        }
        c.save();
        float k = h / 100f;
        c.translate((w - h) / 2f, 0);
        c.scale(k, k);
        switch (kind) {
            case 3: orb(c, level, showPct); break;
            case 4: ringSegments(c, level, showPct); break;
            case 5: ring5(c, level, showPct); break;
            case 6: hourglass(c, level); break;
            default: liquidBattery(c, level, showPct); break;
        }
        if (charging && kind != 6) bolt(c, kind == 3 ? 38 : 22);
        c.restore();
        return bm;
    }

    private static void text(Canvas c, String s, float y, float size) {
        Paint p = fill(Color.WHITE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        p.setShadowLayer(1.5f, 0, 1, 0xAA000000);
        c.drawText(s, 50, y, p);
    }

    private static void bolt(Canvas c, float cy) {
        Path b = new Path();
        b.moveTo(52, cy - 9); b.lineTo(42, cy + 2); b.lineTo(49, cy + 2);
        b.lineTo(47, cy + 10); b.lineTo(58, cy - 2); b.lineTo(51, cy - 2); b.close();
        c.drawPath(b, fill(Color.WHITE));
        c.drawPath(b, stroke(0x99000000, 0.6f));
    }

    private static void arc(Canvas c, float radius, float fromDeg, float toDeg, Paint p) {
        RectF o = new RectF(50 - radius, 50 - radius, 50 + radius, 50 + radius);
        c.drawArc(o, fromDeg - 90, toDeg - fromDeg, false, p);
    }

    private static void ringSegments(Canvas c, int level, boolean pct) {
        int n = lit(level, 10);
        for (int i = 0; i < 10; i++) {
            Paint p = stroke(i < n ? segColor(i) : 0x24FFFFFF, 9);
            arc(c, 36, i * 36 + 4, i * 36 + 32, p);
        }
        if (pct) text(c, level + "%", 57, 17);
    }

    private static void ring5(Canvas c, int level, boolean pct) {
        int n = lit(level, 5);
        int[] hue = {0, 25, 45, 90, 125};
        for (int i = 0; i < 5; i++) {
            Paint p = stroke(i < n ? hsl(hue[i], 0.85f, 0.5f) : 0x24FFFFFF, 9);
            arc(c, 34, i * 72 + 6, i * 72 + 66, p);
        }
        if (pct) text(c, level + "%", 57, 17);
    }

    private static void orb(Canvas c, int level, boolean pct) {
        c.drawCircle(50, 50, 33, fill(0x14FFFFFF));
        c.save();
        Path clip = new Path();
        clip.addCircle(50, 50, 33, Path.Direction.CW);
        c.clipPath(clip);
        float y = 83 - 66f * level / 100f;
        Path w = new Path();
        w.moveTo(10, y);
        for (int i = 0; i < 4; i++) {
            float x = 10 + i * 20;
            w.quadTo(x + 5, y + (i % 2 == 0 ? -4 : 4), x + 10, y);
            w.quadTo(x + 15, y + (i % 2 == 0 ? 4 : -4), x + 20, y);
        }
        w.lineTo(90, 90); w.lineTo(10, 90); w.close();
        c.drawPath(w, fill(hsl(hue(level), 0.9f, 0.55f)));
        c.restore();
        c.drawCircle(50, 50, 33, stroke(0xB3FFFFFF, 3));
        if (pct) text(c, level + "%", 56, 17);
    }

    private static void liquidBattery(Canvas c, int level, boolean pct) {
        RectF body = new RectF(18, 32, 76, 68);
        c.drawRoundRect(body, 8, 8, fill(0x14FFFFFF));
        c.drawRoundRect(body, 8, 8, stroke(0xB3FFFFFF, 3));
        c.drawRoundRect(new RectF(77, 43, 83, 57), 2, 2, fill(0xB3FFFFFF));
        c.save();
        Path clip = new Path();
        clip.addRoundRect(new RectF(21, 35, 73, 65), 5, 5, Path.Direction.CW);
        c.clipPath(clip);
        c.drawRect(21, 35, 21 + 52f * level / 100f, 65, fill(hsl(hue(level), 0.9f, 0.55f)));
        c.restore();
        if (pct) {
            Paint p = fill(Color.WHITE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(14);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setShadowLayer(2f, 0, 1, 0xCC000000);
            c.drawText(level + "%", 47, 56, p);
        }
    }

    private static void hourglass(Canvas c, int level) {
        Path glass = new Path();
        glass.moveTo(32, 22); glass.lineTo(68, 22); glass.lineTo(52, 50);
        glass.lineTo(68, 78); glass.lineTo(32, 78); glass.lineTo(48, 50); glass.close();
        c.drawPath(glass, fill(0x14FFFFFF));
        c.save();
        c.clipPath(glass);
        Paint sand = fill(hsl(hue(level), 0.9f, 0.55f));
        c.drawRect(30, 78 - 28f * level / 100f, 70, 80, sand);
        c.drawRect(30, 22, 70, 22 + 28f * (1 - level / 100f), fill(hsl(hue(level), 0.9f, 0.55f) & 0x80FFFFFF | 0x80000000));
        c.restore();
        Paint o = stroke(0xB3FFFFFF, 3);
        o.setStrokeJoin(Paint.Join.ROUND);
        c.drawPath(glass, o);
    }

    private static int lit(int level, int total) {
        int n = (int) Math.ceil(Math.max(0, level) * total / 100.0);
        return level > 0 && n == 0 ? 1 : Math.min(total, n);
    }
}
