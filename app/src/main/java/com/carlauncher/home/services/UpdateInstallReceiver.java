package com.carlauncher.home.services;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Receives PackageInstaller session results for in-app updates and opens Android's confirm UI. */
public class UpdateInstallReceiver extends BroadcastReceiver {
    public static final String ACTION_INSTALL_RESULT = "com.meeru.action.INSTALL_RESULT";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    context.startActivity(confirm);
                } catch (Exception e) {
                    toast(context, "Couldn't open the install prompt");
                }
            }
            return;
        }
        if (status == PackageInstaller.STATUS_SUCCESS) {
            toast(context, "Meeru update installed");
            return;
        }
        String msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        if (msg == null || msg.trim().isEmpty()) msg = "Install was cancelled or failed";
        toast(context, "Update failed: " + msg);
    }

    private static void toast(Context c, String msg) {
        try { Toast.makeText(c.getApplicationContext(), msg, Toast.LENGTH_LONG).show(); } catch (Exception ignored) {}
    }
}
