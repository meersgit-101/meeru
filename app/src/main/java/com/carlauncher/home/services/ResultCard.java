package com.carlauncher.home.services;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;

import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Vehicle;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** Generates a shareable 1080x1080 PNG result card for Sport Mode runs. */
public class ResultCard {

    public static String formatTime(long ms) {
        if (ms <= 0) return "—";
        return String.format(Locale.US, "%.2f s", ms / 1000.0);
    }

    public static String formatTimeShort(long ms) {
        if (ms <= 0) return "—";
        return String.format(Locale.US, "%.2f", ms / 1000.0);
    }

    /** Render the card and store it under files/sharecards. Returns the File or null on failure. */
    public static File render(Context ctx, Theme theme, Vehicle car, String carName, int targetKmh,
                              long runMs, long bestMs, boolean isNewBest, float topSpeedKmh) {
        int S = 1080;
        Bitmap bmp = Bitmap.createBitmap(S, S, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bmp);
        int accent = theme != null ? theme.accent : 0xFFFF3B4E;
        int glow = theme != null ? theme.accentGlow : 0xFFFF7A88;
        int deep = theme != null ? theme.accentDeep : 0xFF2A0A0F;

        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        // Base gradient
        p.setShader(new LinearGradient(0, 0, S, S,
                new int[]{0xFF070A10, Theme.mix(0xFF0B1018, deep, 0.75f), 0xFF04060A},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, S, S, p);
        p.setShader(new RadialGradient(S * 0.5f, S * 0.40f, S * 0.62f,
                new int[]{Theme.withAlpha(accent, 96), Theme.withAlpha(accent, 26), 0x00000000},
                new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, S, S, p);
        p.setShader(null);

        // Speed lines (diagonal)
        p.setColor(Theme.withAlpha(glow, 18));
        for (int i = 0; i < 9; i++) {
            float y = 120 + i * 112;
            Path line = new Path();
            line.moveTo(-40, y + 200);
            line.lineTo(S + 40, y - 120);
            line.lineTo(S + 40, y - 104);
            line.lineTo(-40, y + 216);
            line.close();
            c.drawPath(line, p);
        }

        // Rim ring
        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3f);
        ring.setColor(Theme.withAlpha(accent, 150));
        c.drawCircle(S / 2f, S * 0.47f, 372f, ring);
        ring.setStrokeWidth(1.5f);
        ring.setColor(Theme.withAlpha(0xFFFFFFFF, 40));
        c.drawCircle(S / 2f, S * 0.47f, 396f, ring);
        ring.setColor(Theme.withAlpha(accent, 60));
        c.drawCircle(S / 2f, S * 0.47f, 420f, ring);

        // Header brand
        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setTextAlign(Paint.Align.LEFT);
        t.setColor(accent);
        t.setTextSize(34f);
        t.setLetterSpacing(0.22f);
        c.drawText("MEERU", 84, 118, t);
        t.setLetterSpacing(0.06f);
        t.setColor(Theme.withAlpha(0xFFFFFFFF, 170));
        t.setTextSize(28f);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        c.drawText("SPORT MODE · TIMED RUN", 246, 117, t);

        // Target pill
        t.setTextAlign(Paint.Align.RIGHT);
        t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        t.setColor(0xFFFFFFFF);
        t.setTextSize(34f);
        c.drawText("0–" + targetKmh + " km/h", S - 84, 118, t);

        // Center time
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        t.setTextSize(252f);
        t.setColor(0xFFFFFFFF);
        String secs = formatTime(runMs);
        if (secs.endsWith(" s")) secs = secs.substring(0, secs.length() - 2);
        c.drawText(secs, S / 2f, S * 0.47f + 72f, t);
        t.setTextSize(64f);
        t.setColor(glow);
        c.drawText("SECONDS", S / 2f, S * 0.47f + 156f, t);

        // Divider
        p.setColor(Theme.withAlpha(0xFFFFFFFF, 30));
        c.drawRect(84, 770, S - 84, 772, p);

        // Car name
        t.setTextAlign(Paint.Align.LEFT);
        t.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        t.setTextSize(70f);
        t.setColor(0xFFFFFFFF);
        String name = carName != null && !carName.isEmpty() ? carName : (car != null ? car.name : "My Car");
        if (name.length() > 22) name = name.substring(0, 21) + "…";
        c.drawText(name, 84, 858, t);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        t.setTextSize(32f);
        t.setColor(Theme.withAlpha(0xFFFFFFFF, 165));
        String sub = (car != null ? car.years + " · " + car.tagline : "Meeru studio garage");
        if (sub.length() > 46) sub = sub.substring(0, 45) + "…";
        c.drawText(sub, 84, 908, t);

        // Stats boxes
        drawStat(c, 84, 946, "BEST", bestMs > 0 ? formatTime(bestMs) : "—", accent, glow);
        drawStat(c, 284, 946, "TOP SPEED", topSpeedKmh > 0 ? Math.round(topSpeedKmh) + " km/h" : "—", accent, glow);
        drawStat(c, 520, 946, "DATE", new SimpleDateFormat("dd MMM yyyy", Locale.US).format(new Date()), accent, glow);

        if (isNewBest) {
            Paint np = new Paint(Paint.ANTI_ALIAS_FLAG);
            np.setColor(accent);
            c.drawRoundRect(S - 300, 946, S - 84, 1014, 34, 34, np);
            t.setTextAlign(Paint.Align.CENTER);
            t.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            t.setTextSize(30f);
            t.setColor(com.carlauncher.home.core.Ui.isDarkColor(accent) ? 0xFFFFFFFF : 0xFF101010);
            c.drawText("★ NEW BEST", S - 192, 990, t);
        }

        // Footer disclaimer
        t.setTextAlign(Paint.Align.CENTER);
        t.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        t.setTextSize(24f);
        t.setColor(Theme.withAlpha(0xFFFFFFFF, 120));
        c.drawText("Timed on a closed course / track. Never time on public roads.", S / 2f, 1054, t);

        // Save
        try {
            File dir = new File(ctx.getFilesDir(), "sharecards");
            if (!dir.exists()) dir.mkdirs();
            // Keep only the latest few cards
            File[] old = dir.listFiles();
            if (old != null && old.length > 8) {
                for (File f : old) {
                    if (System.currentTimeMillis() - f.lastModified() > 7L * 24 * 3600 * 1000) f.delete();
                }
            }
            File out = new File(dir, "meeru_0_" + targetKmh + "_" + System.currentTimeMillis() + ".png");
            try (FileOutputStream fo = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fo);
            }
            bmp.recycle();
            return out;
        } catch (Exception e) {
            bmp.recycle();
            return null;
        }
    }

    private static void drawStat(Canvas c, float x, float y, String label, String value, int accent, int glow) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        p.setTextAlign(Paint.Align.LEFT);
        p.setTextSize(22f);
        p.setLetterSpacing(0.12f);
        p.setColor(Theme.withAlpha(0xFFFFFFFF, 130));
        c.drawText(label, x, y, p);
        p.setLetterSpacing(0f);
        p.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        p.setTextSize(44f);
        p.setColor(0xFFFFFFFF);
        c.drawText(value, x, y + 50, p);
    }

    /** Build a share intent for the generated card using our ShareProvider. */
    public static Intent shareIntent(File card, String subject, String text) {
        Uri uri = Uri.parse("content://" + ShareProvider.AUTHORITY + "/" + card.getName());
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("image/png");
        i.putExtra(Intent.EXTRA_STREAM, uri);
        i.putExtra(Intent.EXTRA_SUBJECT, subject);
        i.putExtra(Intent.EXTRA_TEXT, text);
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return i;
    }
}
