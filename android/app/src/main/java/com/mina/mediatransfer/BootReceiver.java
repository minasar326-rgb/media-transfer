package com.mina.mediatransfer;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Uploader.room(c).length() == 8) SyncJobService.schedule(c);
    }
}
