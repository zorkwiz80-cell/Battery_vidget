package com.example.batterywidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

/** Нажатие на погоду в виджете: обновить погоду сейчас. */
public class WeatherRefreshReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Weather.request(c);
        Toast.makeText(c, "Обновляю погоду…", Toast.LENGTH_SHORT).show();
    }
}
