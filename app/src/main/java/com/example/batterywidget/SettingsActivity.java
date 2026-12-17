package com.example.batterywidget;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import java.util.ArrayList;
import java.util.Collections;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Настройки: место для погоды, батарейка, время и дата. */
public class SettingsActivity extends Activity {
    private TextView current;
    private TextView status;
    private EditText query;
    private LinearLayout results;
    private int pad;
    private Button clockButton;
    private TextView updInfo;
    private Button updCheck;
    private Button updInstall;
    private boolean updBusy;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);

        root.addView(text("Настройки", 24, true));

        // ----- обновление приложения (сразу вверху) -----
        updInfo = text("", 16, false);
        root.addView(updInfo);
        updCheck = button("Проверить обновления", this::checkUpdates);
        root.addView(updCheck);
        updInstall = button("", this::installUpdate);
        root.addView(updInstall);
        showUpdateInfo(false);


        // ----- погода -----
        root.addView(text("Место для погоды", 19, true));
        current = text("", 16, false);
        root.addView(current);
        query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("Город, район или посёлок");
        root.addView(query);
        root.addView(button("Искать", this::search));
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);
        root.addView(button("Определить по GPS (точно)", this::locate));
        root.addView(button("Обновить погоду сейчас", this::refreshNow));
        status = text("", 15, false);
        root.addView(status);

        // ----- батарейка -----
        final TextView batteryTitle = text("Батарейка", 19, true);
        root.addView(batteryTitle);
        root.addView(text("Оформление виджета", 15, false));
        root.addView(spinner(new String[]{"Мозаика из плиток", "Классика: одна панель", "Графит и лайм", "Стеклянные плитки"}, "layout", 0));
        root.addView(text("Вид батарейки (в классическом оформлении; в мозаике всегда батарейка с жидкостью)", 15, false));
        root.addView(spinner(new String[]{"Стеклянный шар", "Батарейка с жидкостью", "Кольцо из 5 сегментов", "Песочные часы", "Стрелочные часы с дугой заряда"}, "style", 0));
        root.addView(text("Цвет жидкости", 15, false));
        root.addView(spinner(new String[]{"По заряду: красный, оранжевый, зелёный", "Зелёный", "Синий", "Фиолетовый"}, "colormode", 0));
        root.addView(toggle("Плавная анимация жидкости (больше расходует заряд)", "anim", true));
        root.addView(toggle("Показывать проценты", "pct", true));
        root.addView(toggle("Показывать деления (шар и батарейка)", "ticks", true));

        // ----- время -----
        root.addView(text("Время и дата", 19, true));
        root.addView(toggle("24-часовой формат", "h24", true));
        root.addView(toggle("Показывать дату", "showdate", true));
        root.addView(toggle("Показывать «ощущается» и погоду на завтра", "details", true));
        root.addView(text("Формат даты", 15, false));
        root.addView(spinner(new String[]{"вс, 6 декабря", "6 декабря", "06.12.2026"}, "datefmt", 0));

        // ----- часы -----
        final TextView clockTitle = text("Часы", 19, true);
        root.addView(clockTitle);
        root.addView(text("Что открывать при нажатии на время", 15, false));
        clockButton = button(clockLabel(), this::pickClock);
        root.addView(clockButton);

        // ----- кнопки -----
        final TextView buttonsTitle = text("Кнопки внизу виджета", 19, true);
        root.addView(buttonsTitle);
        root.addView(text("Какое приложение открывает каждая кнопка", 15, false));
        String[] colors = {"Кнопка 1", "Кнопка 2", "Кнопка 3", "Кнопка 4", "Кнопка 5"};
        for (int i = 0; i < colors.length; i++) {
            final int n = i + 1;
            final String title = colors[i];
            final Button b = button("", null);
            b.setOnClickListener(x -> pickButton(n, title, b));
            b.setText(buttonLabel(n, title));
            root.addView(b);
        }
        root.addView(text("Вид кнопок", 15, false));
        root.addView(spinner(new String[]{"Стекло с подписями", "Круглые стеклянные", "Док (общая капсула)", "Неон", "Минимализм"}, "btnstyle", 0));
        root.addView(toggle("Показывать название приложения (стиль «Стекло»)", "btnnames", true));

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
        showCurrent();
        final String section = getIntent().getStringExtra("section");
        final ScrollView sv = scroll;
        if ("battery".equals(section)) sv.post(() -> sv.scrollTo(0, batteryTitle.getTop()));
        else if ("buttons".equals(section)) sv.post(() -> sv.scrollTo(0, buttonsTitle.getTop()));
        else if ("clock".equals(section)) sv.post(() -> sv.scrollTo(0, clockTitle.getTop()));
    }

    private void showUpdateInfo(boolean checkedNow) {
        String base = "Версия " + Updater.currentName(this);
        if (Updater.available(this)) {
            updInfo.setText(base + ". Доступна новая: " + Updater.availableName(this));
            updInstall.setText("Скачать и установить " + Updater.availableName(this));
            updInstall.setVisibility(View.VISIBLE);
        } else {
            updInfo.setText(base + (updBusy ? ". Проверяю…" : checkedNow ? ". Это последняя версия."
                    : ". Нажмите, чтобы проверить новую версию."));
            updInstall.setVisibility(View.GONE);
        }
        updCheck.setEnabled(!updBusy);
    }

    private void checkUpdates() {
        if (updBusy) return;
        updBusy = true;
        showUpdateInfo(false);
        new Thread(() -> {
            final boolean ok = Updater.check(this);
            runOnUiThread(() -> {
                updBusy = false;
                showUpdateInfo(true);
                if (!ok) updInfo.setText("Не удалось проверить обновления: нет сети.");
            });
        }).start();
    }

    private void installUpdate() {
        if (updBusy || !Updater.available(this)) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            updInfo.setText("Разрешите установку из этого приложения, затем нажмите кнопку ещё раз.");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        updBusy = true;
        updInfo.setText("Скачиваю обновление…");
        new Thread(() -> {
            Updater.install(this);
            runOnUiThread(() -> {
                updBusy = false;
                showUpdateInfo(false);
            });
        }).start();
    }

    private String buttonApp(int n) {
        String pkg = Weather.settings(this).getString("btn" + n + "pkg", "");
        if (pkg.isEmpty()) return "не выбрано";
        try {
            return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    private String buttonLabel(int n, String title) {
        return title + ": " + buttonApp(n);
    }

    private void pickButton(final int n, final String title, final Button b) {
        final PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        Collections.sort(apps, (a, c2) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(c2.loadLabel(pm))));
        String[] names = new String[apps.size() + 1];
        names[0] = "Не выбрано";
        for (int i = 0; i < apps.size(); i++) names[i + 1] = String.valueOf(apps.get(i).loadLabel(pm));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setItems(names, (d, which) -> {
                    String pkg = which == 0 ? "" : apps.get(which - 1).activityInfo.packageName;
                    Weather.settings(this).edit().putString("btn" + n + "pkg", pkg).apply();
                    b.setText(buttonLabel(n, title));
                    Widgets.updateAll(this);
                })
                .show();
    }

    private String clockLabel() {
        String pkg = Weather.settings(this).getString("clockpkg", "");
        if (pkg.isEmpty()) return "Автоматически (стандартный будильник)";
        try {
            return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }

    private void pickClock() {
        final PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        final List<ResolveInfo> apps = new ArrayList<>(pm.queryIntentActivities(main, 0));
        Collections.sort(apps, (a, b) -> String.valueOf(a.loadLabel(pm)).compareToIgnoreCase(String.valueOf(b.loadLabel(pm))));
        String[] names = new String[apps.size() + 1];
        names[0] = "Автоматически (стандартный будильник)";
        for (int i = 0; i < apps.size(); i++) names[i + 1] = String.valueOf(apps.get(i).loadLabel(pm));
        new AlertDialog.Builder(this)
                .setTitle("Приложение для часов")
                .setItems(names, (d, which) -> {
                    String pkg = which == 0 ? "" : apps.get(which - 1).activityInfo.packageName;
                    Weather.settings(this).edit().putString("clockpkg", pkg).apply();
                    clockButton.setText(clockLabel());
                    Widgets.updateAll(this);
                })
                .show();
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, pad, 0, 0);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private Button button(String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private Switch toggle(String label, final String key, boolean def) {
        Switch sw = new Switch(this);
        sw.setText(label);
        sw.setPadding(0, pad / 2, 0, pad / 2);
        sw.setChecked(Weather.settings(this).getBoolean(key, def));
        sw.setOnCheckedChangeListener((v, on) -> {
            Weather.settings(this).edit().putBoolean(key, on).apply();
            Widgets.updateAll(this);
        });
        return sw;
    }

    private Spinner spinner(String[] items, final String key, final int def) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, items);
        ad.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(ad);
        sp.setSelection(Math.max(0, Math.min(items.length - 1, Weather.settings(this).getInt(key, def))));
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                if (pos != Weather.settings(SettingsActivity.this).getInt(key, def)) {
                    Weather.settings(SettingsActivity.this).edit().putInt(key, pos).apply();
                    Widgets.updateAll(SettingsActivity.this);
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });
        return sp;
    }

    private void showCurrent() {
        String region = Weather.region(this);
        current.setText("Сейчас: " + Weather.city(this) + (region.isEmpty() ? "" : " (" + region + ")"));
    }

    private void saved(String city) {
        showCurrent();
        results.removeAllViews();
        status.setText("Выбрано: " + city);
        Weather.request(this);
        Widgets.updateAll(this);
    }

    private void search() {
        final String q = query.getText().toString().trim();
        if (q.isEmpty()) return;
        status.setText("Ищу…");
        results.removeAllViews();
        new Thread(() -> {
            final List<String[]> found = Weather.search(q);
            runOnUiThread(() -> {
                if (found == null) {
                    status.setText("Нет интернета или сервис недоступен");
                } else if (found.isEmpty()) {
                    status.setText("Ничего не найдено");
                } else {
                    status.setText("Выберите место:");
                    for (final String[] r : found) {
                        String label = r[2] + (r[3].isEmpty() ? "" : "\n" + r[3]);
                        Button b = button(label, () -> {
                            Weather.saveLocation(this, r[0], r[1], r[2], r[3]);
                            saved(r[2]);
                        });
                        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
                        results.addView(b);
                    }
                }
            });
        }).start();
    }

    private boolean has(String permission) {
        return checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private void locate() {
        if (!has(Manifest.permission.ACCESS_FINE_LOCATION) && !has(Manifest.permission.ACCESS_COARSE_LOCATION)) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, 3);
            return;
        }
        final LocationManager lm = getSystemService(LocationManager.class);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
            // разрешение не выдано
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < 10 * 60 * 1000L) {
            useLocation(best);
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) && has(Manifest.permission.ACCESS_FINE_LOCATION)
                ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        if (provider == null) {
            if (best != null) useLocation(best);
            else status.setText("Включите геолокацию в настройках телефона или найдите место по названию");
            return;
        }
        status.setText("Определяю местоположение, это может занять до минуты…");
        final boolean[] done = {false};
        final Location fallback = best;
        final Handler handler = new Handler(Looper.getMainLooper());
        final LocationListener listener = new LocationListener() {
            @Override
            public void onLocationChanged(Location l) {
                if (done[0]) return;
                done[0] = true;
                handler.removeCallbacksAndMessages(null);
                useLocation(l);
            }

            @Override
            public void onStatusChanged(String p, int s, Bundle e) {
            }

            @Override
            public void onProviderEnabled(String p) {
            }

            @Override
            public void onProviderDisabled(String p) {
            }
        };
        try {
            lm.requestSingleUpdate(provider, listener, Looper.getMainLooper());
            handler.postDelayed(() -> {
                if (done[0]) return;
                done[0] = true;
                lm.removeUpdates(listener);
                if (fallback != null) useLocation(fallback);
                else status.setText("Не удалось определить местоположение за 45 секунд. Выйдите на открытое место или найдите место по названию");
            }, 45000);
        } catch (Exception e) {
            status.setText("Не удалось определить местоположение. Найдите место по названию");
        }
    }

    private void useLocation(final Location l) {
        status.setText("Определяю название места…");
        new Thread(() -> {
            String city = "Моя точка";
            String region = "";
            try {
                List<Address> a = new Geocoder(this, new Locale("ru")).getFromLocation(l.getLatitude(), l.getLongitude(), 1);
                if (a != null && !a.isEmpty()) {
                    Address ad = a.get(0);
                    if (ad.getLocality() != null) city = ad.getLocality();
                    else if (ad.getSubAdminArea() != null) city = ad.getSubAdminArea();
                    if (ad.getSubLocality() != null) region = ad.getSubLocality();
                    else if (ad.getAdminArea() != null) region = ad.getAdminArea();
                }
            } catch (Exception ignored) {
                // название необязательно
            }
            final String c = city;
            final String r = region;
            runOnUiThread(() -> {
                Weather.saveLocation(this, String.valueOf(l.getLatitude()), String.valueOf(l.getLongitude()), c, r);
                saved(c);
            });
        }).start();
    }

    private void refreshNow() {
        status.setText("Обновляю погоду…");
        new Thread(() -> {
            Weather.refresh(this, true);
            Widgets.updateAll(this);
            runOnUiThread(() -> {
                android.content.SharedPreferences d = Weather.data(this);
                status.setText(d.getBoolean("has", false)
                        ? "Готово: " + d.getInt("temp", 0) + "°, " + Weather.describe(d.getInt("code", 3))
                        : "Не удалось получить погоду, проверьте интернет");
            });
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(code, perms, grants);
        if (code == 3 && (has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION))) {
            locate();
        }
    }
}
