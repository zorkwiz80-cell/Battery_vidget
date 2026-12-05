package com.example.batterywidget;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(JobParameters p) {
        Widgets.updateAll(this);
        return false;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return false;
    }
}
