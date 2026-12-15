package com.example.batterywidget;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class SystemReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        // сначала следующая точка обновления через 15 минут, чтобы цепочка не прервалась
        Widgets.scheduleAlarm(c, true);
        Widgets.updateAll(c);
        Widgets.schedule(c);
        if (Widgets.liveEnabled(c)) LiveService.start(c);
    }
}
