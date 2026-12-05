package com.example.batterywidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SystemReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        Widgets.schedule(c);
        Widgets.updateAll(c);
        if (Widgets.liveEnabled(c)) c.startForegroundService(new Intent(c, LiveService.class));
    }
}
