package com.carlauncher.home;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** External automation hook: send broadcast com.meeru.ACTION_GOODBYE to show the shutdown ritual. */
public class MeeruGoodbyeReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        try {
            Intent open = new Intent(context, MainActivity.class);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            open.setAction(MainActivity.ACTION_GOODBYE);
            context.startActivity(open);
        } catch (Exception ignored) {}
    }
}
