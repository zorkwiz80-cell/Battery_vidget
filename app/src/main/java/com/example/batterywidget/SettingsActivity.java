package com.example.batterywidget;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

/** Настройки погоды: выбор места из списка, точное определение по GPS, ввод координат. */
public class SettingsActivity extends Activity {
    private TextView current;
    private TextView status;
    private EditText query;
    private EditText latField;
    private EditText lonField;
    private LinearLayout results;
    private int pad;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad * 2, pad, pad);

        root.addView(text("Настройки погоды", 22, true));
        current = text("", 16, false);
        root.addView(current);

        root.addView(text("1. Выбрать место из списка", 17, true));
        query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("Город, район или посёлок");
        root.addView(query);
        root.addView(button("Искать", this::search));
        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        root.addView(results);

        root.addView(text("2. Определить точно по GPS", 17, true));
        root.addView(button("Определить моё местоположение", this::locate));

        root.addView(text("3. Ввести координаты вручную", 17, true));
        latField = number("Широта, например 53.2001");
        lonField = number("Долгота, например 50.15");
        root.addView(latField);
        root.addView(lonField);
        root.addView(button("Применить координаты", this::manual));

        root.addView(button("Обновить погоду сейчас", this::refreshNow));
        status = text("", 15, false);
        root.addView(status);
        TextView source = text("Источник погоды: Open-Meteo. Яндекс Погода не подключена: её API платный и рассчитан на бизнес.", 13, false);
        root.addView(source);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
        showCurrent();
    }

    private TextView text(String s, int sp, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setPadding(0, pad, 0, 0);
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private EditText number(String hint) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        return e;
    }

    private Button button(String title, Runnable action) {
        Button b = new Button(this);
        b.setText(title);
        b.setAllCaps(false);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void showCurrent() {
        String region = Weather.region(this);
        String lat = Weather.settings(this).getString("lat", "53.2001");
        String lon = Weather.settings(this).getString("lon", "50.15");
        current.setText("Сейчас: " + Weather.city(this) + (region.isEmpty() ? "" : " (" + region + ")")
                + "\nКоординаты: " + lat + ", " + lon);
    }

    private void saved(String city, String region) {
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
                            saved(r[2], r[3]);
                        });
                        b.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
                        results.addView(b);
                    }
                }
            });
        }).start();
    }

    private void manual() {
        try {
            double lat = Double.parseDouble(latField.getText().toString().trim().replace(',', '.'));
            double lon = Double.parseDouble(lonField.getText().toString().trim().replace(',', '.'));
            if (lat < -90 || lat > 90 || lon < -180 || lon > 180) throw new NumberFormatException();
            String name = query.getText().toString().trim();
            if (name.isEmpty()) name = "Моя точка";
            Weather.saveLocation(this, String.valueOf(lat), String.valueOf(lon), name, "");
            saved(name, "");
        } catch (NumberFormatException e) {
            status.setText("Проверьте координаты: широта от −90 до 90, долгота от −180 до 180");
        }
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
        LocationManager lm = getSystemService(LocationManager.class);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
        } catch (SecurityException ignored) {
            // разрешение не выдано
        }
        // свежая точка не старше 10 минут подходит сразу
        if (best != null && System.currentTimeMillis() - best.getTime() < 10 * 60 * 1000L) {
            useLocation(best);
            return;
        }
        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) && has(Manifest.permission.ACCESS_FINE_LOCATION)
                ? LocationManager.GPS_PROVIDER
                : lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : null;
        if (provider == null) {
            if (best != null) useLocation(best);
            else status.setText("Включите геолокацию в настройках телефона или введите место вручную");
            return;
        }
        status.setText("Определяю местоположение, это может занять до минуты…");
        final boolean[] done = {false};
        final Location fallback = best;
        final android.os.Handler handler = new android.os.Handler(Looper.getMainLooper());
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
                else status.setText("Не удалось определить местоположение за 45 секунд. Выйдите на открытое место или введите место вручную");
            }, 45000);
        } catch (Exception e) {
            status.setText("Не удалось определить местоположение. Введите место вручную");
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
                saved(c, r);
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
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 3 && (has(Manifest.permission.ACCESS_FINE_LOCATION) || has(Manifest.permission.ACCESS_COARSE_LOCATION))) {
            locate();
        }
    }
}
