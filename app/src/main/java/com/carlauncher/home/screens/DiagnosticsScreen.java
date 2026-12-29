package com.carlauncher.home.screens;

import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.Build;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.carlauncher.home.MainActivity;
import com.carlauncher.home.R;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Ui;
import com.carlauncher.home.obd.DtcDatabase;
import com.carlauncher.home.obd.ObdData;
import com.carlauncher.home.obd.ObdManager;
import com.carlauncher.home.services.GeoTracker;
import com.carlauncher.home.views.DialView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Engine diagnostics: ELM327 connection (Bluetooth SPP / Wi-Fi TCP), live gauges, overheat and
 * charging warnings, and DTC reading/clearing with plain-language explanations.
 * Read/clear only while parked; no ECU tuning. OEM dashboard lights stay authoritative.
 */
public class DiagnosticsScreen extends Screen {
    private ObdManager obd;
    private ObdManager.Listener listener;
    private TextView statusTv, warningTv, dtcSummary;
    private LinearLayout bindContainer, dtcList, wifiRow;
    private DialView rpmDial, speedDial, coolantDial, voltDial;
    private TextView fuelVal, loadVal, intakeVal, throttleVal, fuelSub, loadSub, intakeSub, throttleSub;
    private boolean autoConnected = false;
    private boolean reading = false;

    public DiagnosticsScreen(MainActivity a) { super(a); }

    @Override
    public View build() {
        obd = ObdManager.get(act);
        LinearLayout root = baseRoot();
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        root.setLayoutParams(rlp);
        root.addView(header("Diagnostics", null));

        if (Ui.portrait) {
            ScrollView scroll = new ScrollView(act);
            scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            scroll.setVerticalScrollBarEnabled(false);
            LinearLayout col = Ui.col(act);
            col.setPadding(Ui.u(16f), Ui.u(4f), Ui.u(16f), Ui.u(18f));
            col.addView(buildConnectCard(), matchWrap());
            col.addView(space(10f));
            col.addView(buildGaugesCard(), matchWrap());
            col.addView(space(10f));
            View dtc = buildDtcCard();
            dtc.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.u(380f)));
            col.addView(dtc);
            col.addView(space(10f));
            col.addView(buildScopeCard(), matchWrap());
            scroll.addView(col);
            root.addView(scroll);
        } else {
            LinearLayout body = Ui.row(act);
            body.setGravity(Gravity.TOP);
            body.setPadding(Ui.u(18f), Ui.u(2f), Ui.u(18f), Ui.u(16f));
            body.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            LinearLayout left = Ui.col(act);
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.40f);
            llp.rightMargin = Ui.u(12f);
            left.addView(buildConnectCard(), matchWrap());
            left.addView(space(10f));
            left.addView(buildDtcCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            body.addView(left, llp);

            LinearLayout right = Ui.col(act);
            right.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.60f));
            right.addView(buildGaugesCard(), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            right.addView(space(10f));
            right.addView(buildScopeCard(), matchWrap());
            body.addView(right);
            root.addView(body);
        }

        listener = (data, status, connected) -> {
            if (destroyed) return;
            statusTv.setText(status);
            statusTv.setTextColor(connected ? th.ok : (data.error != null && !data.error.isEmpty() ? th.warn : th.textDim));
            updateGauges(data);
            rebuildBind();
        };
        obd.addListener(listener);
        handler.postDelayed(() -> {
            if (!destroyed && !autoConnected) { autoConnected = true; autoConnect(); }
        }, 500);
        return root;
    }

    @Override public void onDestroy() {
        super.onDestroy();
        if (listener != null) obd.removeListener(listener);
    }

    // ---------------------- Connection ----------------------

    private View buildConnectCard() {
        LinearLayout card = Ui.cardBox(act, th, 20f, 15f);
        card.addView(sectionHeader("OBD-II adapter"));
        card.addView(space(8f));
        statusTv = Ui.medium(act, "No adapter connected", 13f, th.textDim);
        statusTv.setLayoutParams(matchWrap());
        statusTv.setMaxLines(3);
        card.addView(statusTv);
        card.addView(space(10f));

        LinearLayout typeRow = Ui.row(act);
        typeRow.setLayoutParams(matchWrap());
        String[] types = {"Off", "Bluetooth", "Wi-Fi"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView chip = Ui.chip(act, types[i], prefs.obdType() == i, th, 12.5f);
            chip.setOnClickListener(v -> {
                if (prefs.obdType() == idx) return;
                obd.disconnect();
                prefs.setObdType(idx);
                refreshTypeChips(typeRow);
                rebuildBind();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < 2 ? Ui.u(8f) : 0;
            typeRow.addView(chip, lp);
        }
        card.addView(typeRow);
        card.addView(space(10f));

        bindContainer = Ui.col(act);
        card.addView(bindContainer, matchWrap());
        rebuildBind();
        return card;
    }

    private void refreshTypeChips(LinearLayout row) {
        String[] types = {"Off", "Bluetooth", "Wi-Fi"};
        for (int i = 0; i < row.getChildCount() && i < 3; i++) {
            View child = row.getChildAt(i);
            if (!(child instanceof TextView)) continue;
            TextView tv = (TextView) child;
            tv.setText(types[i]);
            boolean sel = prefs.obdType() == i;
            tv.setTextColor(sel ? th.accent : th.textDim);
            tv.setTypeface(sel ? Ui.TF_BOLD : Ui.TF_MED);
            tv.setBackground(sel ? Ui.roundStroke(th.accentAlpha(38), 999f, th.accent, 1.3f) : Ui.roundStroke(th.card2, 999f, th.cardStroke, 1f));
        }
    }

    private void rebuildBind() {
        if (bindContainer == null) return;
        bindContainer.removeAllViews();
        int type = prefs.obdType();
        boolean connected = obd.isConnected();
        if (type == 0) {
            TextView tv = Ui.body(act, "Pick Bluetooth or Wi-Fi to connect an ELM327 adapter. Every unsupported reading shows —, never a guess.", 12f, th.textDim);
            bindContainer.addView(tv, matchWrap());
            return;
        }
        if (type == 1) {
            String name = prefs.obdBtName();
            String mac = prefs.obdBtMac();
            TextView info = Ui.body(act, name.isEmpty() ? "No Bluetooth adapter chosen yet. Pair your ELM327 in Android Bluetooth settings first." : name + "  ·  " + mac, 12f, name.isEmpty() ? th.warn : th.textDim);
            info.setLayoutParams(matchWrap());
            bindContainer.addView(info);
            bindContainer.addView(space(8f));
            LinearLayout row = Ui.row(act);
            row.setLayoutParams(matchWrap());
            LinearLayout pick = button("Choose adapter", R.drawable.ic_bluetooth, false, v -> pickBluetoothDevice());
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            plp.rightMargin = Ui.u(8f);
            row.addView(pick, plp);
            LinearLayout conn = button(connected ? "Disconnect" : "Connect", connected ? R.drawable.ic_close : R.drawable.ic_obd, true, v -> {
                if (obd.isConnected()) obd.disconnect();
                else connectSavedBluetooth();
            });
            row.addView(conn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            bindContainer.addView(row);
            return;
        }
        // Wi-Fi
        wifiRow = Ui.row(act);
        wifiRow.setLayoutParams(matchWrap());
        final EditText ip = input(prefs.obdWifiIp(), "192.168.0.10", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        ip.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        wifiRow.addView(ip);
        wifiRow.addView(hSpace(8f));
        final EditText port = input(String.valueOf(prefs.obdWifiPort()), "35000", InputType.TYPE_CLASS_NUMBER);
        port.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.65f));
        wifiRow.addView(port);
        bindContainer.addView(wifiRow);
        bindContainer.addView(space(7f));
        TextView tip = Ui.body(act, "Join the adapter's Wi-Fi hotspot first (common defaults: 192.168.0.10 : 35000).", 11.5f, th.textDim);
        bindContainer.addView(tip, matchWrap());
        bindContainer.addView(space(8f));
        LinearLayout conn = button(connected ? "Disconnect" : "Connect over Wi-Fi", connected ? R.drawable.ic_close : R.drawable.ic_wifi, true, v -> {
            if (obd.isConnected()) { obd.disconnect(); return; }
            String host = ip.getText().toString().trim();
            int p = 35000;
            try { p = Integer.parseInt(port.getText().toString().trim()); } catch (Exception ignored) {}
            if (host.isEmpty()) { act.toast("Enter the adapter IP address"); return; }
            prefs.setObdWifiIp(host);
            prefs.setObdWifiPort(p);
            obd.connectWifi(host, p);
            act.toast("Connecting to " + host + ":" + p);
        });
        bindContainer.addView(conn, matchWrap());
    }

    private EditText input(String value, String hint, int inputType) {
        EditText et = new EditText(act);
        et.setText(value);
        et.setHint(hint);
        et.setInputType(inputType);
        et.setSingleLine(true);
        et.setTextColor(th.text);
        et.setHintTextColor(th.textFaint);
        et.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.uf(14f));
        et.setTypeface(Ui.TF_MED);
        et.setBackground(Ui.roundStroke(th.card2, 11f, th.cardStroke, 1f));
        int ph = Ui.u(10f), pv = Ui.u(8f);
        et.setPadding(ph, pv, ph, pv);
        return et;
    }

    private void autoConnect() {
        int type = prefs.obdType();
        if (type == 1 && !prefs.obdBtMac().isEmpty() && !obd.isConnected()) connectSavedBluetooth();
        else if (type == 2 && !obd.isConnected()) obd.connectWifi(prefs.obdWifiIp(), prefs.obdWifiPort());
    }

    private void connectSavedBluetooth() {
        String mac = prefs.obdBtMac();
        if (mac.isEmpty()) { pickBluetoothDevice(); return; }
        act.requestPerms(() -> obd.connectBluetooth(mac), "android.permission.BLUETOOTH_CONNECT");
    }

    private void pickBluetoothDevice() {
        act.requestPerms(() -> {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null) { act.toast("Bluetooth not supported on this head unit"); return; }
            List<String> names = new ArrayList<>();
            final List<String> macs = new ArrayList<>();
            try {
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded != null) {
                    for (BluetoothDevice d : bonded) {
                        String n = d.getName() == null ? "Device" : d.getName();
                        names.add(n + "\n" + d.getAddress());
                        macs.add(d.getAddress());
                    }
                }
            } catch (SecurityException e) {
                act.toast("Bluetooth permission is required to list paired adapters");
                return;
            } catch (Exception ignored) {}
            names.add("Open Bluetooth settings to pair a new adapter…");
            new AlertDialog.Builder(act)
                    .setTitle("Paired Bluetooth devices")
                    .setItems(names.toArray(new String[0]), (d, which) -> {
                        if (which >= macs.size()) {
                            try { act.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)); } catch (Exception ignored) {}
                            return;
                        }
                        String[] nm = names.get(which).split("\n");
                        prefs.setObdBt(nm[0], macs.get(which));
                        rebuildBind();
                        obd.connectBluetooth(macs.get(which));
                    })
                    .show();
        }, "android.permission.BLUETOOTH_CONNECT", "android.permission.BLUETOOTH", "android.permission.BLUETOOTH_ADMIN");
    }

    // ---------------------- Gauges ----------------------

    private View buildGaugesCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(th.card, 20f, th.cardStroke, 1f));
        card.setPadding(Ui.u(14f), Ui.u(12f), Ui.u(14f), Ui.u(12f));

        warningTv = Ui.medium(act, "", 13f, 0xFFFFFFFF);
        warningTv.setGravity(Gravity.CENTER);
        warningTv.setPadding(Ui.u(10f), Ui.u(7f), Ui.u(10f), Ui.u(7f));
        warningTv.setVisibility(View.GONE);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = Ui.u(8f);
        card.addView(warningTv, wlp);

        LinearLayout dials = Ui.row(act);
        dials.setGravity(Gravity.TOP);
        dials.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        rpmDial = newDial("RPM", "rpm", 0, 8000, 0.76f, 0);
        speedDial = newDial("SPEED", "km/h", 0, 220, 0.80f, 0);
        coolantDial = newDial("COOLANT", "°C", 40, 130, 0.62f, 0);
        voltDial = newDial("VOLTAGE", "V", 8, 16, -1f, 1);
        DialView[] all = {rpmDial, speedDial, coolantDial, voltDial};
        for (DialView dv : all) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            lp.leftMargin = Ui.u(3f); lp.rightMargin = Ui.u(3f);
            dials.addView(dv, lp);
        }
        card.addView(dials);

        card.addView(space(8f));
        LinearLayout extras = Ui.row(act);
        extras.setLayoutParams(matchWrap());
        Metric m1 = new Metric("FUEL", R.drawable.ic_fuel);
        Metric m2 = new Metric("ENGINE LOAD", R.drawable.ic_load);
        Metric m3 = new Metric("INTAKE AIR", R.drawable.ic_coolant);
        Metric m4 = new Metric("THROTTLE", R.drawable.ic_rpm);
        Metric[] ms = {m1, m2, m3, m4};
        for (int i = 0; i < ms.length; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.rightMargin = i < ms.length - 1 ? Ui.u(8f) : 0;
            extras.addView(ms[i].box, lp);
        }
        fuelVal = m1.value; fuelSub = m1.sub;
        loadVal = m2.value; loadSub = m2.sub;
        intakeVal = m3.value; intakeSub = m3.sub;
        throttleVal = m4.value; throttleSub = m4.sub;
        card.addView(extras);
        return card;
    }

    private class Metric {
        final LinearLayout box;
        final TextView value, sub;
        Metric(String title, int icon) {
            box = Ui.col(act);
            box.setBackground(Ui.roundStroke(th.card2, 12f, th.cardStroke, 1f));
            box.setPadding(Ui.u(9f), Ui.u(6f), Ui.u(9f), Ui.u(6f));
            LinearLayout top = Ui.row(act);
            top.addView(Ui.icon(act, icon, th.textDim, 12f));
            top.addView(Ui.vSpace(act, 4f));
            TextView t = Ui.medium(act, title, 9.5f, th.textDim);
            t.setSingleLine(true);
            top.addView(t);
            box.addView(top);
            value = Ui.title(act, "—", 17f, th.text);
            value.setSingleLine(true);
            box.addView(value);
            sub = Ui.body(act, "Not reported", 9.5f, th.textFaint);
            sub.setSingleLine(true);
            box.addView(sub);
        }
    }

    private DialView newDial(String label, String unit, float min, float max, float redline, int decimals) {
        DialView d = new DialView(act);
        d.setTheme(th);
        d.configure(label, unit, min, max, redline, decimals);
        d.snap(null);
        return d;
    }

    private void updateGauges(ObdData d) {
        if (rpmDial == null) return;
        rpmDial.setValue(d.rpm);
        Float speed = d.speed;
        if (speed == null) {
            GeoTracker geo = GeoTracker.get(act);
            if (geo.hasSpeed()) speed = geo.speedKmh();
        }
        if (d.speed == null && speed != null) speedDial.snap(speed);
        else speedDial.setValue(speed);
        coolantDial.setValue(d.coolant);
        voltDial.setValue(d.voltage);

        setMetric(fuelVal, fuelSub, d.fuel == null ? null : Math.round(d.fuel) + "%", d.fuel == null ? "Not reported" : "Fuel level");
        setMetric(loadVal, loadSub, d.load == null ? null : Math.round(d.load) + "%", d.load == null ? "Not reported" : "Calculated load");
        setMetric(intakeVal, intakeSub, d.intakeTemp == null ? null : Math.round(d.intakeTemp) + "°C", d.intakeTemp == null ? "Not reported" : "Intake air temp");
        setMetric(throttleVal, throttleSub, d.throttle == null ? null : Math.round(d.throttle) + "%", d.throttle == null ? "Not reported" : "Throttle position");

        // Warnings
        List<String> warn = new ArrayList<>();
        boolean danger = false;
        if (d.coolant != null) {
            if (d.coolant >= 110f) { warn.add("ENGINE OVERHEATING — pull over safely and switch off"); danger = true; }
            else if (d.coolant >= 102f) warn.add("Coolant running hot (" + Math.round(d.coolant) + "°C) — monitor closely");
        }
        if (d.voltage != null) {
            if (d.voltage > 15.3f) { warn.add("Charging voltage HIGH (" + String.format(Locale.US, "%.1f", d.voltage) + " V) — check alternator regulator"); danger = true; }
            else if (d.voltage < 11.9f) warn.add("Battery voltage LOW (" + String.format(Locale.US, "%.1f", d.voltage) + " V) — check battery, alternator & belt");
        }
        if (d.connected && d.updatedAt > 0 && System.currentTimeMillis() - d.updatedAt > 15000L) {
            warn.add("Adapter connected but no fresh data for 15s — engine off or ignition in ACC?");
        }
        if (warn.isEmpty()) {
            warningTv.setVisibility(View.GONE);
        } else {
            warningTv.setVisibility(View.VISIBLE);
            warningTv.setText(android.text.TextUtils.join("\n", warn));
            warningTv.setBackground(Ui.roundStroke(Theme.withAlpha(danger ? th.danger : th.warn, 46), 12f, danger ? th.danger : th.warn, 1.2f));
            warningTv.setTextColor(danger ? (th.night ? 0xFFFFC7CD : th.danger) : (th.night ? 0xFFFFE0A6 : th.warn));
        }
    }

    private void setMetric(TextView v, TextView s, String value, String sub) {
        if (v == null) return;
        v.setText(value == null ? "—" : value);
        v.setTextColor(value == null ? th.textFaint : th.text);
        if (s != null) s.setText(sub);
    }

    // ---------------------- DTC ----------------------

    private View buildDtcCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(th.card, 20f, th.cardStroke, 1f));
        card.setPadding(Ui.u(15f), Ui.u(13f), Ui.u(15f), Ui.u(13f));

        LinearLayout head = Ui.row(act);
        head.setLayoutParams(matchWrap());
        head.addView(sectionHeader("Trouble codes · DTC"));
        head.addView(Ui.spacer(act));
        dtcSummary = Ui.medium(act, "", 11.5f, th.textDim);
        head.addView(dtcSummary);
        card.addView(head);
        card.addView(space(8f));

        LinearLayout btns = Ui.row(act);
        btns.setLayoutParams(matchWrap());
        LinearLayout read = button("Read codes", R.drawable.ic_diag, true, v -> doRead());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp.rightMargin = Ui.u(8f);
        btns.addView(read, rlp);
        LinearLayout clear = button("Clear codes", R.drawable.ic_trash, false, v -> confirmClear());
        btns.addView(clear, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);
        card.addView(space(9f));

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        dtcList = Ui.col(act);
        dtcList.setPadding(0, 0, Ui.u(2f), Ui.u(4f));
        scroll.addView(dtcList);
        card.addView(scroll);

        showMessage("Tap Read codes to ask the ECU for stored trouble codes. Meeru explains each code in plain language.", th.textDim);
        return card;
    }

    private void showMessage(String msg, int color) {
        if (dtcList == null) return;
        dtcList.removeAllViews();
        TextView tv = Ui.body(act, msg, 13f, color);
        tv.setLayoutParams(matchWrap());
        tv.setPadding(0, Ui.u(6f), 0, Ui.u(6f));
        dtcList.addView(tv);
    }

    private void doRead() {
        if (reading) return;
        if (!obd.isConnected()) { act.toast("Connect an OBD-II adapter first"); return; }
        reading = true;
        if (dtcSummary != null) dtcSummary.setText("Reading…");
        showMessage("Asking the ECU for stored codes…", th.textDim);
        obd.requestDtcs((codes, error, cleared) -> {
            reading = false;
            if (destroyed) return;
            if (error != null) {
                if (dtcSummary != null) dtcSummary.setText("");
                showMessage(error, th.warn);
                return;
            }
            renderCodes(codes);
        });
    }

    private void confirmClear() {
        if (!obd.isConnected()) { act.toast("Connect an OBD-II adapter first"); return; }
        ObdData d = obd.latest();
        if (d.speed != null && d.speed > 3f) {
            act.toast("Vehicle must be parked (0 km/h) to clear codes");
            return;
        }
        if (d.rpm != null && d.rpm > 1200f) {
            act.toast("Turn the engine off (ignition ON) before clearing codes");
            return;
        }
        new AlertDialog.Builder(act)
                .setTitle("Clear trouble codes?")
                .setMessage("Only clear codes while parked with the engine off (ignition ON). This erases stored codes and freeze-frame data and switches off the check-engine light. If the underlying fault is still present, the code will return. OEM warning lights remain the authoritative source.")
                .setPositiveButton("Clear codes", (dlg, w) -> {
                    if (dtcSummary != null) dtcSummary.setText("Clearing…");
                    obd.clearDtcs((codes, error, cleared) -> {
                        if (destroyed) return;
                        if (error != null) {
                            if (dtcSummary != null) dtcSummary.setText("");
                            showMessage(error, th.warn);
                        } else {
                            act.toast("Codes cleared — re-reading…");
                            handler.postDelayed(this::doRead, 350);
                        }
                    });
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void renderCodes(List<String> codes) {
        if (dtcList == null) return;
        dtcList.removeAllViews();
        if (codes == null || codes.isEmpty()) {
            if (dtcSummary != null) dtcSummary.setText("0 codes");
            LinearLayout okBox = Ui.row(act);
            okBox.setBackground(Ui.roundStroke(Theme.withAlpha(th.ok, 26), 13f, Theme.withAlpha(th.ok, 110), 1f));
            okBox.setPadding(Ui.u(12f), Ui.u(10f), Ui.u(12f), Ui.u(10f));
            okBox.addView(Ui.icon(act, R.drawable.ic_check, th.ok, 18f));
            okBox.addView(Ui.vSpace(act, 8f));
            okBox.addView(Ui.medium(act, "No stored trouble codes reported by the ECU.", 13f, th.ok));
            dtcList.addView(okBox, matchWrap());
            return;
        }
        if (dtcSummary != null) dtcSummary.setText(codes.size() + (codes.size() == 1 ? " code" : " codes"));
        for (String code : codes) {
            DtcDatabase.DtcInfo info = DtcDatabase.lookup(code);
            LinearLayout box = Ui.col(act);
            box.setBackground(Ui.roundStroke(th.card2, 14f, th.cardStroke, 1f));
            box.setPadding(Ui.u(11f), Ui.u(9f), Ui.u(11f), Ui.u(10f));
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.bottomMargin = Ui.u(8f);
            box.setLayoutParams(blp);

            LinearLayout top = Ui.row(act);
            top.setLayoutParams(matchWrap());
            int sevColor = info.severity >= 2 ? th.danger : info.severity == 1 ? th.warn : th.info;
            TextView codeTv = Ui.title(act, info.code, 17f, sevColor);
            codeTv.setLetterSpacing(0.06f);
            top.addView(codeTv);
            top.addView(Ui.vSpace(act, 8f));
            String sevText = info.severity >= 2 ? "SERIOUS" : info.severity == 1 ? "CAUTION" : "INFO";
            TextView sev = Ui.pill(act, sevText, Theme.withAlpha(sevColor, 36), sevColor, 9.5f, 7f, 3f);
            top.addView(sev);
            box.addView(top);
            box.addView(space(3f));
            TextView title = Ui.medium(act, info.title, 13.5f, th.text);
            box.addView(title, matchWrap());
            box.addView(space(2f));
            TextView expl = Ui.body(act, info.explanation, 12f, th.textDim);
            box.addView(expl, matchWrap());
            dtcList.addView(box);
        }
    }

    private View buildScopeCard() {
        LinearLayout card = Ui.col(act);
        card.setBackground(Ui.roundStroke(th.card, 18f, th.cardStroke, 1f));
        card.setPadding(Ui.u(13f), Ui.u(9f), Ui.u(13f), Ui.u(9f));
        LinearLayout row = Ui.row(act);
        row.setGravity(Gravity.TOP);
        row.setLayoutParams(matchWrap());
        row.addView(Ui.icon(act, R.drawable.ic_warning, th.textDim, 15f));
        row.addView(Ui.vSpace(act, 8f));
        TextView note = Ui.body(act, "Diagnostics scope: read live PIDs, read stored codes and clear codes while parked (speed 0, engine off). Meeru never tunes, codes or reprograms the ECU, and does not replace your dashboard's OEM warning lights — treat those as authoritative. Readings come straight from your adapter; \"—\" means the ECU did not report a value.", 11.5f, th.textDim);
        row.addView(note, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(row);
        return card;
    }
}
