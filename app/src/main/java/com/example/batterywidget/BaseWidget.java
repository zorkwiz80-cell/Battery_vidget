package com.example.batterywidget;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;

public class BaseWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        Widgets.schedule(c);
        Widgets.updateAll(c);
        Weather.request(c);
        if (Widgets.liveEnabled(c)) LiveService.start(c);
    }
}
