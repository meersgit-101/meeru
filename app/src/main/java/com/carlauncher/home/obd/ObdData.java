package com.carlauncher.home.obd;

/** Latest OBD-II telemetry. Null values mean "unreported" (never faked). */
public class ObdData {
    public Float rpm;        // 1/min
    public Float coolant;    // deg C
    public Float voltage;    // V
    public Float fuel;       // %
    public Float speed;      // km/h
    public Float load;       // %
    public Float intakeTemp; // deg C
    public Float throttle;   // %
    public long updatedAt;
    public boolean connected;
    public String adapterName = "";
    public String protocol = "";
    public String error = "";

    public ObdData copy() {
        ObdData d = new ObdData();
        d.rpm = rpm; d.coolant = coolant; d.voltage = voltage; d.fuel = fuel;
        d.speed = speed; d.load = load; d.intakeTemp = intakeTemp; d.throttle = throttle;
        d.updatedAt = updatedAt; d.connected = connected; d.adapterName = adapterName;
        d.protocol = protocol; d.error = error;
        return d;
    }
}
