package com.carlauncher.home.services;

import android.content.Context;
import android.net.wifi.WifiManager;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Enumeration;

/**
 * Tiny local Wi-Fi HTTP server for wireless phone-to-car photo transfer.
 * The head unit shows a QR code (http://<ip>:8765/?c=<code>) and a 6-digit pairing code.
 * The phone scans/opens the page in any browser, picks a photo, and uploads it directly to Meeru.
 */
public class TransferServer {
    public static final int PORT = 8765;

    public interface Listener {
        void onPhotoReceived(File imageFile);
        void onServerState(boolean running, String message);
    }

    private ServerSocket serverSocket;
    private volatile boolean running = false;
    private final Context ctx;
    private final String code;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Listener listener;
    private Thread acceptThread;

    public TransferServer(Context ctx, String code, Listener l) {
        this.ctx = ctx.getApplicationContext();
        this.code = code;
        this.listener = l;
    }

    public void start() {
        if (running) return;
        running = true;
        acceptThread = new Thread(() -> {
            try {
                serverSocket = new ServerSocket();
                serverSocket.setReuseAddress(true);
                serverSocket.bind(new InetSocketAddress(PORT));
                serverSocket.setSoTimeout(1000);
                main.post(() -> { if (listener != null) listener.onServerState(true, url()); });
                while (running) {
                    try {
                        Socket s = serverSocket.accept();
                        handle(s);
                    } catch (java.net.SocketTimeoutException ignored) {
                    } catch (Exception e) {
                        if (running) break;
                    }
                }
            } catch (Exception e) {
                running = false;
                final String msg = e.getMessage() == null ? "Port " + PORT + " unavailable" : e.getMessage();
                main.post(() -> { if (listener != null) listener.onServerState(false, msg); });
            }
        }, "meeru-transfer");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    public void stop() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        serverSocket = null;
    }

    public boolean isRunning() { return running; }

    public String url() {
        String ip = localIp(ctx);
        return ip == null ? null : "http://" + ip + ":" + PORT + "/?c=" + code;
    }

    private void handle(Socket s) {
        new Thread(() -> {
            try (Socket sock = s) {
                sock.setSoTimeout(15000);
                InputStream in = new BufferedInputStream(sock.getInputStream());
                OutputStream out = sock.getOutputStream();
                String requestLine = readLine(in);
                if (requestLine == null) return;
                String[] parts = requestLine.split(" ");
                if (parts.length < 2) return;
                String method = parts[0];
                String path = parts[1];
                int contentLength = 0;
                String contentType = "";
                String line;
                while ((line = readLine(in)) != null && !line.isEmpty()) {
                    int idx = line.indexOf(':');
                    if (idx > 0) {
                        String k = line.substring(0, idx).trim().toLowerCase();
                        String v = line.substring(idx + 1).trim();
                        if (k.equals("content-length")) {
                            try { contentLength = Integer.parseInt(v); } catch (Exception ignored) {}
                        } else if (k.equals("content-type")) contentType = v;
                    }
                }
                String queryCode = queryParam(path, "c");
                if ("GET".equals(method)) {
                    String html = page(queryCode != null && queryCode.equals(code));
                    respond(out, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
                } else if ("POST".equals(method) && path.startsWith("/upload")) {
                    if (queryCode == null || !queryCode.equals(code)) {
                        respond(out, 403, "text/plain; charset=utf-8", "Wrong pairing code".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    if (contentLength <= 0 || contentLength > 25 * 1024 * 1024) {
                        respond(out, 413, "text/plain; charset=utf-8", "Photo too large (max 25 MB)".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    byte[] body = readN(in, contentLength);
                    byte[] img = extractImage(body, contentType);
                    if (img == null || img.length < 512) {
                        respond(out, 400, "text/plain; charset=utf-8", "No photo found".getBytes(StandardCharsets.UTF_8));
                        return;
                    }
                    File f = new File(ctx.getFilesDir(), "custom_car_transfer.img");
                    try (FileOutputStream fo = new FileOutputStream(f)) { fo.write(img); }
                    respond(out, 200, "application/json; charset=utf-8",
                            ("{\"ok\":true,\"bytes\":" + img.length + "}").getBytes(StandardCharsets.UTF_8));
                    main.post(() -> { if (listener != null) listener.onPhotoReceived(f); });
                } else {
                    respond(out, 404, "text/plain; charset=utf-8", "Not found".getBytes(StandardCharsets.UTF_8));
                }
            } catch (Exception ignored) {}
        }, "meeru-transfer-conn").start();
    }

    private static String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0) {
            if (c == '\n') break;
            if (c != '\r') b.write(c);
            if (b.size() > 8192) break;
        }
        if (c < 0 && b.size() == 0) return null;
        return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private static byte[] readN(InputStream in, int n) throws Exception {
        byte[] buf = new byte[n];
        int off = 0;
        while (off < n) {
            int r = in.read(buf, off, n - off);
            if (r < 0) break;
            off += r;
        }
        if (off == n) return buf;
        byte[] out = new byte[off];
        System.arraycopy(buf, 0, out, 0, off);
        return out;
    }

    private static void respond(OutputStream out, int code, String type, byte[] body) throws Exception {
        String head = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : "ERR") + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + body.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.ISO_8859_1));
        out.write(body);
        out.flush();
    }

    private static String queryParam(String path, String key) {
        int q = path.indexOf('?');
        if (q < 0) return null;
        String[] pairs = path.substring(q + 1).split("&");
        for (String p : pairs) {
            int e = p.indexOf('=');
            if (e > 0 && p.substring(0, e).equals(key)) return p.substring(e + 1);
        }
        return null;
    }

    /** Locate JPEG or PNG bytes inside a multipart form body. */
    public static byte[] extractImage(byte[] body, String contentType) {
        if (body == null) return null;
        boolean preferPng = contentType != null && contentType.toLowerCase().contains("png");
        int jpg = indexOf(body, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, 0);
        int png = indexOf(body, new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 0);
        if (jpg < 0 && png < 0) return null;
        if (preferPng && png >= 0) return slicePng(body, png);
        if (jpg >= 0 && (png < 0 || jpg <= png)) {
            // JPEG ends at last FF D9 in body (safe: boundary follows)
            int end = lastIndexOf(body, new byte[]{(byte) 0xFF, (byte) 0xD9});
            if (end <= jpg) end = body.length;
            else end += 2;
            byte[] out = new byte[end - jpg];
            System.arraycopy(body, jpg, out, 0, out.length);
            return out;
        }
        if (png >= 0) return slicePng(body, png);
        return null;
    }

    private static byte[] slicePng(byte[] body, int start) {
        int end = indexOf(body, new byte[]{0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82}, start);
        if (end < 0) end = body.length; else end += 8;
        byte[] out = new byte[end - start];
        System.arraycopy(body, start, out, 0, out.length);
        return out;
    }

    public static int indexOf(byte[] data, byte[] pattern, int from) {
        outer:
        for (int i = Math.max(0, from); i <= data.length - pattern.length; i++) {
            for (int j = 0; j < pattern.length; j++) if (data[i + j] != pattern[j]) continue outer;
            return i;
        }
        return -1;
    }

    public static int lastIndexOf(byte[] data, byte[] pattern) {
        outer:
        for (int i = data.length - pattern.length; i >= 0; i--) {
            for (int j = 0; j < pattern.length; j++) if (data[i + j] != pattern[j]) continue outer;
            return i;
        }
        return -1;
    }

    public static String localIp(Context ctx) {
        try {
            WifiManager wm = (WifiManager) ctx.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm != null) {
                @SuppressWarnings("deprecation")
                int ip = wm.getConnectionInfo().getIpAddress();
                if (ip != 0) {
                    return String.format(java.util.Locale.US, "%d.%d.%d.%d",
                            ip & 0xff, (ip >> 8) & 0xff, (ip >> 16) & 0xff, (ip >> 24) & 0xff);
                }
            }
        } catch (Throwable ignored) {}
        try {
            Enumeration<NetworkInterface> ifs = NetworkInterface.getNetworkInterfaces();
            if (ifs != null) {
                for (NetworkInterface ni : Collections.list(ifs)) {
                    if (ni.isLoopback() || !ni.isUp()) continue;
                    for (InetAddress addr : Collections.list(ni.getInetAddresses())) {
                        if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                            return addr.getHostAddress();
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private String page(boolean codeOk) {
        String c = code;
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<title>Meeru — Send your car photo</title><style>"
                + "body{margin:0;background:#0b1017;color:#eef2f8;font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;display:flex;min-height:100vh;align-items:center;justify-content:center}"
                + ".card{width:min(92vw,420px);background:#121a26;border:1px solid #223146;border-radius:22px;padding:26px 22px;box-shadow:0 20px 60px rgba(0,0,0,.5)}"
                + ".brand{display:flex;align-items:center;gap:10px;font-weight:800;letter-spacing:.14em;color:#ff3b4e;font-size:14px}"
                + "h1{font-size:22px;margin:14px 0 6px}p{color:#9aa8bc;font-size:14px;line-height:1.45;margin:0 0 16px}"
                + ".code{display:inline-block;background:#1b2636;border:1px solid #2d3e57;border-radius:10px;padding:6px 12px;font:700 16px ui-monospace,monospace;letter-spacing:.18em;color:#ffd166;margin-bottom:16px}"
                + "label.drop{display:block;border:2px dashed #2d415c;border-radius:16px;padding:26px 14px;text-align:center;cursor:pointer;color:#b9c6d8}"
                + "label.drop b{color:#ff3b4e}input[type=file]{display:none}"
                + "img#pv{max-width:100%;max-height:220px;border-radius:14px;display:none;margin:14px auto 0}"
                + "button{width:100%;margin-top:16px;padding:14px;border:0;border-radius:14px;background:#ff3b4e;color:#fff;font-weight:700;font-size:16px;cursor:pointer}"
                + "button:disabled{opacity:.45}#msg{margin-top:14px;font-size:14px;text-align:center;color:#2ee68a;min-height:20px}"
                + "</style></head><body><div class='card'>"
                + "<div class='brand'>MEERU <span style='color:#9aa8bc;font-weight:500;letter-spacing:0'>· Phone Transfer</span></div>"
                + "<h1>Send a car photo to your head unit</h1>"
                + "<p>Keep this phone on the same Wi-Fi hotspot as the head unit, choose a photo of your car, then send it. Meeru will place it in your studio deck.</p>"
                + "<div class='code'>PAIR CODE " + c + "</div>"
                + (codeOk ? "" : "<p style='color:#ff8a75'>This link's pairing code does not match the one shown on the head unit.</p>")
                + "<form id='f' method='post' enctype='multipart/form-data' action='/upload?c=" + c + "'>"
                + "<label class='drop' for='ph'><b>Tap to choose photo</b><br>JPEG or PNG · up to 25 MB</label>"
                + "<input id='ph' name='photo' type='file' accept='image/jpeg,image/png' capture='environment'>"
                + "<img id='pv' alt='preview'>"
                + "<button id='send' type='submit' disabled>Send to Meeru</button></form>"
                + "<div id='msg'></div></div><script>"
                + "const ph=document.getElementById('ph'),pv=document.getElementById('pv'),send=document.getElementById('send'),msg=document.getElementById('msg');"
                + "ph.onchange=()=>{const f=ph.files[0];if(!f){send.disabled=true;return}send.disabled=false;const r=new FileReader();r.onload=e=>{pv.src=e.target.result;pv.style.display='block'};r.readAsDataURL(f)};"
                + "document.getElementById('f').onsubmit=async e=>{e.preventDefault();if(!ph.files[0])return;send.disabled=true;msg.style.color='#9aa8bc';msg.textContent='Uploading…';"
                + "const fd=new FormData();fd.append('photo',ph.files[0]);try{const res=await fetch('/upload?c=" + c + "',{method:'POST',body:fd});"
                + "if(res.ok){msg.style.color='#2ee68a';msg.textContent='Sent! Look at your head unit screen.';send.textContent='Sent ✓'}"
                + "else{msg.style.color='#ff8a75';msg.textContent=(await res.text())||'Upload failed';send.disabled=false}}catch(err){msg.style.color='#ff8a75';msg.textContent='Connection failed — stay on the same Wi-Fi';send.disabled=false}};"
                + "</script></body></html>";
    }
}
