package com.carlauncher.home.obd;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * ELM327 OBD-II client for Bluetooth SPP and Wi-Fi TCP adapters.
 * Reads RPM, coolant, battery voltage, fuel level, speed, engine load, intake temp and throttle.
 * Reports null for unsupported PIDs (never fabricates values), can read and clear DTCs.
 */
public class ObdManager {
    public interface Listener {
        void onObdState(ObdData data, String status, boolean connected);
    }

    public interface DtcCallback {
        void onResult(List<String> codes, String error, boolean cleared);
    }

    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static ObdManager sInstance;
    private final Context ctx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();

    private final Object cmdLock = new Object();
    private final Thread mainThread = null; // placeholder
    private volatile boolean running = false;
    private volatile boolean connected = false;
    private volatile String status = "No OBD adapter configured";
    private volatile ObdData data = new ObdData();

    private BluetoothSocket btSocket;
    private Socket wifiSocket;
    private InputStream in;
    private OutputStream out;
    private Thread ioThread;
    private Thread pollThread;
    private volatile int cmdSeq = 0;

    private ObdManager(Context c) { this.ctx = c.getApplicationContext(); }

    public static synchronized ObdManager get(Context c) {
        if (sInstance == null) sInstance = new ObdManager(c);
        return sInstance;
    }

    public void addListener(Listener l) {
        if (l == null) return;
        if (!listeners.contains(l)) listeners.add(l);
        l.onObdState(data.copy(), status, connected);
    }

    public void removeListener(Listener l) { listeners.remove(l); }

    public ObdData latest() { return data.copy(); }
    public boolean isConnected() { return connected; }
    public String status() { return status; }

    public void connectBluetooth(String mac) {
        disconnect();
        if (mac == null || !BluetoothAdapter.checkBluetoothAddress(mac)) {
            setStatus("Invalid Bluetooth address", false, "Invalid Bluetooth address");
            return;
        }
        running = true;
        setStatus("Connecting to ELM327 (Bluetooth)…", false, "");
        ioThread = new Thread(() -> {
            try {
                @SuppressLint("MissingPermission")
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) throw new IOException("Bluetooth not supported on this unit");
                @SuppressLint("MissingPermission")
                BluetoothDevice dev = adapter.getRemoteDevice(mac);
                @SuppressLint("MissingPermission")
                BluetoothSocket sock = dev.createRfcommSocketToServiceRecord(SPP_UUID);
                btSocket = sock;
                try { adapter.cancelDiscovery(); } catch (Exception ignored) {}
                sock.connect();
                beginSession(sock.getInputStream(), sock.getOutputStream());
            } catch (Throwable t) {
                fail("Bluetooth connect failed: " + safeMsg(t));
            }
        }, "meeru-obd-bt");
        ioThread.start();
    }

    public void connectWifi(String host, int port) {
        disconnect();
        running = true;
        setStatus("Connecting to ELM327 at " + host + ":" + port + "…", false, "");
        ioThread = new Thread(() -> {
            try {
                Socket sock = new Socket();
                wifiSocket = sock;
                sock.connect(new InetSocketAddress(host, port), 5000);
                sock.setSoTimeout(3000);
                beginSession(sock.getInputStream(), sock.getOutputStream());
            } catch (Throwable t) {
                fail("Wi-Fi connect failed: " + safeMsg(t));
            }
        }, "meeru-obd-wifi");
        ioThread.start();
    }

    private void fail(String msg) {
        running = false;
        connected = false;
        closeQuietly();
        if (data.error != null && data.error.equals(msg)) return;
        setStatus(msg, false, msg);
    }

    private void beginSession(InputStream is, OutputStream os) throws IOException {
        in = is; out = os;
        // Basic ELM327 initialization
        sendRaw("ATZ", 1500);
        sendRaw("ATE0", 600);
        sendRaw("ATL0", 600);
        sendRaw("ATS0", 600);
        sendRaw("ATH0", 600);
        String adapter = sendRaw("ATI", 900).replace("\r", " ").replace("\n", " ").trim();
        String proto = sendRaw("ATDP", 900).replace("\r", " ").replace("\n", " ").trim();
        if (adapter.length() > 42) adapter = adapter.substring(0, 42);
        if (proto.length() > 42) proto = proto.substring(0, 42);
        if (adapter.toUpperCase().contains("ELM") || adapter.toUpperCase().contains("OBD") || adapter.length() > 0) {
            // good enough — ELM clones report varied banners
        } else {
            throw new IOException("No ELM327 response");
        }
        ObdData d = data.copy();
        d.adapterName = adapter.isEmpty() ? "ELM327" : adapter;
        d.protocol = proto;
        d.connected = true;
        d.error = "";
        data = d;
        connected = true;
        setStatus("Connected · " + d.adapterName, true, "");
        // Start polling loop
        pollThread = new Thread(this::pollLoop, "meeru-obd-poll");
        pollThread.start();
    }

    private void pollLoop() {
        final String[] pids = {"010C", "0105", "0142", "012F", "010D", "0104", "010F", "0111"};
        final String[] names = {"rpm", "coolant", "voltage", "fuel", "speed", "load", "intake", "throttle"};
        int fails[] = new int[names.length];
        boolean atrvFallback = false;
        int lastNotify = 0;
        while (running && connected) {
            boolean any = false;
            for (int i = 0; i < pids.length && running && connected; i++) {
                if (fails[i] >= 3) continue; // stop hammering unsupported PIDs
                String raw;
                try {
                    raw = sendRaw(pids[i], 1400);
                } catch (IOException e) {
                    if (running) fail("OBD connection lost: " + safeMsg(e));
                    return;
                }
                if (raw == null) raw = "";
                Float val = parsePid(pids[i], raw);
                if (val == null && pids[i].equals("0142") && !atrvFallback) {
                    atrvFallback = true;
                    try {
                        String r = sendRaw("ATRV", 900);
                        Float v = parseVoltageText(r);
                        if (v != null) val = v;
                    } catch (IOException ignored) {}
                }
                if (val == null) {
                    if (raw.toUpperCase().contains("NO DATA") || raw.toUpperCase().contains("UNABLE")
                            || raw.toUpperCase().contains("CAN ERROR") || raw.trim().equals("?")
                            || raw.trim().isEmpty()) {
                        fails[i]++;
                    }
                } else {
                    fails[i] = 0;
                    any = true;
                    applyValue(names[i], val);
                }
            }
            if (any || data.updatedAt == 0) {
                ObdData d = data.copy();
                d.updatedAt = System.currentTimeMillis();
                d.connected = true;
                data = d;
            }
            int now = (int) (SystemClock.uptimeMillis() / 1000);
            if (now != lastNotify) {
                lastNotify = now;
                notifyListeners("Connected · " + data.adapterName, true);
            }
            try { Thread.sleep(260); } catch (InterruptedException e) { return; }
        }
    }

    private void applyValue(String name, float v) {
        ObdData d = data.copy();
        switch (name) {
            case "rpm": d.rpm = v; break;
            case "coolant": d.coolant = v; break;
            case "voltage": d.voltage = v; break;
            case "fuel": d.fuel = v; break;
            case "speed": d.speed = v; break;
            case "load": d.load = v; break;
            case "intake": d.intakeTemp = v; break;
            case "throttle": d.throttle = v; break;
        }
        data = d;
    }

    public void disconnect() {
        running = false;
        boolean wasConnected = connected;
        connected = false;
        closeQuietly();
        Thread io = ioThread; ioThread = null;
        Thread poll = pollThread; pollThread = null;
        if (io != null && io != Thread.currentThread()) { try { io.interrupt(); } catch (Exception ignored) {} }
        if (poll != null && poll != Thread.currentThread()) { try { poll.interrupt(); } catch (Exception ignored) {} }
        ObdData d = data.copy();
        d.connected = false;
        data = d;
        if (wasConnected) setStatus("Disconnected", false, "");
    }

    private void closeQuietly() {
        try { if (in != null) in.close(); } catch (Exception ignored) {}
        try { if (out != null) out.close(); } catch (Exception ignored) {}
        try { if (btSocket != null) btSocket.close(); } catch (Exception ignored) {}
        try { if (wifiSocket != null) wifiSocket.close(); } catch (Exception ignored) {}
        in = null; out = null; btSocket = null; wifiSocket = null;
    }

    /** Send AT/OBD command and return response text up to the '>' prompt. */
    private String sendRaw(String cmd, int timeoutMs) throws IOException {
        synchronized (cmdLock) {
            OutputStream o = out;
            InputStream i = in;
            if (o == null || i == null) throw new IOException("Not connected");
            try {
                o.write((cmd + "\r").toString().getBytes(StandardCharsets.US_ASCII));
                o.flush();
            } catch (IOException e) {
                throw new IOException("Write failed");
            }
            final int seq = ++cmdSeq;
            final long deadline = SystemClock.uptimeMillis() + timeoutMs;
            // Watchdog in case a cheap Bluetooth adapter never answers or never sends '>'
            final Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(timeoutMs + 700);
                    if (cmdSeq == seq && running) {
                        // Closing the socket unblocks the read
                        try { if (btSocket != null) btSocket.close(); } catch (Exception ignored) {}
                        try { if (wifiSocket != null) wifiSocket.close(); } catch (Exception ignored) {}
                    }
                } catch (InterruptedException ignored) {}
            }, "meeru-obd-wd");
            watchdog.setDaemon(true);
            watchdog.start();
            StringBuilder sb = new StringBuilder();
            int b;
            try {
                while (SystemClock.uptimeMillis() < deadline + 2500) {
                    b = i.read();
                    if (b < 0) break;
                    char ch = (char) b;
                    if (ch == '>') break;
                    sb.append(ch);
                    if (sb.length() > 512) break;
                }
            } catch (IOException e) {
                // Socket timeout (Wi-Fi) or closed socket: return what we have if anything
                if (sb.length() == 0) throw new IOException("Read timeout");
            } finally {
                watchdog.interrupt();
            }
            return sb.toString();
        }
    }

    // ---------------------- Static parsers (unit-testable on desktop JVM) ----------------------

    /** Parse an OBD-II Mode 01 PID response. Returns null when unsupported / NO DATA. */
    public static Float parsePid(String cmd, String raw) {
        if (raw == null || cmd == null) return null;
        String up = raw.toUpperCase(Locale.US);
        if (up.contains("NO DATA") || up.contains("UNABLE") || up.contains("CAN ERROR") || up.contains("STOPPED") || up.contains("?")) {
            // Could still contain a valid 41 response on multi-ECU cars; keep searching below
        }
        String pid = cmd.trim().toUpperCase(Locale.US);
        if (pid.startsWith("01")) pid = pid.substring(2);
        if (pid.length() != 2) return null;
        String target = "41" + pid;
        String hex = up.replaceAll("[^0-9A-F]", "");
        int idx = hex.indexOf(target);
        if (idx < 0) {
            // ELM with headers sometimes puts spaces inside: try compact search on non-space text
            String compact = up.replaceAll("[ \\t\\r\\n]", "");
            int idx2 = compact.indexOf(target);
            if (idx2 < 0) return null;
            hex = compact.replaceAll("[^0-9A-F]", "");
            idx = hex.indexOf(target);
            if (idx < 0) return null;
        }
        String dataHex = hex.substring(idx + target.length());
        // Guard against header/PCI ambiguity: we need enough nibbles
        int need;
        switch (pid) {
            case "0C": need = 4; break;  // RPM
            case "42": need = 4; break;  // Voltage
            default: need = 2; break;
        }
        if (dataHex.length() < need) return null;
        int a = Integer.parseInt(dataHex.substring(0, 2), 16);
        int b = need >= 4 ? Integer.parseInt(dataHex.substring(2, 4), 16) : 0;
        switch (pid) {
            case "0C": return ((a * 256) + b) / 4.0f;          // RPM
            case "05": return (float) (a - 40);                  // Coolant °C
            case "42": return ((a * 256) + b) / 1000.0f;         // Control module voltage
            case "2F": return a * 100.0f / 255.0f;               // Fuel level %
            case "0D": return (float) a;                          // Speed km/h
            case "04": return a * 100.0f / 255.0f;               // Engine load %
            case "0F": return (float) (a - 40);                  // Intake air temp °C
            case "11": return a * 100.0f / 255.0f;               // Throttle %
            default: return null;
        }
    }

    /** Parse ELM327 ATRV response like "12.6V" (or "13.1V\r"). */
    public static Float parseVoltageText(String raw) {
        if (raw == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([0-9]{1,2}(?:\\.[0-9]{1,2})?)\\s*V").matcher(raw.toUpperCase(Locale.US));
        if (m.find()) {
            try { return Float.parseFloat(m.group(1)); } catch (Exception ignored) {}
        }
        return null;
    }

    /** True when an ELM327 ATDP protocol string describes a CAN bus (ISO 15765 / SAE J1939). */
    public static boolean isCanProtocol(String protocol) {
        if (protocol == null) return false;
        String p = protocol.toUpperCase(Locale.US);
        return p.contains("15765") || p.contains("CAN");
    }

    /**
     * Parse Mode 03 (stored DTC) response, auto-detecting CAN header format.
     * Without headers a CAN reply is ambiguous with legacy ISO/KWP replies, so callers that know
     * the bus should use {@link #parseDtcs(String, boolean)}.
     */
    public static List<String> parseDtcs(String raw) {
        return parseDtcs(raw, false);
    }

    /**
     * Parse Mode 03 (stored DTC) response.
     * - With CAN headers (ATH1): each line is &lt;header&gt;&lt;PCI&gt;43&lt;count&gt;&lt;DTC pairs&gt; → count byte used.
     * - Headers off on a CAN bus: "43 &lt;count&gt; &lt;DTC pairs&gt;".
     * - Legacy ISO 9141 / KWP2000: "43 &lt;DTC pairs&gt;" with no count byte.
     */
    public static List<String> parseDtcs(String raw, boolean canBus) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        String[] lines = raw.toUpperCase(Locale.US).replace("SEARCHING...", "").replace("BUS INIT: OK", "").split("[\\r\\n]+");
        StringBuilder legacy = new StringBuilder();
        for (String rawLine : lines) {
            String line = rawLine.replaceAll("[^0-9A-F]", "");
            if (line.isEmpty()) continue;
            int i43 = line.indexOf("43");
            if (i43 < 0) continue;
            boolean headerPresent = i43 >= 4; // e.g. 7E8 + PCI byte (2 hex) before 43
            String payload = line.substring(i43 + 2);
            if (payload.length() < 4 && headerPresent) continue;
            if (headerPresent || canBus) {
                if (payload.length() >= 6) {
                    int count = Integer.parseInt(payload.substring(0, 2), 16);
                    String rest = payload.substring(2);
                    int usable = Math.min(count, rest.length() / 4);
                    if (count > 0 && count <= 0x20 && usable > 0) {
                        for (int k = 0; k < usable; k++) {
                            String code = decodeDtc(rest.substring(k * 4, k * 4 + 4));
                            if (code != null) out.add(code);
                        }
                        continue;
                    }
                }
                if (headerPresent) continue;
            }
            legacy.append(payload);
        }
        // Legacy / headerless reply: DTC pairs follow 43 directly (zero pairs pad the frame)
        for (int k = 0; k + 4 <= legacy.length(); k += 4) {
            String code = decodeDtc(legacy.substring(k, k + 4));
            if (code != null) out.add(code);
        }
        // Deduplicate preserving order
        List<String> unique = new ArrayList<>();
        for (String c : out) if (!unique.contains(c)) unique.add(c);
        return unique;
    }

    private static String decodeDtc(String hex4) {
        if (hex4 == null || hex4.length() < 4) return null;
        if (!hex4.matches("[0-9A-F]{4}")) return null;
        int v = Integer.parseInt(hex4, 16);
        if (v == 0) return null;
        char sys = "PCBU".charAt((v >> 14) & 3);
        int d1 = (v >> 12) & 3;
        return String.format(Locale.US, "%c%d%03X", sys, d1, v & 0xFFF);
    }

    // ---------------------- DTC operations ----------------------

    public void requestDtcs(DtcCallback cb) {
        if (!connected) { cb.onResult(null, "No OBD adapter connected", false); return; }
        Thread t = new Thread(() -> {
            try {
                // Pause poll thread by holding cmdLock and sending 03
                String raw = sendRaw("03", 2500);
                if (raw == null || raw.trim().isEmpty() || raw.toUpperCase().contains("NO DATA")) {
                    // Some adapters require CAN headers on for multi-frame DTCs: enable, read, restore
                    synchronized (cmdLock) {}
                    String h = sendRaw("ATH1", 700);
                    raw = sendRaw("03", 2500);
                    String off = sendRaw("ATH0", 700);
                }
                List<String> codes = parseDtcs(raw, isCanProtocol(data.protocol));
                main.post(() -> cb.onResult(codes, null, false));
            } catch (Exception e) {
                main.post(() -> cb.onResult(null, "Read failed: " + safeMsg(e), false));
            }
        }, "meeru-obd-dtc");
        t.setDaemon(true);
        t.start();
    }

    public void clearDtcs(DtcCallback cb) {
        if (!connected) { cb.onResult(null, "No OBD adapter connected", false); return; }
        Float sp = data.speed;
        if (sp != null && sp > 3f) { cb.onResult(null, "Vehicle must be parked (speed 0) to clear codes", false); return; }
        Thread t = new Thread(() -> {
            try {
                String raw = sendRaw("04", 2500);
                boolean ok = raw != null && (raw.toUpperCase().contains("44") || raw.toUpperCase().contains("OK"));
                main.post(() -> cb.onResult(null, ok ? null : "Adapter did not confirm clear", true));
            } catch (Exception e) {
                main.post(() -> cb.onResult(null, "Clear failed: " + safeMsg(e), true));
            }
        }, "meeru-obd-clear");
        t.setDaemon(true);
        t.start();
    }

    private void setStatus(String s, boolean conn, String error) {
        status = s;
        ObdData d = data.copy();
        d.connected = conn;
        if (error != null) d.error = error;
        data = d;
        connected = conn;
        notifyListeners(s, conn);
    }

    private void notifyListeners(final String s, final boolean conn) {
        final ObdData snapshot = data.copy();
        main.post(() -> {
            for (Listener l : listeners) {
                try { l.onObdState(snapshot, s, conn); } catch (Exception ignored) {}
            }
        });
    }

    private static String safeMsg(Throwable t) {
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }
}
