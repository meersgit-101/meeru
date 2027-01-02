package com.carlauncher.home.screens;

import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.core.CarBitmaps;
import com.carlauncher.home.core.Prefs;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.services.QrCode;
import com.carlauncher.home.services.TransferServer;

import java.io.File;

/**
 * Wireless phone-to-car photo transfer overlay: shows a QR (pure-Java encoder) and 6-digit pairing
 * code while a tiny local HTTP server receives a photo from the phone's browser.
 */
public class TransferOverlay {

    public interface Listener {
        void onPhotoReceived(Bitmap bmp);
        void onClosed();
    }

    public static View create(final MainActivity act, final Listener listener) {
        final Theme th = act.theme;
        final Prefs prefs = act.prefs;
        final String code = prefs.transferCode();
        final TransferServer[] serverRef = new TransferServer[1];

        FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(0xE605080D);
        root.setClickable(true);

        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(th.card, 24f, th.cardStroke, 1.2f));
        card.setPadding(Ui.u(22f), Ui.u(18f), Ui.u(22f), Ui.u(18f));
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(Ui.portrait ? ViewGroup.LayoutParams.MATCH_PARENT : Ui.u(560f), ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.gravity = Gravity.CENTER;
        if (Ui.portrait) { cardLp.leftMargin = Ui.u(16f); cardLp.rightMargin = Ui.u(16f); }
        root.addView(card, cardLp);

        // Header
        LinearLayout head = Ui.row(act);
        head.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        head.addView(Ui.icon(act, com.carlauncher.home.R.drawable.ic_qr, th.accent, 22f));
        head.addView(Ui.vSpace(act, 8f));
        TextView title = Ui.title(act, "Phone → Car transfer", 22f, th.text);
        head.addView(title);
        head.addView(Ui.spacer(act));
        ImageView close = Ui.icon(act, com.carlauncher.home.R.drawable.ic_close, th.textDim, 22f);
        close.setPadding(Ui.u(6f), Ui.u(6f), Ui.u(6f), Ui.u(6f));
        close.setOnClickListener(v -> {
            if (serverRef[0] != null) { try { serverRef[0].stop(); } catch (Exception ignored) {} }
            if (listener != null) listener.onClosed();
        });
        head.addView(close);
        card.addView(head);

        TextView hint = Ui.body(act, "Connect your phone to the same Wi-Fi hotspot, scan the QR (or open the address) and upload a photo of your car. You can crop it to the studio frame before it lands in your garage.", 13f, th.textDim);
        hint.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        hint.setPadding(0, Ui.u(6f), 0, Ui.u(8f));
        card.addView(hint);

        // QR
        final ImageView qr = new ImageView(act);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qr.setBackground(Ui.round(0xFFFFFFFF, 16f));
        int qrSize = Ui.u(Ui.portrait ? 190f : 196f);
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(qrSize, qrSize);
        qlp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(qr, qlp);

        // Pair code
        TextView codeLabel = Ui.medium(act, "PAIR CODE", 10.5f, th.textDim);
        codeLabel.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams cllp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cllp.gravity = Gravity.CENTER_HORIZONTAL; cllp.topMargin = Ui.u(8f);
        card.addView(codeLabel, cllp);
        final TextView codeView = Ui.title(act, code.substring(0, 3) + " " + code.substring(3), 30f, th.accentGlow);
        codeView.setLetterSpacing(0.22f);
        LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cvlp.gravity = Gravity.CENTER_HORIZONTAL;
        card.addView(codeView, cvlp);

        final TextView urlView = Ui.body(act, "", 12.5f, th.textDim);
        urlView.setGravity(Gravity.CENTER);
        urlView.setPadding(0, Ui.u(4f), 0, Ui.u(4f));
        urlView.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(urlView);

        final TextView status = Ui.medium(act, "Starting receiver…", 13f, th.warn);
        status.setGravity(Gravity.CENTER);
        status.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(status);

        // Placeholder QR with code until server gives URL
        setQr(qr, "MEERU:" + code, th);

        final boolean[] handled = {false};
        final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
        final com.carlauncher.home.services.VercelTransfer.Listener cloudListener =
                new com.carlauncher.home.services.VercelTransfer.Listener() {
            @Override public void onPhotoReceived(File imageFile) {
                ui.post(() -> deliverPhoto(imageFile, handled, serverRef, status, th, listener, act));
            }
            @Override public void onState(boolean active, String message) {
                ui.post(() -> {
                    if (active) {
                        urlView.setText(message);
                        setQr(qr, message, th);
                        status.setText("● Waiting for a photo from your phone (internet)…");
                        status.setTextColor(th.ok);
                    } else {
                        status.setText(message);
                        status.setTextColor(th.warn);
                    }
                });
            }
        };

        if (com.carlauncher.home.services.VercelTransfer.isConfigured(prefs)) {
            hint.setText("Scan the QR with any phone on the internet, pick a JPEG or PNG of your car, and send it. No shared Wi-Fi needed.");
            final com.carlauncher.home.services.VercelTransfer cloud =
                    new com.carlauncher.home.services.VercelTransfer(act, prefs, code, cloudListener);
            close.setOnClickListener(v -> {
                cloud.stop();
                if (listener != null) listener.onClosed();
            });
            setQr(qr, cloud.qrUrl(), th);
            cloud.start();
        } else {
            TransferServer server = new TransferServer(act, code, new TransferServer.Listener() {
                @Override public void onPhotoReceived(File imageFile) {
                    ui.post(() -> deliverPhoto(imageFile, handled, serverRef, status, th, listener, act));
                }

                @Override public void onServerState(boolean running, String message) {
                    ui.post(() -> {
                        if (running) {
                            urlView.setText(message);
                            setQr(qr, message, th);
                            status.setText("● Waiting for a photo from your phone…");
                            status.setTextColor(th.ok);
                        } else {
                            status.setText("Receiver unavailable: " + message + ". Use Gallery or USB import instead.");
                            status.setTextColor(th.warn);
                            urlView.setText("Make sure the head unit is on Wi-Fi, then reopen this screen.");
                        }
                    });
                }
            });
            serverRef[0] = server;
            server.start();
        }

        // Footer
        LinearLayout foot = Ui.row(act);
        foot.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        foot.setPadding(0, Ui.u(8f), 0, 0);
        foot.addView(Ui.spacer(act));
        TextView usb = Ui.medium(act, "No Wi-Fi? Import from USB / Gallery in Garage", 12f, th.accentGlow);
        foot.addView(usb);
        card.addView(foot);

        return root;
    }

    private static void deliverPhoto(File imageFile, boolean[] handled, TransferServer[] serverRef,
                                     TextView status, Theme th, Listener listener, MainActivity act) {
        if (handled[0]) return;
        handled[0] = true;
        Bitmap bmp = CarBitmaps.decodeFile(imageFile.getAbsolutePath(), 1400);
        if (bmp == null) {
            handled[0] = false;
            status.setText("Photo arrived but could not be read. Try another JPEG/PNG.");
            status.setTextColor(th.danger);
            return;
        }
        if (serverRef[0] != null) serverRef[0].stop();
        if (listener != null) listener.onPhotoReceived(bmp);
        // Let the owner crop the received photo to the studio frame before saving it.
        act.showCrop("file://" + imageFile.getAbsolutePath());
    }

    private static void setQr(ImageView iv, String text, Theme th) {
        Bitmap b = QrCode.toBitmap(text, Ui.u(360f), 0xFF0A0F16, 0xFFFFFFFF, 3);
        if (b != null) {
            int pad = Ui.u(8f);
            iv.setPadding(pad, pad, pad, pad);
            iv.setImageBitmap(b);
        }
    }
}
