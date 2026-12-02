package com.mina.mediatransfer;

import android.app.job.*;
import android.content.ComponentName;
import android.content.Context;
import android.provider.MediaStore;

public class SyncJobService extends JobService {
    static final int PERIODIC = 11, TRIGGER = 12;
    volatile boolean stopped = false;

    static void schedule(Context c) {
        JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        boolean wifi = c.getSharedPreferences("mt", 0).getBoolean("wifiOnly", true);
        int net = wifi ? JobInfo.NETWORK_TYPE_UNMETERED : JobInfo.NETWORK_TYPE_ANY;
        ComponentName cn = new ComponentName(c, SyncJobService.class);
        try { js.schedule(new JobInfo.Builder(PERIODIC, cn).setPeriodic(15 * 60 * 1000L).setRequiredNetworkType(net).setPersisted(true).build()); } catch (Exception e) { }
        if (android.os.Build.VERSION.SDK_INT < 24) return;
        JobInfo.Builder t = new JobInfo.Builder(TRIGGER, cn).setRequiredNetworkType(net).setPersisted(false)
            .addTriggerContentUri(new JobInfo.TriggerContentUri(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
            .addTriggerContentUri(new JobInfo.TriggerContentUri(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
            .setTriggerContentUpdateDelay(15000).setTriggerContentMaxDelay(120000);
        try { js.schedule(t.build()); } catch (Exception e) { }
    }

    @Override public boolean onStartJob(JobParameters p) {
        stopped = false;
        new Thread(() -> {
            Uploader u = new Uploader(this);
            boolean ok = true;
            if (Uploader.room(this).length() == 8) ok = u.runAll(new Uploader.Cb() {
                public void progress(int d, int t, String n) { }
                public boolean cancelled() { return stopped; }
            });
            if (p.getJobId() == TRIGGER) schedule(this);
            jobFinished(p, !ok && !stopped);
        }).start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters p) { stopped = true; return true; }
}
