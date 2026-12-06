package com.example.batterywidget;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;
import android.text.InputType;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private EditText cityField;
    private TextView status;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad * 2, pad, pad);

        TextView help = new TextView(this);
        help.setTextSize(17);
        help.setText("Добавьте виджет кнопкой ниже или долгим нажатием на рабочем столе → Виджеты.");
        root.addView(help);
        root.addView(pinButton("Добавить большой: время, батарея, погода", BigWidget.class));
        root.addView(pinButton("Добавить вертикальный", VerticalWidget.class));
        root.addView(pinButton("Добавить горизонтальный", HorizontalWidget.class));

        TextView cityTitle = new TextView(this);
        cityTitle.setTextSize(17);
        cityTitle.setPadding(0, pad, 0, 0);
        cityTitle.setText("Город для погоды");
        root.addView(cityTitle);

        cityField = new EditText(this);
        cityField.setInputType(InputType.TYPE_CLASS_TEXT);
        cityField.setSingleLine(true);
        cityField.setText(Weather.city(this));
        root.addView(cityField);

        Button find = new Button(this);
        find.setText("Найти город");
        find.setOnClickListener(v -> findCity());
        root.addView(find);

        Button locate = new Button(this);
        locate.setText("Определить по местоположению");
        locate.setOnClickListener(v -> locate());
        root.addView(locate);

        status = new TextView(this);
        status.setText("Сейчас: " + Weather.city(this));
        root.addView(status);

        final TextView transpText = new TextView(this);
        transpText.setTextSize(17);
        transpText.setPadding(0, pad, 0, 0);
        int transp = Weather.settings(this).getInt("transp", 30);
        transpText.setText("Прозрачность фона виджета: " + transp + "%");
        root.addView(transpText);
        SeekBar bar = new SeekBar(this);
        bar.setMax(80);
        bar.setProgress(transp);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                transpText.setText("Прозрачность фона виджета: " + value + "%");
                Weather.settings(MainActivity.this).edit().putInt("transp", value).apply();
            }

            @Override
            public void onStartTrackingTouch(SeekBar b) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar b) {
                Widgets.updateAll(MainActivity.this);
            }
        });
        root.addView(bar);

        Switch live = new Switch(this);
        live.setText("Мгновенное обновление (с уведомлением)");
        live.setPadding(0, pad, 0, 0);
        live.setChecked(Widgets.liveEnabled(this));
        live.setOnCheckedChangeListener((v, on) -> {
            getSharedPreferences("settings", MODE_PRIVATE).edit().putBoolean("live", on).apply();
            Intent s = new Intent(this, LiveService.class);
            if (on) {
                if (Build.VERSION.SDK_INT >= 33) {
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
                }
                startForegroundService(s);
            } else {
                stopService(s);
            }
        });
        root.addView(live);

        ScrollView scroll = new ScrollView(this);
        scroll.setFitsSystemWindows(true);
        scroll.addView(root);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Widgets.schedule(this);
        Widgets.updateAll(this);
        Weather.request(this);
        if (Widgets.liveEnabled(this)) startForegroundService(new Intent(this, LiveService.class));
    }

    private void findCity() {
        final String q = cityField.getText().toString().trim();
        if (q.isEmpty()) return;
        status.setText("Ищу…");
        new Thread(() -> {
            final String[] r = Weather.geocode(q);
            runOnUiThread(() -> {
                if (r == null) {
                    status.setText("Город не найден или нет интернета");
                } else {
                    Weather.saveLocation(this, r[0], r[1], r[2]);
                    cityField.setText(r[2]);
                    status.setText("Сейчас: " + r[2]);
                    Weather.request(this);
                    Widgets.updateAll(this);
                }
            });
        }).start();
    }

    private void locate() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, 2);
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
        if (best != null) {
            useLocation(best);
            return;
        }
        status.setText("Определяю местоположение…");
        String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                ? LocationManager.NETWORK_PROVIDER : LocationManager.PASSIVE_PROVIDER;
        try {
            lm.requestSingleUpdate(provider, new LocationListener() {
                @Override
                public void onLocationChanged(Location l) {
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
            }, Looper.getMainLooper());
        } catch (Exception e) {
            status.setText("Не удалось определить местоположение. Введите город вручную.");
        }
    }

    private void useLocation(final Location l) {
        status.setText("Определяю город…");
        new Thread(() -> {
            String name = "Моё место";
            try {
                List<Address> a = new Geocoder(this, new Locale("ru")).getFromLocation(l.getLatitude(), l.getLongitude(), 1);
                if (a != null && !a.isEmpty() && a.get(0).getLocality() != null) name = a.get(0).getLocality();
            } catch (Exception ignored) {
                // название города необязательно
            }
            final String city = name;
            runOnUiThread(() -> {
                Weather.saveLocation(this, String.valueOf(l.getLatitude()), String.valueOf(l.getLongitude()), city);
                cityField.setText(city);
                status.setText("Сейчас: " + city);
                Weather.request(this);
                Widgets.updateAll(this);
            });
        }).start();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 2 && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) locate();
    }

    private Button pinButton(String title, Class<?> cls) {
        Button b = new Button(this);
        b.setText(title);
        b.setOnClickListener(v -> {
            AppWidgetManager m = getSystemService(AppWidgetManager.class);
            if (m.isRequestPinAppWidgetSupported()) {
                m.requestPinAppWidget(new ComponentName(this, cls), null, null);
            } else {
                b.setText("Добавьте через меню «Виджеты»");
            }
        });
        return b;
    }
}
