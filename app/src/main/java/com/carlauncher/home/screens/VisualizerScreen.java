package com.carlauncher.home.screens;

import android.Manifest;
import android.content.Context;
import android.graphics.Typeface;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.media.audiofx.Visualizer;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.views.VisualizerView;

/**
 * Full-screen now-playing music visualizer over a reactive 3D wave field.
 * Reactivity comes from the system audio output (Visualizer API) or, optionally, the microphone.
 * Nothing is recorded, stored or uploaded — only band energy is computed on-device in real time.
 */
public class VisualizerScreen extends Screen {
    private static final int FFT_N = 1024;
    private static final int BANDS = 32;

    private VisualizerView viz;
    private TextView statusTv, sysTab, micTab, trackTitle, trackSub;
    private ImageView playIcon;
    private volatile boolean feeding = false;
    private Thread micThread;
    private Visualizer sysVis;
    private AudioRecord audioRecord;
    private boolean playing = true;
    private String mode = "idle"; // sys | mic | idle
    private final float[] prevBands = new float[BANDS];

    public VisualizerScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(0xFF030407);
        root.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        viz = new VisualizerView(act);
        viz.setTheme(th);
        root.addView(viz, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Top overlay ----
        LinearLayout top = Ui.row(act);
        top.setPadding(Ui.u(18f), Ui.u(12f), Ui.u(18f), Ui.u(8f));
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.gravity = Gravity.TOP;
        root.addView(top, tlp);

        LinearLayout back = Ui.row(act);
        back.setGravity(Gravity.CENTER);
        back.setBackground(Ui.ripple(Ui.roundStroke(0x55000000, 12f, 0x44FFFFFF, 1f), th.accentAlpha(80)));
        back.setPadding(Ui.u(9f), Ui.u(9f), Ui.u(9f), Ui.u(9f));
        back.addView(Ui.icon(act, R.drawable.ic_chevron_left, 0xFFFFFFFF, 20f));
        back.setOnClickListener(v -> act.goHome());
        top.addView(back);
        top.addView(Ui.vSpace(act, 10f));
        LinearLayout tcol = Ui.col(act);
        TextView title = Ui.title(act, "Visualizer", 22f, 0xFFFFFFFF);
        tcol.addView(title);
        statusTv = Ui.body(act, "Starting audio reactivity…", 11.5f, 0xFFB8C4D6);
        tcol.addView(statusTv);
        top.addView(tcol);
        top.addView(Ui.spacer(act));

        // Audio source selector: System audio | Microphone (explicit choice)
        LinearLayout seg = Ui.row(act);
        seg.setBackground(Ui.roundStroke(0x77000000, 999f, 0x44FFFFFF, 1f));
        seg.setPadding(Ui.u(3f), Ui.u(3f), Ui.u(3f), Ui.u(3f));
        sysTab = Ui.medium(act, "SYSTEM AUDIO", 11.5f, 0xFFFFFFFF);
        sysTab.setLetterSpacing(0.08f);
        sysTab.setGravity(Gravity.CENTER);
        sysTab.setSingleLine(true);
        sysTab.setPadding(Ui.u(13f), Ui.u(8f), Ui.u(13f), Ui.u(8f));
        sysTab.setClickable(true);
        sysTab.setFocusable(true);
        sysTab.setOnClickListener(v -> chooseSource(false));
        seg.addView(sysTab);
        micTab = Ui.medium(act, "MIC", 11.5f, 0xFFFFFFFF);
        micTab.setLetterSpacing(0.08f);
        micTab.setGravity(Gravity.CENTER);
        micTab.setSingleLine(true);
        micTab.setPadding(Ui.u(14f), Ui.u(8f), Ui.u(14f), Ui.u(8f));
        micTab.setClickable(true);
        micTab.setFocusable(true);
        micTab.setOnClickListener(v -> chooseSource(true));
        seg.addView(micTab);
        top.addView(seg);
        refreshSourceTabs();

        // ---- Bottom now-playing overlay ----
        LinearLayout bottom = Ui.col(act);
        bottom.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0x00000000, 0xCC000000, 0xF2000000}));
        bottom.setPadding(Ui.u(20f), Ui.u(22f), Ui.u(20f), Ui.u(14f));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.BOTTOM;
        root.addView(bottom, blp);

        LinearLayout panel = Ui.row(act);
        panel.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.setGravity(Gravity.CENTER_VERTICAL);

        // Album art placeholder tile
        FrameLayout art = new FrameLayout(act);
        art.setBackground(Ui.gradientStroke(Theme.mix(0xFF1A2433, th.accentDeep, 0.8f), 0xFF0A0F17, 16f, Theme.withAlpha(th.accent, 120), 1.2f));
        ImageView artIcon = new ImageView(act);
        artIcon.setImageResource(R.drawable.ic_music);
        artIcon.setColorFilter(th.accentGlow);
        FrameLayout.LayoutParams ailp = new FrameLayout.LayoutParams(Ui.u(28f), Ui.u(28f));
        ailp.gravity = Gravity.CENTER;
        art.addView(artIcon, ailp);
        int artSize = Ui.u(64f);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(artSize, artSize);
        alp.rightMargin = Ui.u(14f);
        panel.addView(art, alp);

        LinearLayout trackCol = Ui.col(act);
        trackTitle = Ui.title(act, "Now playing", 20f, 0xFFFFFFFF);
        trackTitle.setSingleLine(true);
        trackCol.addView(trackTitle);
        trackSub = Ui.body(act, "Music on this head unit · Meeru listens to energy, never records or uploads", 12f, 0xFFB8C4D6);
        trackSub.setSingleLine(true);
        trackSub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        trackCol.addView(trackSub);
        panel.addView(trackCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Media controls
        LinearLayout controls = Ui.row(act);
        controls.setGravity(Gravity.CENTER);
        controls.addView(mediaBtn(R.drawable.ic_prev, () -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS)));
        controls.addView(Ui.vSpace(act, 8f));
        LinearLayout playBtn = Ui.row(act);
        playBtn.setGravity(Gravity.CENTER);
        playBtn.setBackground(Ui.ripple(Ui.round(th.accent, 999f), 0x55FFFFFF));
        playBtn.setPadding(Ui.u(13f), Ui.u(13f), Ui.u(13f), Ui.u(13f));
        playIcon = Ui.icon(act, R.drawable.ic_pause, Ui.contrastText(th.accent), 22f);
        playBtn.addView(playIcon);
        playBtn.setOnClickListener(v -> {
            playing = !playing;
            sendMediaKey(playing ? KeyEvent.KEYCODE_MEDIA_PLAY : KeyEvent.KEYCODE_MEDIA_PAUSE);
            playIcon.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        });
        controls.addView(playBtn);
        controls.addView(Ui.vSpace(act, 8f));
        controls.addView(mediaBtn(R.drawable.ic_next, () -> sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT)));
        panel.addView(controls);
        bottom.addView(panel);

        handler.postDelayed(this::routeAudio, 350);
        startTicker();
        return root;
    }

    private LinearLayout mediaBtn(int icon, Runnable r) {
        LinearLayout b = Ui.row(act);
        b.setGravity(Gravity.CENTER);
        b.setBackground(Ui.ripple(Ui.roundStroke(0x33FFFFFF, 999f, 0x44FFFFFF, 1f), 0x40FFFFFF));
        b.setPadding(Ui.u(11f), Ui.u(11f), Ui.u(11f), Ui.u(11f));
        b.addView(Ui.icon(act, icon, 0xFFFFFFFF, 20f));
        b.setOnClickListener(v -> r.run());
        return b;
    }

    private void sendMediaKey(int keyCode) {
        try {
            AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        } catch (Exception ignored) {}
    }

    // ---------------------- Audio reactivity ----------------------

    /** Explicit source choice: System audio (output mix) or Microphone (ambient). */
    private void chooseSource(boolean mic) {
        if (mic) {
            if (!act.hasPerm(Manifest.permission.RECORD_AUDIO)) {
                act.requestPerms(() -> {
                    if (act.hasPerm(Manifest.permission.RECORD_AUDIO)) {
                        prefs.setVisualizerMic(true);
                        refreshSourceTabs();
                        routeAudio();
                    } else {
                        act.toast("Microphone permission is needed for mic reactivity");
                    }
                }, Manifest.permission.RECORD_AUDIO);
                return;
            }
            prefs.setVisualizerMic(true);
            refreshSourceTabs();
            routeAudio();
            return;
        }
        prefs.setVisualizerMic(false);
        refreshSourceTabs();
        routeAudio();
    }

    private void refreshSourceTabs() {
        if (sysTab == null || micTab == null) return;
        boolean mic = prefs.visualizerMic();
        styleTab(sysTab, !mic);
        styleTab(micTab, mic);
    }

    private void styleTab(TextView tab, boolean selected) {
        tab.setTextColor(selected ? Ui.contrastText(th.accent) : 0xFFB8C4D6);
        tab.setTypeface(selected ? Ui.TF_BOLD : Ui.TF_MED);
        tab.setBackground(selected ? Ui.round(th.accent, 999f) : Ui.round(0x00000000, 999f));
    }

    private void routeAudio() {
        stopFeed();
        // Honor the explicit choice: Microphone starts the mic feed directly; System audio tries
        // the output mix first and never silently switches to the mic without the user asking.
        if (prefs.visualizerMic()) {
            if (act.hasPerm(Manifest.permission.RECORD_AUDIO)) startMicFeed();
            else setMode("idle");
            return;
        }
        if (startSystemFeed()) return;
        setMode("idle");
    }

    private void setMode(String m) {
        if (destroyed) return;
        mode = m;
        if ("sys".equals(m)) {
            viz.setLive(true);
            statusTv.setText("Source: system audio output · nothing recorded");
        } else if ("mic".equals(m)) {
            viz.setLive(true);
            statusTv.setText("Source: microphone · energy only, nothing recorded");
        } else {
            viz.setLive(false);
            viz.setSpectrum(null);
            if (prefs.visualizerMic()) {
                statusTv.setText("Microphone unavailable — check the microphone permission");
            } else {
                statusTv.setText("System audio capture isn't available on this head unit — switch to MIC above or start music");
            }
        }
        refreshSourceTabs();
    }

    @Override public void onPermissionsResult() {
        if (prefs.visualizerMic() && act.hasPerm(Manifest.permission.RECORD_AUDIO)) routeAudio();
    }

    private boolean startSystemFeed() {
        try {
            Visualizer v = new Visualizer(0);
            int[] range = Visualizer.getCaptureSizeRange();
            int size = Math.min(FFT_N, range[1]);
            size = Math.max(size, range[0]);
            // Use largest power of two ≤ 1024 supported
            int p2 = 1;
            while (p2 * 2 <= size) p2 *= 2;
            size = Math.max(range[0], p2);
            if (v.setCaptureSize(size) != Visualizer.SUCCESS) { v.release(); return false; }
            int rate = Math.min(Visualizer.getMaxCaptureRate(), 20000);
            final int fftSize = size;
            if (v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer visualizer, byte[] waveform, int samplingRate) {
                    feedWave(waveform, fftSize, samplingRate > 0 ? samplingRate : 44100);
                }
                @Override public void onFftDataCapture(Visualizer visualizer, byte[] fft, int samplingRate) {}
            }, rate, true, false) != Visualizer.SUCCESS) { v.release(); return false; }
            if (v.setEnabled(true) != Visualizer.SUCCESS) { v.release(); return false; }
            sysVis = v;
            setMode("sys");
            return true;
        } catch (Throwable t) {
            try { if (sysVis != null) sysVis.release(); } catch (Throwable ignored) {}
            sysVis = null;
            return false;
        }
    }

    private void startMicFeed() {
        try {
            final int sampleRate = 22050;
            int minBuf = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (minBuf <= 0) minBuf = FFT_N * 4;
            AudioRecord rec = new AudioRecord(MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(minBuf, FFT_N * 4));
            if (rec.getState() != AudioRecord.STATE_INITIALIZED) {
                rec.release();
                setMode("idle");
                return;
            }
            audioRecord = rec;
            feeding = true;
            rec.startRecording();
            setMode("mic");
            micThread = new Thread(() -> {
                short[] buf = new short[FFT_N];
                float[] wave = new float[FFT_N];
                while (feeding && !destroyed) {
                    int n = 0;
                    try { n = rec.read(buf, 0, FFT_N); } catch (Throwable t) { break; }
                    if (n < FFT_N) continue;
                    double sum = 0;
                    for (int i = 0; i < FFT_N; i++) { wave[i] = buf[i] / 32768f; sum += wave[i] * wave[i]; }
                    float rms = (float) Math.sqrt(sum / FFT_N);
                    if (rms < 0.0008f) { // near silence — let waves settle
                        viz.setSpectrum(new float[BANDS]);
                        continue;
                    }
                    float[] bands = computeBands(wave, sampleRate);
                    viz.setSpectrum(bands);
                }
            }, "meeru-viz-mic");
            micThread.setDaemon(true);
            micThread.start();
        } catch (Throwable t) {
            setMode("idle");
        }
    }

    private void feedWave(byte[] waveform, int fftSize, int sampleRate) {
        if (waveform == null || waveform.length < 16) return;
        int n = Math.min(waveform.length, FFT_N);
        // find power of two
        int p2 = 1;
        while (p2 * 2 <= n) p2 *= 2;
        float[] wave = new float[p2];
        for (int i = 0; i < p2; i++) wave[i] = (waveform[i] - 128) / 128f;
        float[] bands = computeBands(wave, sampleRate);
        viz.setSpectrum(bands);
    }

    /** FFT → 32 log-spaced bands with gentle attack/release smoothing. */
    private float[] computeBands(float[] wave, int sampleRate) {
        int n = wave.length;
        float[] re = new float[n];
        float[] im = new float[n];
        // Hann window
        for (int i = 0; i < n; i++) {
            double w = 0.5 - 0.5 * Math.cos(2 * Math.PI * i / (n - 1));
            re[i] = (float) (wave[i] * w);
        }
        fft(re, im);
        float[] out = new float[BANDS];
        double minF = 45.0, maxF = Math.min(12000.0, sampleRate / 2.0 - 100.0);
        int half = n / 2;
        for (int b = 0; b < BANDS; b++) {
            double f0 = minF * Math.pow(maxF / minF, b / (double) BANDS);
            double f1 = minF * Math.pow(maxF / minF, (b + 1) / (double) BANDS);
            int k0 = Math.max(1, (int) Math.floor(f0 * n / sampleRate));
            int k1 = Math.max(k0 + 1, (int) Math.ceil(f1 * n / sampleRate));
            k1 = Math.min(half, k1);
            float peak = 0f;
            float sum = 0f;
            for (int k = k0; k < k1 && k < half; k++) {
                float mag = (float) Math.sqrt(re[k] * re[k] + im[k] * im[k]) / (n / 4f);
                sum += mag * mag;
                if (mag > peak) peak = mag;
            }
            float energy = (float) Math.sqrt(sum / Math.max(1, k1 - k0));
            float v = (float) (Math.log10(1 + energy * 26.0) / 1.45);
            // Tilt up higher bands slightly so hats/cymbals show
            v *= 1.0f + (b / (float) BANDS) * 0.55f;
            v = Math.max(0f, Math.min(1f, v));
            prevBands[b] = Math.max(v, prevBands[b] * 0.72f);
            out[b] = prevBands[b];
        }
        return out;
    }

    /** In-place iterative radix-2 FFT. */
    private static void fft(float[] re, float[] im) {
        int n = re.length;
        int j = 0;
        for (int i = 1; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) { float t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t; }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double ang = -2 * Math.PI / len;
            float wRe = (float) Math.cos(ang), wIm = (float) Math.sin(ang);
            for (int i = 0; i < n; i += len) {
                float curRe = 1f, curIm = 0f;
                for (int k = 0; k < len / 2; k++) {
                    int a = i + k, b = i + k + len / 2;
                    float xr = re[b] * curRe - im[b] * curIm;
                    float xi = re[b] * curIm + im[b] * curRe;
                    re[b] = re[a] - xr; im[b] = im[a] - xi;
                    re[a] += xr; im[a] += xi;
                    float nRe = curRe * wRe - curIm * wIm;
                    curIm = curRe * wIm + curIm * wRe;
                    curRe = nRe;
                }
            }
        }
    }

    private void stopFeed() {
        feeding = false;
        if (sysVis != null) {
            try { sysVis.setEnabled(false); } catch (Throwable ignored) {}
            try { sysVis.release(); } catch (Throwable ignored) {}
            sysVis = null;
        }
        if (audioRecord != null) {
            try { audioRecord.stop(); } catch (Throwable ignored) {}
            try { audioRecord.release(); } catch (Throwable ignored) {}
            audioRecord = null;
        }
        if (micThread != null) {
            try { micThread.join(400); } catch (Throwable ignored) {}
            micThread = null;
        }
    }

    @Override public void onDestroy() {
        super.onDestroy();
        stopFeed();
        if (viz != null) viz.setLive(false);
    }

    @Override public boolean onBack() {
        act.goHome();
        return true;
    }

    @Override protected void onTick() {
        if (trackTitle == null) return;
        if ("idle".equals(mode)) {
            trackTitle.setText("Visualizer · ambient");
        } else if ("mic".equals(mode)) {
            trackTitle.setText("Visualizer · live mic");
        } else {
            trackTitle.setText("Visualizer · live system audio");
        }
    }
}
