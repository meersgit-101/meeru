package com.carlauncher.home.screens;

import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.CropMath;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.views.CropView;

/**
 * Full-screen overlay that lets the user crop a freshly picked car photo to the studio frame's
 * aspect ratio (820:366) before it is saved as the custom car photo. Drag to pan, pinch or use the
 * − / Fit / + buttons to zoom. The crop always covers the frame, so the studio stage never shows bars.
 */
public class CropOverlay {
    public interface Listener {
        void onCropped(Bitmap cropped);
        void onCancelled();
    }

    public static View create(final MainActivity act, final String uriStr, final Listener listener) {
        final Theme th = act.theme;
        final Handler handler = new Handler(Looper.getMainLooper());
        final boolean[] done = {false};

        FrameLayout root = new FrameLayout(act);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF05070B, 0xFF030407});
        root.setBackground(bg);
        root.setClickable(true);

        Bitmap source = CarBitmaps.load(act, uriStr, 2048);
        if (source == null) {
            LinearLayout msg = Ui.col(act);
            msg.setGravity(Gravity.CENTER);
            TextView t = Ui.medium(act, "Could not read that image. Try a JPEG or PNG.", 14f, th.text);
            t.setGravity(Gravity.CENTER);
            msg.addView(t);
            root.addView(msg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            act.toast("Could not read that image. Try a JPEG or PNG.");
            handler.post(() -> { if (listener != null) listener.onCancelled(); });
            return root;
        }

        LinearLayout col = Ui.col(act);
        col.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // ---- Top bar ----
        LinearLayout top = Ui.row(act);
        top.setPadding(Ui.u(16f), Ui.u(12f), Ui.u(16f), Ui.u(8f));
        LinearLayout cancel = Ui.row(act);
        cancel.setGravity(Gravity.CENTER);
        cancel.setClickable(true);
        cancel.setFocusable(true);
        cancel.setBackground(Ui.ripple(Ui.roundStroke(th.card, 12f, th.cardStroke, 1f), th.accentAlpha(60)));
        cancel.setPadding(Ui.u(10f), Ui.u(9f), Ui.u(10f), Ui.u(9f));
        cancel.addView(Ui.icon(act, com.carlauncher.home.R.drawable.ic_close, th.text, 18f));
        cancel.setOnClickListener(v -> {
            if (done[0]) return;
            done[0] = true;
            if (listener != null) listener.onCancelled();
        });
        top.addView(cancel);
        top.addView(Ui.vSpace(act, 12f));
        LinearLayout tt = Ui.col(act);
        TextView title = Ui.title(act, "Crop car photo", 21f, th.text);
        tt.addView(title);
        TextView sub = Ui.body(act, "Frame matches the studio stage · " + CropMath.OUTPUT_WIDTH + "×" + CropMath.OUTPUT_HEIGHT, 11f, th.textDim);
        sub.setSingleLine(true);
        sub.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tt.addView(sub);
        top.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final CropView cropView = new CropView(act);
        cropView.setAccent(th.accent);
        cropView.setBitmap(source);

        LinearLayout use = Ui.row(act);
        use.setGravity(Gravity.CENTER);
        use.setClickable(true);
        use.setFocusable(true);
        use.setBackground(Ui.ripple(Ui.round(th.accent, 13f), 0x55FFFFFF));
        use.setPadding(Ui.u(15f), Ui.u(10f), Ui.u(15f), Ui.u(10f));
        use.addView(Ui.icon(act, com.carlauncher.home.R.drawable.ic_check, Ui.contrastText(th.accent), 17f));
        use.addView(Ui.vSpace(act, 7f));
        use.addView(Ui.medium(act, "USE PHOTO", 13f, Ui.contrastText(th.accent)));
        use.setOnClickListener(v -> {
            if (done[0]) return;
            Bitmap out = cropView.outputBitmap();
            if (out == null) {
                act.toast("Could not crop that image — try another photo");
                return;
            }
            done[0] = true;
            if (listener != null) listener.onCropped(out);
        });
        top.addView(use);
        col.addView(top);

        // ---- Crop canvas ----
        col.addView(cropView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Bottom hint + zoom controls ----
        LinearLayout bottom = Ui.row(act);
        bottom.setPadding(Ui.u(16f), Ui.u(8f), Ui.u(16f), Ui.u(12f));
        TextView hint = Ui.body(act, "Drag to move · pinch or use + / − to zoom", 11.5f, th.textDim);
        hint.setSingleLine(true);
        hint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        bottom.addView(hint, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bottom.addView(zoomBtn(act, "−", th, v -> cropView.zoomBy(1f / 1.25f)));
        bottom.addView(Ui.vSpace(act, 8f));
        bottom.addView(zoomBtn(act, "Fit", th, v -> cropView.reset()));
        bottom.addView(Ui.vSpace(act, 8f));
        bottom.addView(zoomBtn(act, "+", th, v -> cropView.zoomBy(1.25f)));
        col.addView(bottom);

        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(200).start();
        return root;
    }

    private static TextView zoomBtn(MainActivity act, String label, Theme th, View.OnClickListener l) {
        TextView tv = Ui.medium(act, label, 13f, th.text);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setBackground(Ui.ripple(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f), th.accentAlpha(60)));
        tv.setPadding(Ui.u(13f), Ui.u(8f), Ui.u(13f), Ui.u(8f));
        tv.setMinWidth(Ui.u(44f));
        tv.setClickable(true);
        tv.setFocusable(true);
        tv.setOnClickListener(l);
        return tv;
    }
}
