package com.example.batterywidget;

import android.Manifest;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

public class MainActivity extends Activity {
    private TextView bgText;
    private Button bgButton;
    private TextView updText;
    private Button updButton;
    private Button checkButton;
    private boolean checking;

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

        Button settings = new Button(this);
        settings.setAllCaps(false);
        settings.setText("Настройки погоды и местоположения");
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        root.addView(settings);

        // ----- обновление приложения -----
        final TextView updTitle = new TextView(this);
        updTitle.setTextSize(19);
        updTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        updTitle.setPadding(0, pad, 0, 0);
        updTitle.setText("Обновление приложения");
        root.addView(updTitle);
        updText = new TextView(this);
        updText.setTextSize(16);
        root.addView(updText);
        checkButton = new Button(this);
        checkButton.setAllCaps(false);
        checkButton.setText("Проверить обновления");
        checkButton.setOnClickListener(v -> onCheckButton());
        root.addView(checkButton);
        updButton = new Button(this);
        updButton.setAllCaps(false);
        updButton.setOnClickListener(v -> onUpdateButton());
        root.addView(updButton);
        Switch auto = new Switch(this);
        auto.setText("Обновлять автоматически, когда выйдет новая версия");
        auto.setPadding(0, pad / 2, 0, 0);
        auto.setChecked(Weather.settings(this).getBoolean("autoupdate", true));
        auto.setOnCheckedChangeListener((v, on) ->
                Weather.settings(this).edit().putBoolean("autoupdate", on).apply());
        root.addView(auto);
        showUpdate();

        final TextView transpText = new TextView(this);
        transpText.setTextSize(17);
        transpText.setPadding(0, pad, 0, 0);
        int transp = Weather.settings(this).getInt("transp3", 50);
        transpText.setText("Прозрачность фона виджета: " + transp + "%");
        root.addView(transpText);
        SeekBar bar = new SeekBar(this);
        bar.setMax(80);
        bar.setProgress(transp);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                transpText.setText("Прозрачность фона виджета: " + value + "%");
                Weather.settings(MainActivity.this).edit().putInt("transp3", value).apply();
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

        // ----- работа в фоне -----
        bgText = new TextView(this);
        bgText.setTextSize(15);
        bgText.setPadding(0, pad, 0, 0);
        root.addView(bgText);
        bgButton = new Button(this);
        bgButton.setAllCaps(false);
        bgButton.setText("Разрешить работу в фоне (для точного обновления)");
        bgButton.setOnClickListener(v -> startActivity(new Intent(
                android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                android.net.Uri.parse("package:" + getPackageName()))));
        root.addView(bgButton);


        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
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
        if (Widgets.liveEnabled(this)) LiveService.start(this);
        showBackground();
        showUpdate();
        // при открытии приложения сразу узнаём о новой версии
        new Thread(() -> {
            if (Updater.check(this)) runOnUiThread(this::showUpdate);
        }).start();
    }

    private void showBackground() {
        boolean ok = getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName());
        bgText.setText(ok ? "Работа в фоне разрешена: заряд на виджете обновляется сразу."
                : "Чтобы заряд обновлялся сразу, разрешите приложению работать в фоне. "
                + "На телефонах Oppo, Realme, Xiaomi, Huawei также включите автозапуск и снимите ограничение "
                + "энергопотребления в настройках приложения.");
        bgButton.setVisibility(ok ? android.view.View.GONE : android.view.View.VISIBLE);
        long last = Weather.settings(this).getLong("lastupd", 0);
        String when = last == 0 ? "ещё не обновлялся" : new java.text.SimpleDateFormat("HH:mm:ss",
                java.util.Locale.getDefault()).format(new java.util.Date(last));
        bgText.append("\nСлужба мгновенного обновления: " + (LiveService.running ? "работает" : "не запущена")
                + ".\nВиджет последний раз обновлён: " + when + ".");
    }

    private void showUpdate() {
        if (!Updater.available(this)) Updater.prefs(this).edit().putString("upd_status", "").apply();
        String status = Updater.prefs(this).getString("upd_status", "");
        String base = "Установлена версия " + Updater.currentName(this);
        String tail = status.isEmpty() ? "" : "\n" + status;
        if (Updater.available(this)) {
            updText.setText(base + ". Доступна новая: " + Updater.availableName(this) + tail);
            updButton.setText("Скачать и установить " + Updater.availableName(this));
            updButton.setVisibility(android.view.View.VISIBLE);
        } else {
            updText.setText(base + (checking ? ". Проверяю…" : ". Это последняя версия.") + tail);
            updButton.setVisibility(android.view.View.GONE);
        }
        checkButton.setEnabled(!checking);
    }

    private void onCheckButton() {
        if (checking) return;
        checking = true;
        showUpdate();
        new Thread(() -> {
            boolean ok = Updater.check(this);
            runOnUiThread(() -> {
                checking = false;
                showUpdate();
                if (!ok) updText.setText("Не удалось проверить обновления: нет сети.");
            });
        }).start();
    }

    private void onUpdateButton() {
        if (checking || !Updater.available(this)) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            updText.setText("Разрешите установку из этого приложения, затем нажмите кнопку ещё раз.");
            startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    android.net.Uri.parse("package:" + getPackageName())));
            return;
        }
        checking = true;
        updText.setText("Скачиваю обновление…");
        new Thread(() -> {
            Updater.install(this);
            runOnUiThread(() -> {
                checking = false;
                showUpdate();
            });
        }).start();
    }

    private Button pinButton(String title, Class<?> cls) {
        Button b = new Button(this);
        b.setAllCaps(false);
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
