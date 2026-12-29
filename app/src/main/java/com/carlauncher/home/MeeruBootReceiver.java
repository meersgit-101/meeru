package com.carlauncher.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Starts Meeru on head unit boot so the dashboard is ready immediately. */
public class MeeruBootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Intent launch = new Intent(context, MainActivity.class);
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            launch.putExtra(MainActivity.EXTRA_FROM_BOOT, true);
            context.startActivity(launch);
        } catch (Exception ignored) {}
    }
}
