package com.carlauncher.home;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;

import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.screens.ClockOverlay;
import com.carlauncher.home.screens.CropOverlay;
import com.carlauncher.home.screens.DiagnosticsScreen;
import com.carlauncher.home.screens.GarageScreen;
import com.carlauncher.home.screens.GoodbyeOverlay;
import com.carlauncher.home.screens.HomeScreen;
import com.carlauncher.home.screens.OnboardingScreen;
import com.carlauncher.home.screens.Screen;
import com.carlauncher.home.screens.SettingsScreen;
import com.carlauncher.home.screens.SportScreen;
import com.carlauncher.home.screens.TransferOverlay;
import com.carlauncher.home.screens.VisualizerScreen;
import com.carlauncher.home.screens.WelcomeOverlay;
import com.carlauncher.home.services.AudioRitual;
import com.carlauncher.home.services.GeoTracker;

import java.util.ArrayList;
import java.util.List;

/**
 * Meeru — single-activity car headunit launcher.
 * Screens are plain Java views managed by a tiny router; overlays (welcome, goodbye, transfer)
 * are added on top of the root FrameLayout.
 */
public class MainActivity extends Activity {
    public static final String EXTRA_FROM_BOOT = "from_boot";
    public static final String ACTION_GOODBYE = "com.meeru.ACTION_GOODBYE";
    public static final String ACTION_HEADLIGHT = "com.meeru.ACTION_HEADLIGHT";

    public static final int REQ_PHOTO = 4101;
    public static final int REQ_AUDIO = 4102;
    public static final int REQ_PERMS = 4103;
    public static final int REQ_PROJECTION = 4104;

    public Prefs prefs;
    public Theme theme;
    public FrameLayout root;
    public Screen current;
    public String currentKey = "home";
    public final int[] headlightState = {-1}; // -1 unknown, 0 off, 1 on

    private View overlayView;
    private String overlayKind = "";
    private Runnable pendingPermAction;
    private String pendingSettingsSub;
    private boolean resumed = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final BroadcastReceiver headlightReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int st;
            if (intent != null && intent.getAction() != null && intent.getAction().contains("TOGGLE")) {
                st = headlightState[0] == 1 ? 0 : 1;
            } else {
                st = parseHeadlight(intent);
            }
            if (st >= 0) {
                headlightState[0] = st;
                if (prefs.dayMode() == 3) {
                    applyTheme(true);
                }
            }
        }
    };

    private final Runnable dayNightTick = new Runnable() {
        @Override public void run() {
            if (!resumed) return;
            int mode = prefs.dayMode();
            if (mode == 0 || (mode == 3 && headlightState[0] < 0)) {
                boolean night = prefs.isNightActive(headlightState);
                if (night != theme.night) {
                    theme = Theme.of(prefs.theme(), night);
                    if (current != null) rebuild();
                }
            }
            handler.postDelayed(this, 60000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
        if (Build.VERSION.SDK_INT >= 21) {
            getWindow().setStatusBarColor(0xFF000000);
            getWindow().setNavigationBarColor(0xFF000000);
        }
        getWindow().setBackgroundDrawable(new ColorDrawable(0xFF05070B));
        applyDisplayCutoutMode();
        Ui.init(this);
        prefs = Prefs.get(this);
        theme = Theme.of(prefs.theme(), prefs.isNightActive(headlightState));
        root = new FrameLayout(this);
        root.setBackgroundColor(0xFF05070B);
        setContentView(root);
        Ui.edgeToEdgeFullscreen(this);

        IntentFilter hf = new IntentFilter();
        hf.addAction(ACTION_HEADLIGHT);
        hf.addAction("com.meeru.ACTION_HEADLIGHT_TOGGLE");
        hf.addAction("android.intent.action.HEADLIGHT_STATE");
        hf.addAction("com.microntek.HEADLIGHT");
        hf.addAction("com.android.settings.HEADLIGHT");
        hf.addAction("com.headlight.ACTION_STATE");
        try { registerReceiver(headlightReceiver, hf); } catch (Exception ignored) {}

        // Start trip tracking early (safe without location permission)
        try { GeoTracker.get(this).start(); } catch (Exception ignored) {}

        boolean fromBoot = getIntent() != null && getIntent().getBooleanExtra(EXTRA_FROM_BOOT, false);
        if (!prefs.isOnboarded()) {
            open("onboarding");
        } else {
            open("home");
            if (prefs.welcomeEnabled() && !isGoodbyeIntent(getIntent())) {
                showWelcome(false);
            }
        }
    }

    /**
     * Let Meeru draw edge-to-edge into the display cutout (punch-hole / notch) area on phones
     * such as Pixel 5, so the full screen is used instead of leaving a black strip around the camera.
     */
    private void applyDisplayCutoutMode() {
        try {
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            if (Build.VERSION.SDK_INT >= 30) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            } else if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) {}
    }

    private boolean isGoodbyeIntent(Intent i) {
        if (i == null) return false;
        String a = i.getAction();
        return ACTION_GOODBYE.equals(a) || "android.intent.action.ACTION_SHUTDOWN".equals(a)
                || "android.intent.action.QUICKBOOT_POWEROFF".equals(a);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (!prefs.isOnboarded()) return;
        if (isGoodbyeIntent(intent)) {
            showGoodbye(false);
            return;
        }
        // Returning home from another app / recents: reset to home screen
        if (intent != null && (Intent.ACTION_MAIN.equals(intent.getAction()) || "android.intent.action.SHOW_MAIN".equals(intent.getAction()))) {
            if (overlayView != null && "goodbye".equals(overlayKind)) return;
            if (overlayView != null && "welcome".equals(overlayKind)) return;
            if (!"home".equals(currentKey)) open("home");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        Ui.edgeToEdgeFullscreen(this);
        handler.removeCallbacks(dayNightTick);
        handler.postDelayed(dayNightTick, 60000);
        if (current != null) {
            try { current.onResume(); } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        handler.removeCallbacks(dayNightTick);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (current != null) current.onDestroy();
        try { unregisterReceiver(headlightReceiver); } catch (Exception ignored) {}
        AudioRitual.stopAll();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) Ui.edgeToEdgeFullscreen(this);
    }

    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        Ui.init(this);
        if (prefs != null) {
            theme = Theme.of(prefs.theme(), prefs.isNightActive(headlightState));
            if (current != null && overlayView == null) rebuild();
        }
    }

    // ---------------------- Navigation ----------------------

    public void open(String key) {
        if (current != null) current.onDestroy();
        current = null;
        Screen s;
        switch (key == null ? "home" : key) {
            case "onboarding": s = new OnboardingScreen(this); break;
            case "garage": s = new GarageScreen(this); break;
            case "diag": s = new DiagnosticsScreen(this); break;
            case "visualizer": s = new VisualizerScreen(this); break;
            case "sport": s = new SportScreen(this); break;
            case "settings": {
                SettingsScreen ss = new SettingsScreen(this);
                String initial = pendingSettingsSub;
                pendingSettingsSub = null;
                if (initial != null) ss.setInitialSub(initial);
                s = ss;
                break;
            }
            case "home":
            default: key = "home"; s = new HomeScreen(this); break;
        }
        currentKey = key;
        current = s;
        if (overlayView != null) {
            root.removeView(overlayView);
            overlayView = null;
            overlayKind = "";
        }
        View v;
        try {
            v = s.build();
        } catch (Exception e) {
            v = new View(this);
        }
        root.removeAllViews();
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    /** Open Settings directly on one of its sub-pages (e.g. "appearance" from the Look button). */
    public void openSettings(String subKey) {
        pendingSettingsSub = subKey;
        open("settings");
    }

    public void goHome() { open("home"); }

    /** Rebuild the current screen (keeps overlay untouched). */
    public void rebuild() {
        if (current == null) return;
        String key = currentKey;
        Screen old = current;
        old.onDestroy();
        // preserve current overlay so rebuilds don't cancel it
        View keepOverlay = overlayView;
        String keepKind = overlayKind;
        if (keepOverlay != null) { root.removeView(keepOverlay); overlayView = null; overlayKind = ""; }
        current = null;
        open(key);
        if (keepOverlay != null) {
            overlayView = keepOverlay;
            overlayKind = keepKind;
            root.addView(keepOverlay, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
    }

    /** Recompute theme from prefs (and day/night logic), then rebuild screen. */
    public void applyTheme(boolean rebuildNow) {
        Theme t = Theme.of(prefs.theme(), prefs.isNightActive(headlightState));
        boolean changed = t.night != theme.night || t.index != theme.index;
        theme = t;
        if (rebuildNow && changed && current != null) rebuild();
    }

    public void forceRebuild() {
        theme = Theme.of(prefs.theme(), prefs.isNightActive(headlightState));
        rebuild();
    }

    public void toast(String msg) {
        try { Toast.makeText(this, msg, Toast.LENGTH_SHORT).show(); } catch (Exception ignored) {}
    }

    private static final String PERM_BT_CONNECT = "android.permission.BLUETOOTH_CONNECT";

    public boolean hasPerm(String perm) {
        // BLUETOOTH_CONNECT only exists on Android 12+; older head units grant BT at install time.
        if (PERM_BT_CONNECT.equals(perm) && Build.VERSION.SDK_INT < 31) return true;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    public void requestPerms(Runnable after, String... perms) {
        List<String> missing = new ArrayList<>();
        for (String p : perms) {
            if (PERM_BT_CONNECT.equals(p) && Build.VERSION.SDK_INT < 31) continue;
            try { if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p); } catch (Exception ignored) {}
        }
        if (missing.isEmpty()) {
            if (after != null) after.run();
            return;
        }
        pendingPermAction = after;
        try {
            requestPermissions(missing.toArray(new String[0]), REQ_PERMS);
        } catch (Exception e) {
            pendingPermAction = null;
            if (after != null) after.run();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_PERMS) {
            Runnable r = pendingPermAction;
            pendingPermAction = null;
            if (r != null) r.run();
            if (current != null) current.onPermissionsResult();
        }
    }

    public void pickImage(int requestCode) {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(Intent.createChooser(i, "Choose car photo"), requestCode);
        } catch (Exception e) {
            toast("No gallery app found");
        }
    }

    public void pickAudio(int requestCode) {
        try {
            Intent i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("audio/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(Intent.createChooser(i, "Choose greeting audio"), requestCode);
        } catch (Exception e) {
            toast("No audio picker found");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (current != null) current.onActivityResult(requestCode, resultCode, data);
    }

    // ---------------------- Overlays ----------------------

    private void putOverlay(String kind, View v) {
        removeOverlay();
        overlayKind = kind;
        overlayView = v;
        root.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    public void removeOverlay() {
        if (overlayView != null) {
            root.removeView(overlayView);
            overlayView = null;
        }
        overlayKind = "";
    }

    public boolean hasOverlay() { return overlayView != null; }
    public String overlayKind() { return overlayKind; }

    public void showWelcome(boolean force) {
        if (!prefs.isOnboarded()) return;
        putOverlay("welcome", WelcomeOverlay.create(this, new WelcomeOverlay.Listener() {
            @Override public void onFinished() {
                removeOverlay();
            }
        }, force));
    }

    public void showGoodbye(boolean manual) {
        putOverlay("goodbye", GoodbyeOverlay.create(this, new GoodbyeOverlay.Listener() {
            @Override public void onFinished(boolean shutdown) {
                removeOverlay();
                if (shutdown) {
                    try { finishAndRemoveTask(); } catch (Exception e) { finish(); }
                }
            }
        }, manual));
    }

    /** Minimal clock + selected city temperature screen (power-button long-press). */
    public void showClock() {
        if (overlayView != null) removeOverlay();
        putOverlay("clock", ClockOverlay.create(this, this::removeOverlay));
    }

    /** Crop a freshly picked photo to the studio frame's aspect ratio before saving it as the car photo. */
    public void showCrop(String uriStr) {
        if (overlayView != null) removeOverlay();
        putOverlay("crop", CropOverlay.create(this, uriStr, new CropOverlay.Listener() {
            @Override public void onCropped(Bitmap cropped) {
                boolean ok = com.carlauncher.home.core.CarBitmaps.applyCroppedPhoto(MainActivity.this, prefs, cropped);
                if (ok) prefs.clearLightSpots(); // a new photo needs fresh light-spot placement
                removeOverlay();
                try { if (cropped != null && !cropped.isRecycled()) cropped.recycle(); } catch (Exception ignored) {}
                if (!ok) { toast("Could not save that photo"); return; }
                toast("Photo cropped and added to your garage");
                if ("garage".equals(currentKey) && current != null) rebuild();
                else if ("home".equals(currentKey) && current != null) rebuild();
            }
            @Override public void onCancelled() {
                removeOverlay();
            }
        }));
    }

    /** Place up to 2 white headlight + 2 red taillight glow spots on the custom car photo. */
    public void showLightSpots() {
        if (overlayView != null) removeOverlay();
        putOverlay("lightspots", com.carlauncher.home.screens.LightSpotOverlay.create(this,
                new com.carlauncher.home.screens.LightSpotOverlay.Listener() {
                    @Override public void onSaved(java.util.List<com.carlauncher.home.core.LightSpots.Spot> spots) {
                        prefs.setLightSpots(spots);
                        removeOverlay();
                        toast("Car light spots saved");
                        if ("garage".equals(currentKey) && current != null) rebuild();
                        else if ("home".equals(currentKey) && current != null) rebuild();
                    }
                    @Override public void onCancelled() {
                        removeOverlay();
                    }
                }));
    }

    public void showTransfer() {
        putOverlay("transfer", TransferOverlay.create(this, new TransferOverlay.Listener() {
            @Override public void onPhotoReceived(Bitmap bmp) {
                // TransferOverlay immediately opens the cropper; keep that overlay in place.
                if ("garage".equals(currentKey) && current != null) rebuild();
            }
            @Override public void onClosed() {
                removeOverlay();
                if ("garage".equals(currentKey) && current != null) rebuild();
            }
        }));
    }

    // ---------------------- Input ----------------------

    @Override
    public void onBackPressed() {
        if (overlayView != null) {
            if ("transfer".equals(overlayKind)) { removeOverlay(); return; }
            if ("welcome".equals(overlayKind)) { removeOverlay(); return; }
            if ("clock".equals(overlayKind)) { removeOverlay(); return; }
            if ("crop".equals(overlayKind)) { removeOverlay(); return; }
            if ("lightspots".equals(overlayKind)) { removeOverlay(); return; }
            if ("goodbye".equals(overlayKind)) { return; } // wait for countdown
        }
        if (current != null && current.onBack()) return;
        if (!"home".equals(currentKey) && !"onboarding".equals(currentKey)) {
            goHome();
        }
        // On home: swallow back so the head unit stays on Meeru
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // Swallow volume/mute only if needed; let media keys pass through
        return super.onKeyDown(keyCode, event);
    }

    /** Parse a headlight state broadcast, or -1 when unknown. */
    public static int parseHeadlight(Intent i) {
        if (i == null) return -1;
        Bundle b = i.getExtras();
        if (b == null) return -1;
        for (String key : new String[]{"state", "headlight", "headlights", "on", "status", "value", "light"}) {
            if (!b.containsKey(key)) continue;
            Object o = b.get(key);
            if (o instanceof Boolean) return ((Boolean) o) ? 1 : 0;
            if (o instanceof Number) return ((Number) o).intValue() != 0 ? 1 : 0;
            if (o instanceof String) {
                String s = ((String) o).trim().toLowerCase();
                if (s.equals("1") || s.equals("true") || s.equals("on") || s.equals("open") || s.equals("high") || s.equals("low")) return 1;
                if (s.equals("0") || s.equals("false") || s.equals("off") || s.equals("close")) return 0;
            }
        }
        return -1;
    }
}
