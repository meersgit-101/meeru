package com.carlauncher.home.services;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;

import com.carlauncher.home.core.Prefs;

/**
 * Android Auto bridge integration: Open Headunit (com.andrerinas.headunitrevived, Native Mode
 * automation broadcasts) or DiAuto (launch intent), with optional custom package override.
 * Third-party, open-source, uncertified bridges — explicitly outside Meeru's warranty/support.
 */
public class AutoBridge {
    public static final String OPENHU_PKG = "com.andrerinas.headunitrevived";
    public static final String OPENHU_RECEIVER = "com.andrerinas.openheadunit.automation.AutomationReceiver";
    public static final String OPENHU_PREFIX = "com.andrerinas.openheadunit.";
    public static final String DIAUTO_PKG = "com.diuto.autobox";
    public static final String AA_PKG = "com.google.android.projection.gearhead";

    public static final String[] BRIDGE_NAMES = {"Open Headunit", "DiAuto", "None"};
    /** Open Headunit connection modes. USB is the default: plug the phone into the head unit's USB port. */
    public static final int AA_MODE_USB = 0;
    public static final int AA_MODE_AUTO = 1;     // USB first, plus a Bluetooth wake for wireless phones
    public static final int AA_MODE_WIRELESS = 2; // Bluetooth wake only (previous behaviour)
    public static final String[] MODE_NAMES = {"USB cable", "USB + wireless", "Wireless (Bluetooth wake)"};
    public static final String[] MODE_DESCRIPTIONS = {
            "Plug the phone into the head unit's USB port. Meeru asks Open Headunit to check USB and opens its session screen (ACTION_CONNECT without ip/mac + ACTION_CHECK_USB).",
            "Checks USB first, then also wakes the paired phone over Bluetooth for wireless Android Auto. A USB session in progress outranks the wake.",
            "Wakes the configured phone by Bluetooth name / MAC (ACTION_NATIVE_AA_POKE + ACTION_CONNECT), like Meeru 1.0."
    };

    public static int bridgeFor(Prefs p) { return p.aaBridge(); }

    public static String modeLabel(Prefs p) {
        int m = p.aaMode();
        return MODE_NAMES[m < 0 || m >= MODE_NAMES.length ? 0 : m];
    }

    public static String bridgePackage(Prefs p) {
        int b = p.aaBridge();
        if (b == 0) return OPENHU_PKG;
        if (b == 1) return !p.aaCustomPkg().isEmpty() ? p.aaCustomPkg() : DIAUTO_PKG;
        return !p.aaCustomPkg().isEmpty() ? p.aaCustomPkg() : AA_PKG;
    }

    public static boolean isInstalled(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            ctx.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isBridgeInstalled(Context ctx, Prefs p) {
        return isInstalled(ctx, bridgePackage(p));
    }

    public static String bridgeLabel(Prefs p) {
        int b = p.aaBridge();
        if (b == 0) return "Open Headunit";
        if (b == 1) return "DiAuto";
        return "Android Auto";
    }

    /**
     * Connect / launch the selected Android Auto bridge.
     * Open Headunit (com.andrerinas.openheadunit.* actions sent explicitly to its AutomationReceiver):
     *  - USB (default): ACTION_CONNECT with no ip/mac/device_name tells Open Headunit to check USB; we also
     *    send ACTION_CHECK_USB for an immediate accessory check. USB needs no Bluetooth name/MAC pairing.
     *  - USB + wireless: the USB sequence first, then ACTION_NATIVE_AA_POKE + ACTION_CONNECT with
     *    device_name / mac. A USB session in progress outranks the Bluetooth wake.
     *  - Wireless: only the Bluetooth wake / ACTION_CONNECT(no_ui=true) path, like Meeru 1.0.
     * Returns a user-readable status message.
     */
    public static String connect(Context ctx, Prefs p) {
        int b = p.aaBridge();
        if (b == 0) {
            if (!isInstalled(ctx, OPENHU_PKG)) {
                return "Open Headunit is not installed on this head unit";
            }
            try {
                int mode = p.aaMode();
                if (mode == AA_MODE_USB || mode == AA_MODE_AUTO) {
                    sendUsbConnect(ctx);
                }
                if (mode == AA_MODE_AUTO || mode == AA_MODE_WIRELESS) {
                    sendWirelessConnect(ctx, p);
                }
                if (mode == AA_MODE_USB) return "Checking USB for Android Auto through Open Headunit…";
                if (mode == AA_MODE_AUTO) return "Checking USB first, then waking " + p.openhuDeviceName() + "…";
                return "Waking phone via Open Headunit (" + p.openhuDeviceName() + ")…";
            } catch (Exception e) {
                return "Could not signal Open Headunit: " + e.getClass().getSimpleName();
            }
        }
        if (b == 1) {
            String pkg = bridgePackage(p);
            if (!isInstalled(ctx, pkg)) return "DiAuto is not installed (" + pkg + ")";
            String msg = launchPackage(ctx, pkg);
            return msg != null ? msg : "DiAuto launched";
        }
        // None: try system Android Auto / Google Maps / any navigation
        String pkg = bridgePackage(p);
        if (isInstalled(ctx, pkg)) {
            String m = launchPackage(ctx, pkg);
            return m != null ? m : "Android Auto launched";
        }
        return "No Android Auto bridge selected — pick Open Headunit or DiAuto in Settings";
    }

    /**
     * USB path: ACTION_CONNECT without ip / mac / device_name makes Open Headunit check USB (the session
     * screen is shown because no_ui is false), and ACTION_CHECK_USB triggers an immediate USB accessory
     * check and clears any transient dismiss state. Works on Android 8+ via an explicit component.
     */
    private static void sendUsbConnect(Context ctx) {
        try {
            Intent c = new Intent(OPENHU_PREFIX + "ACTION_CONNECT");
            c.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            c.putExtra("no_ui", false);
            ctx.sendBroadcast(c);
        } catch (Exception ignored) {}
        try {
            Intent check = new Intent(OPENHU_PREFIX + "ACTION_CHECK_USB");
            check.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            ctx.sendBroadcast(check);
        } catch (Exception ignored) {}
    }

    /** Wireless path: Bluetooth wake for Native AA (device_name / mac) followed by ACTION_CONNECT(no_ui). */
    private static void sendWirelessConnect(Context ctx, Prefs p) {
        try {
            Intent i = new Intent(OPENHU_PREFIX + "ACTION_NATIVE_AA_POKE");
            i.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            i.putExtra("device_name", p.openhuDeviceName());
            if (!p.openhuMac().isEmpty()) i.putExtra("mac", p.openhuMac());
            ctx.sendBroadcast(i);
        } catch (Exception ignored) {}
        try {
            Intent c = new Intent(OPENHU_PREFIX + "ACTION_CONNECT");
            c.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            c.putExtra("device_name", p.openhuDeviceName());
            if (!p.openhuMac().isEmpty()) c.putExtra("mac", p.openhuMac());
            c.putExtra("no_ui", true);
            ctx.sendBroadcast(c);
        } catch (Exception ignored) {}
    }

    public static String disconnect(Context ctx, Prefs p) {
        if (p.aaBridge() != 0) return "Disconnect is handled inside " + bridgeLabel(p);
        if (!isInstalled(ctx, OPENHU_PKG)) return "Open Headunit not installed";
        try {
            Intent i = new Intent(OPENHU_PREFIX + "ACTION_DISCONNECT");
            i.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            ctx.sendBroadcast(i);
            return "Disconnected Open Headunit";
        } catch (Exception e) {
            return "Disconnect failed";
        }
    }

    public static String queryState(Context ctx, Prefs p) {
        if (p.aaBridge() != 0) return bridgeLabel(p) + " status is shown inside the bridge app";
        if (!isInstalled(ctx, OPENHU_PKG)) return "Open Headunit not installed";
        try {
            Intent i = new Intent(OPENHU_PREFIX + "ACTION_QUERY_STATE");
            i.setComponent(new ComponentName(OPENHU_PKG, OPENHU_RECEIVER));
            i.putExtra("device_name", p.openhuDeviceName());
            ctx.sendBroadcast(i);
            return "State query sent";
        } catch (Exception e) {
            return "Query failed";
        }
    }

    public static String launchBridgeApp(Context ctx, Prefs p) {
        String pkg = bridgePackage(p);
        if (!isInstalled(ctx, pkg)) return bridgeLabel(p) + " is not installed (" + pkg + ")";
        String m = launchPackage(ctx, pkg);
        return m != null ? m : "Opened " + bridgeLabel(p);
    }

    public static String openBridgeSettings(Context ctx, Prefs p) {
        String pkg = bridgePackage(p);
        if (!isInstalled(ctx, pkg)) return bridgeLabel(p) + " is not installed";
        try {
            Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(android.net.Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
            return "Opened app settings";
        } catch (Exception e) {
            return "Could not open settings";
        }
    }

    /**
     * Open Google Maps on its normal launch screen (no destination, no navigation started by Meeru).
     * If Google Maps is already navigating, Android resumes that navigation inside the app.
     * Returns null on success or a user-readable error.
     */
    public static String openGoogleMaps(Context ctx) {
        return launchPackage(ctx, "com.google.android.apps.maps");
    }

    public static String launchApp(Context ctx, String pkg) {
        if (pkg == null || pkg.isEmpty()) return "App is not installed";
        return launchPackage(ctx, pkg);
    }

    private static String launchPackage(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent launch = pm.getLaunchIntentForPackage(pkg);
            if (launch == null) {
                if ("com.google.android.apps.maps".equals(pkg)) return "Google Maps isn't installed on this device";
                return "No launch activity for " + pkg;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(launch);
            return null;
        } catch (Exception e) {
            return "Launch failed: " + e.getClass().getSimpleName();
        }
    }

    /** Try to open a maps/navigation app to the saved city; returns message or null on success. */
    public static String openMaps(Context ctx, double lat, double lon, String label) {
        try {
            Intent geo = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("geo:" + lat + "," + lon + "?q=" + lat + "," + lon + "(" + android.net.Uri.encode(label) + ")"));
            geo.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (geo.resolveActivity(ctx.getPackageManager()) != null) {
                ctx.startActivity(geo);
                return null;
            }
        } catch (Exception ignored) {}
        try {
            Intent web = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.openstreetmap.org/?mlat=" + lat + "&mlon=" + lon + "#map=12/" + lat + "/" + lon));
            web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(web);
            return null;
        } catch (Exception e) {
            return "No maps app found";
        }
    }
}
