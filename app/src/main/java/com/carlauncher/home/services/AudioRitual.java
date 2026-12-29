package com.carlauncher.home.services;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.audiofx.LoudnessEnhancer;
import android.media.MediaMetadataRetriever;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import com.carlauncher.home.R;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.RitualText;

import java.io.DataInputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Startup / shutdown audio rituals.
 * All playback uses USAGE_ASSISTANCE_SONIFICATION / CONTENT_TYPE_SONIFICATION and never requests
 * audio focus, so greetings and chimes mix over playing music without pausing it.
 */
public class AudioRitual {

    public static final int MAX_CUSTOM_AUDIO_MS = 20000;

    private static MediaPlayer currentPlayer;
    private static LoudnessEnhancer currentEnhancer;
    private static TextToSpeech tts;

    public static void stopAll() {
        try { if (currentPlayer != null) { currentPlayer.release(); } } catch (Exception ignored) {}
        currentPlayer = null;
        try { if (currentEnhancer != null) { currentEnhancer.release(); } } catch (Exception ignored) {}
        currentEnhancer = null;
        try { if (tts != null) { tts.stop(); tts.shutdown(); } } catch (Exception ignored) {}
        tts = null;
    }

    /** Play the welcome greeting according to prefs. Never pauses music. */
    public static void playWelcome(Context ctx, Runnable onDone) {
        Prefs p = Prefs.get(ctx);
        int mode = p.greetingMode();
        switch (mode) {
            case 1: // Spoken — welcome line with the custom owner name + airline
                speak(ctx, welcomeSpeechFor(p), onDone);
                break;
            case 2: // Custom audio
                if (!p.customAudioUri().isEmpty()) {
                    playUri(ctx, Uri.parse(p.customAudioUri()), MAX_CUSTOM_AUDIO_MS, onDone);
                } else {
                    playRaw(ctx, R.raw.welcome_chime, onDone);
                }
                break;
            case 3: // Silent
                if (onDone != null) onDone.run();
                break;
            default:
                playRaw(ctx, R.raw.welcome_chime, onDone);
                break;
        }
    }

    public static void playGoodbye(Context ctx, Runnable onDone) {
        Prefs p = Prefs.get(ctx);
        int mode = p.greetingMode();
        if (mode == 1) {
            speak(ctx, RitualText.goodbyeSpeech(p.ownerName()), onDone);
        } else if (mode == 3) {
            if (onDone != null) onDone.run();
        } else {
            playRaw(ctx, R.raw.goodbye_chime, onDone);
        }
    }

    /** Spoken welcome sentence used by TTS and by Settings previews. */
    public static String welcomeSpeechFor(Prefs p) {
        return RitualText.welcomeSpeech(p.airlineName(), p.ownerName());
    }

    public static void test(Context ctx, int mode) {
        if (mode == 1) { speak(ctx, welcomeSpeechFor(Prefs.get(ctx)), null); }
        else if (mode == 2) {
            Prefs p = Prefs.get(ctx);
            if (!p.customAudioUri().isEmpty()) playUri(ctx, Uri.parse(p.customAudioUri()), MAX_CUSTOM_AUDIO_MS, null);
            else playRaw(ctx, R.raw.welcome_chime, null);
        } else if (mode == 0) { playRaw(ctx, R.raw.welcome_chime, null); }
    }

    private static AudioAttributes attrs(int contentType) {
        return new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(contentType)
                .build();
    }

    public static void playRaw(Context ctx, int resId, Runnable onDone) {
        try {
            MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SONIFICATION));
            android.content.res.AssetFileDescriptor afd = ctx.getResources().openRawResourceFd(resId);
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setOnCompletionListener(p -> finish(p, onDone));
            mp.setOnErrorListener((p, what, extra) -> { finish(p, onDone); return true; });
            replacePlayer(mp);
            mp.prepare();
            mp.start();
        } catch (Exception e) {
            if (onDone != null) onDone.run();
        }
    }

    public static void playUri(Context ctx, Uri uri, int maxMs, Runnable onDone) {
        MediaPlayer mp = null;
        try {
            mp = new MediaPlayer();
            mp.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_MUSIC));
            mp.setDataSource(ctx, uri);
            replacePlayer(mp);
            mp.prepare();
            int dur = mp.getDuration();
            if (maxMs > 0 && dur > maxMs) mp.seekTo(Math.max(0, dur - maxMs)); // play last maxMs if longer
            applyLoudnessNormalization(ctx, mp, uri);
            mp.setOnCompletionListener(p -> finish(p, onDone));
            mp.setOnErrorListener((p, what, extra) -> { finish(p, onDone); return true; });
            mp.start();
        } catch (Exception e) {
            try { if (mp != null) mp.release(); } catch (Exception ignored) {}
            if (onDone != null) onDone.run();
        }
    }

    private static void replacePlayer(MediaPlayer mp) {
        try { if (currentPlayer != null) currentPlayer.release(); } catch (Exception ignored) {}
        try { if (currentEnhancer != null) currentEnhancer.release(); } catch (Exception ignored) {}
        currentEnhancer = null;
        currentPlayer = mp;
    }

    private static void finish(MediaPlayer p, Runnable onDone) {
        if (p == currentPlayer) { currentPlayer = null; }
        try { if (currentEnhancer != null) { currentEnhancer.release(); currentEnhancer = null; } } catch (Exception ignored) {}
        try { p.release(); } catch (Exception ignored) {}
        if (onDone != null) onDone.run();
    }

    /** Apply LoudnessEnhancer so quiet custom greetings still cut through cabin noise. */
    private static void applyLoudnessNormalization(Context ctx, MediaPlayer mp, Uri uri) {
        int gainMb = 350;
        try {
            if ("file".equals(uri.getScheme()) || uri.getScheme() == null) {
                Float rms = wavRms(ctx, uri);
                if (rms != null && rms > 0.001f) {
                    // Target RMS ~ 0.22 (approx -13 dBFS); cap boost to +8 dB
                    float target = 0.22f;
                    float ratio = target / rms;
                    if (ratio > 1f) gainMb = Math.round(Math.min(800f, 2000f * (float) Math.log10(ratio)));
                    else gainMb = 0;
                }
            }
        } catch (Throwable ignored) {}
        if (gainMb <= 0) return;
        try {
            LoudnessEnhancer le = new LoudnessEnhancer(mp.getAudioSessionId());
            le.setTargetGain(gainMb);
            le.setEnabled(true);
            currentEnhancer = le;
        } catch (Throwable ignored) {}
    }

    /** Quick RMS of a 16-bit PCM WAV stream (skips headers); returns null for non-WAV. */
    private static Float wavRms(Context ctx, Uri uri) {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            DataInputStream din = new DataInputStream(in);
            byte[] hdr = new byte[44];
            din.readFully(hdr);
            if (hdr[0] != 'R' || hdr[1] != 'I' || hdr[2] != 'F' || hdr[3] != 'F') return null;
            int bits = (hdr[34] & 0xFF) | ((hdr[35] & 0xFF) << 8);
            int channels = (hdr[22] & 0xFF) | ((hdr[23] & 0xFF) << 8);
            if (bits != 16 || channels < 1) return null;
            byte[] buf = new byte[16384];
            double sum = 0; long count = 0;
            int n;
            while ((n = din.read(buf)) > 0) {
                for (int i = 0; i + 1 < n; i += 2) {
                    short s = (short) ((buf[i] & 0xFF) | (buf[i + 1] << 8));
                    double v = s / 32768.0;
                    sum += v * v; count++;
                }
                if (count > 4_000_000) break;
            }
            return count > 0 ? (float) Math.sqrt(sum / count) : null;
        } catch (Throwable t) { return null; }
    }

    /** Returns duration in ms or -1 if unreadable. */
    public static long mediaDurationMs(Context ctx, Uri uri) {
        MediaMetadataRetriever r = new MediaMetadataRetriever();
        try {
            r.setDataSource(ctx, uri);
            String d = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? -1 : Long.parseLong(d);
        } catch (Throwable t) {
            return -1;
        } finally {
            try { r.release(); } catch (Exception ignored) {}
        }
    }

    public static void speak(Context ctx, String text, Runnable onDone) {
        try {
            if (tts != null) { try { tts.stop(); tts.shutdown(); } catch (Exception ignored) {} tts = null; }
            TextToSpeech engine = new TextToSpeech(ctx.getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS && tts != null) {
                    try {
                        tts.setLanguage(Locale.US);
                        if (android.os.Build.VERSION.SDK_INT >= 21) {
                            tts.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH));
                        }
                        tts.setOnUtteranceProgressListener(new android.speech.tts.UtteranceProgressListener() {
                            @Override public void onStart(String utteranceId) {}
                            @Override public void onDone(String utteranceId) { if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone); }
                            @Override public void onError(String utteranceId) { if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone); }
                        });
                        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "meeru_" + System.currentTimeMillis());
                    } catch (Exception e) {
                        if (onDone != null) onDone.run();
                    }
                } else if (onDone != null) {
                    onDone.run();
                }
            });
            tts = engine;
        } catch (Exception e) {
            if (onDone != null) onDone.run();
        }
    }
}
