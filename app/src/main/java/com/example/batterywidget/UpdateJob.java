package com.example.batterywidget;

import android.app.job.JobParameters;
import android.app.job.JobService;

public class UpdateJob extends JobService {
    @Override
    public boolean onStartJob(final JobParameters p) {
        final boolean force = p.getJobId() == Weather.JOB_NOW;
        new Thread(() -> {
            Weather.refresh(this, force);
            Widgets.updateAll(this);
            Updater.background(this);
            jobFinished(p, false);
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return false;
    }
}
