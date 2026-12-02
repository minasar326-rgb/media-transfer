package com.mina.mediatransfer;

import android.app.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;

public class UploadService extends Service {
    static final String CH = "mt_upload";
    volatile boolean stop = false;

    static void start(Context c) {
        Intent i = new Intent(c, UploadService.class);
        if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
    }

    Notification build(String text, int done, int total) {
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CH, "رفع الصور والفيديوهات", NotificationManager.IMPORTANCE_LOW);
            getSystemService(NotificationManager.class).createNotificationChannel(ch);
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_launcher).setContentTitle("نقل الملفات").setContentText(text).setOngoing(true)
         .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE));
        if (total > 0) b.setProgress(total, done, false);
        return b.build();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        Notification n = build("جاري التحضير…", 0, 0);
        if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, n);
        new Thread(() -> {
            Uploader u = new Uploader(this);
            NotificationManager nm = getSystemService(NotificationManager.class);
            boolean ok = u.runAll(new Uploader.Cb() {
                public void progress(int d, int t, String name) { nm.notify(1, build("بيترفع " + (d + 1) + " من " + t, d, t)); }
                public boolean cancelled() { return stop; }
            });
            stopForeground(true);
            if (ok) {
                Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, CH) : new Notification.Builder(this);
                nm.notify(2, b.setSmallIcon(R.drawable.ic_launcher).setContentTitle("نقل الملفات").setContentText("خلص رفع كل الصور والفيديوهات ✓").setAutoCancel(true).build());
            }
            stopSelf();
        }).start();
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() { stop = true; }
    @Override public IBinder onBind(Intent i) { return null; }
}
