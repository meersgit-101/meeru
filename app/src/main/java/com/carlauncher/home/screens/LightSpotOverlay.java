package com.carlauncher.home.screens;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.LightSpots;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;

import java.util.ArrayList;
import java.util.List;

/**
 * Full-screen editor for placing up to 2 white headlight and 2 red taillight glow spots on the
 * custom car photo. Spots are stored as normalised coordinates so they scale with any preview size.
 */
public class LightSpotOverlay {
    public interface Listener {
        void onSaved(List<LightSpots.Spot> spots);
        void onCancelled();
    }

    public static View create(final MainActivity act, final Listener listener) {
        final Theme th = act.theme;
        Bitmap bmp = CarBitmaps.loadFromPrefs(act, act.prefs, 1400);
        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(0xF205070B);
        root.setClickable(true);

        if (bmp == null) {
            LinearLayout box = Ui.col(act);
            box.setGravity(Gravity.CENTER);
            box.setPadding(Ui.u(24f), Ui.u(24f), Ui.u(24f), Ui.u(24f));
            TextView msg = Ui.medium(act, "Add a custom car photo first, then place its night lights.", 16f, th.text);
            msg.setGravity(Gravity.CENTER);
            box.addView(msg);
            box.addView(Ui.hSpace(act, 0f));
            Quest quest = new Quest(act, th, listener);
            box.addView(quest.closeButton(), quest.lp());
            root.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            return root;
        }

        LinearLayout col = Ui.col(act);
        col.setPadding(Ui.u(18f), Ui.u(14f), Ui.u(18f), Ui.u(14f));
        root.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        TextView title = Ui.title(act, "Night lights", 22f, th.text);
        col.addView(title);
        final TextView hint = Ui.body(act, "Tap the photo to place up to 2 white headlights and 2 red taillights. Drag any spot to reposition it. They glow when night mode is on or screen brightness drops below 50%.", 12f, th.textDim);
        hint.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hint.setPadding(0, Ui.u(3f), 0, Ui.u(8f));
        col.addView(hint);

        final LightSpotEditorView editor = new LightSpotEditorView(act, bmp, th);
        editor.setSpots(act.prefs.lightSpots());
        col.addView(editor, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // ---- Mode row ----
        LinearLayout modeRow = Ui.row(act);
        modeRow.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final TextView whiteBtn = Ui.chip(act, "", false, th, 12.5f);
        final TextView redBtn = Ui.chip(act, "", false, th, 12.5f);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        wlp.rightMargin = Ui.u(8f);
        modeRow.addView(whiteBtn, wlp);
        modeRow.addView(redBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.u(8f);
        col.addView(modeRow, mlp);

        final Runnable refresh = new Runnable() {
            @Override public void run() {
                int wc = LightSpots.count(editor.getSpots(), LightSpots.WHITE);
                int rc = LightSpots.count(editor.getSpots(), LightSpots.RED);
                whiteBtn.setText("Headlights " + wc + "/" + LightSpots.MAX_PER_KIND);
                redBtn.setText("Taillights " + rc + "/" + LightSpots.MAX_PER_KIND);
                styleChip(whiteBtn, editor.getMode() == LightSpots.WHITE, th, 0xFF9FD8FF);
                styleChip(redBtn, editor.getMode() == LightSpots.RED, th, 0xFFFF6A6A);
            }
        };
        editor.setOnChanged(() -> {
            if (editor.getMode() == LightSpots.WHITE && LightSpots.count(editor.getSpots(), LightSpots.WHITE) >= LightSpots.MAX_PER_KIND
                    && LightSpots.count(editor.getSpots(), LightSpots.RED) < LightSpots.MAX_PER_KIND) {
                editor.setMode(LightSpots.RED);
            } else if (editor.getMode() == LightSpots.RED && LightSpots.count(editor.getSpots(), LightSpots.RED) >= LightSpots.MAX_PER_KIND
                    && LightSpots.count(editor.getSpots(), LightSpots.WHITE) < LightSpots.MAX_PER_KIND) {
                editor.setMode(LightSpots.WHITE);
            }
            refresh.run();
        });
        whiteBtn.setOnClickListener(v -> { editor.setMode(LightSpots.WHITE); refresh.run(); });
        redBtn.setOnClickListener(v -> { editor.setMode(LightSpots.RED); refresh.run(); });
        refresh.run();

        // ---- Action row ----
        LinearLayout actions = Ui.row(act);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        alp.topMargin = Ui.u(9f);
        col.addView(actions, alp);

        TextView clear = Ui.chip(act, "Clear all", false, th, 12f);
        clear.setOnClickListener(v -> {
            editor.setSpots(new ArrayList<>());
            refresh.run();
        });
        actions.addView(clear);
        actions.addView(Ui.spacer(act));
        LinearLayout cancel = actionButton(act, th, "Cancel", false, v -> listener.onCancelled());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.rightMargin = Ui.u(8f);
        actions.addView(cancel, clp);
        LinearLayout save = actionButton(act, th, "Save lights", true, v -> listener.onSaved(editor.getSpots()));
        actions.addView(save);

        return root;
    }

    private static void styleChip(TextView chip, boolean selected, Theme th, int accentColor) {
        chip.setTextColor(selected ? Ui.contrastText(accentColor) : th.text);
        chip.setTypeface(selected ? Ui.TF_BOLD : Ui.TF_MED);
        chip.setBackground(selected ? Ui.round(accentColor, 999f) : Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f));
    }

    private static LinearLayout actionButton(Context act, Theme th, String label, boolean primary, View.OnClickListener onClick) {
        LinearLayout b = Ui.row(act);
        b.setGravity(Gravity.CENTER);
        b.setClickable(true);
        b.setFocusable(true);
        int fill = primary ? th.accent : th.card2;
        int stroke = primary ? th.accent : th.cardStroke;
        int fg = primary ? Ui.contrastText(th.accent) : th.text;
        b.setBackground(Ui.ripple(Ui.roundStroke(fill, 13f, stroke, 1.2f), primary ? th.accentAlpha(70) : th.accentAlpha(60)));
        b.setPadding(Ui.u(15f), Ui.u(9f), Ui.u(15f), Ui.u(9f));
        TextView tv = Ui.medium(act, label, 13.5f, fg);
        tv.setSingleLine(true);
        b.addView(tv);
        b.setOnClickListener(onClick);
        return b;
    }

    /** Tiny holder so the empty-state branch can build a close button without duplicating layout code. */
    private static class Quest {
        final MainActivity act;
        final Theme th;
        final Listener listener;
        Quest(MainActivity act, Theme th, Listener listener) { this.act = act; this.th = th; this.listener = listener; }
        LinearLayout closeButton() {
            return actionButton(act, th, "Close", true, v -> listener.onCancelled());
        }
        LinearLayout.LayoutParams lp() {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.topMargin = Ui.u(12f);
            return p;
        }
    }

    /** Photo preview with draggable white/red light spots. */
    private static class LightSpotEditorView extends View {
        private final Bitmap bitmap;
        private final Theme th;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF frame = new RectF();
        private final Rect photoRect = new Rect();
        private final Path clip = new Path();
        private final List<LightSpots.Spot> spots = new ArrayList<>();
        private int mode = LightSpots.WHITE;
        private int dragging = -1;
        private Runnable onChanged;

        LightSpotEditorView(Context c, Bitmap bitmap, Theme th) {
            super(c);
            this.bitmap = bitmap;
            this.th = th;
            setLayerType(LAYER_TYPE_HARDWARE, null);
        }

        void setOnChanged(Runnable r) { this.onChanged = r; }
        int getMode() { return mode; }

        void setMode(int m) {
            mode = m == LightSpots.RED ? LightSpots.RED : LightSpots.WHITE;
            invalidate();
        }

        List<LightSpots.Spot> getSpots() { return LightSpots.copy(spots); }

        void setSpots(List<LightSpots.Spot> list) {
            spots.clear();
            spots.addAll(LightSpots.copy(list));
            dragging = -1;
            invalidate();
        }

        private float dp(float v) { return Ui.u(v); }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;

            float pad = dp(4f);
            float availW = w - pad * 2f, availH = h - pad * 2f;
            float aspect = 820f / 366f;
            float fw, fh;
            if (availW / aspect <= availH) { fw = availW; fh = fw / aspect; }
            else { fh = availH; fw = fh * aspect; }
            frame.set((w - fw) / 2f, (h - fh) / 2f, (w + fw) / 2f, (h + fh) / 2f);

            float rad = dp(14f);
            clip.reset();
            clip.addRoundRect(frame, rad, rad, Path.Direction.CW);

            // Frame background + photo
            canvas.save();
            canvas.clipPath(clip);
            paint.setColor(0xFF0B0F16);
            canvas.drawRect(frame, paint);
            if (bitmap != null && !bitmap.isRecycled()) {
                float bw = bitmap.getWidth(), bh = bitmap.getHeight();
                float bmpAspect = bw / bh;
                if (bmpAspect > aspect) {
                    int cropW = Math.round(bh * aspect);
                    int left = Math.max(0, Math.round((bw - cropW) / 2f));
                    photoRect.set(left, 0, Math.min((int) bw, left + cropW), Math.round(bh));
                } else {
                    int cropH = Math.round(bw / aspect);
                    int top = Math.max(0, Math.round((bh - cropH) / 2f));
                    photoRect.set(0, top, Math.round(bw), Math.min((int) bh, top + cropH));
                }
                // The saved custom photo is already cropped to 820:366, but centre-crop defensively.
                canvas.drawBitmap(bitmap, photoRect, frame, paint);
            }
            // Night mood so white/red glows read clearly
            paint.setColor(0x22000000);
            canvas.drawRect(frame, paint);
            // Draw spots
            for (int i = 0; i < spots.size(); i++) {
                LightSpots.Spot s = spots.get(i);
                drawSpot(canvas, s, i == dragging);
            }
            canvas.restore();

            // Frame edge
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp(1.2f));
            paint.setColor(Theme.withAlpha(th == null ? 0xFFFFFFFF : th.accent, 150));
            canvas.drawRoundRect(frame, rad, rad, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        private void drawSpot(Canvas canvas, LightSpots.Spot s, boolean selected) {
            float cx = frame.left + s.x * frame.width();
            float cy = frame.top + s.y * frame.height();
            float r = Math.max(dp(34f), frame.width() * 0.11f);
            boolean red = s.kind == LightSpots.RED;
            int core = red ? 0xFFFF3A3A : 0xFFFFFFFF;
            int mid = red ? 0xFFE02020 : 0xFFBFE2FF;
            // Wide soft outer bloom — Gaussian-like falloff, no hard edge
            float outerR = r * (red ? 1.6f : 2.0f);
            paint.setShader(new RadialGradient(cx, cy, outerR,
                    new int[]{Theme.withAlpha(mid, 115), Theme.withAlpha(mid, 48),
                            Theme.withAlpha(core, 12), 0x00000000},
                    new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, outerR, paint);
            // Smooth blurred inner glow — no solid disc
            paint.setShader(new RadialGradient(cx, cy, r,
                    new int[]{Theme.withAlpha(core, 215), Theme.withAlpha(mid, 140),
                            Theme.withAlpha(core, 42), 0x00000000},
                    new float[]{0f, 0.18f, 0.55f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawCircle(cx, cy, r, paint);
            paint.setShader(null);
            if (selected) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(1.6f));
                paint.setColor(0x88FFFFFF);
                canvas.drawCircle(cx, cy, r * 0.42f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }

        private boolean toNormalized(float px, float py, float[] out) {
            if (frame.width() <= 0 || frame.height() <= 0) return false;
            if (px < frame.left || px > frame.right || py < frame.top || py > frame.bottom) return false;
            out[0] = LightSpots.clamp01((px - frame.left) / frame.width());
            out[1] = LightSpots.clamp01((py - frame.top) / frame.height());
            return true;
        }

        private int findSpot(float px, float py) {
            if (frame.width() <= 0) return -1;
            float best = dp(26f);
            int idx = -1;
            for (int i = 0; i < spots.size(); i++) {
                LightSpots.Spot s = spots.get(i);
                float cx = frame.left + s.x * frame.width();
                float cy = frame.top + s.y * frame.height();
                float d = (float) Math.hypot(px - cx, py - cy);
                if (d < best) { best = d; idx = i; }
            }
            return idx;
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    float[] n = new float[2];
                    int hit = findSpot(x, y);
                    if (hit >= 0) {
                        dragging = hit;
                        // Drag an existing spot even if the finger started slightly off the photo edge.
                        invalidate();
                        return true;
                    }
                    if (!toNormalized(x, y, n)) return false;
                    if (LightSpots.count(spots, mode) >= LightSpots.MAX_PER_KIND) {
                        // Allow dragging existing spots anywhere on the photo even when this kind is full.
                        int any = findSpot(x, y);
                        if (any >= 0) { dragging = any; invalidate(); return true; }
                        performClick();
                        return true;
                    }
                    spots.add(new LightSpots.Spot(mode, n[0], n[1]));
                    dragging = spots.size() - 1;
                    if (onChanged != null) onChanged.run();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (dragging >= 0 && dragging < spots.size()) {
                        float nx = LightSpots.clamp01((x - frame.left) / Math.max(1f, frame.width()));
                        float ny = LightSpots.clamp01((y - frame.top) / Math.max(1f, frame.height()));
                        LightSpots.Spot s = spots.get(dragging);
                        s.x = nx;
                        s.y = ny;
                        if (onChanged != null) onChanged.run();
                        invalidate();
                        return true;
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (dragging >= 0) {
                        dragging = -1;
                        if (onChanged != null) onChanged.run();
                        invalidate();
                    }
                    return true;
                }
                default:
                    break;
            }
            return super.onTouchEvent(e);
        }

        @Override public boolean performClick() {
            super.performClick();
            return true;
        }
    }
}
