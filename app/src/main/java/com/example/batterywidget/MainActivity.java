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

        final TextView transpText = new TextView(this);
        transpText.setTextSize(17);
        transpText.setPadding(0, pad, 0, 0);
        int transp = Weather.settings(this).getInt("transp2", 50);
        transpText.setText("Прозрачность фона виджета: " + transp + "%");
        root.addView(transpText);
        SeekBar bar = new SeekBar(this);
        bar.setMax(80);
        bar.setProgress(transp);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar b, int value, boolean fromUser) {
                transpText.setText("Прозрачность фона виджета: " + value + "%");
                Weather.settings(MainActivity.this).edit().putInt("transp2", value).apply();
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
