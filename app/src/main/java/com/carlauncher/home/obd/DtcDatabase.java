package com.carlauncher.home.obd;

import java.util.HashMap;
import java.util.Map;

/** Plain-language explanations for common OBD-II diagnostic trouble codes. */
public class DtcDatabase {

    public static class DtcInfo {
        public final String code;
        public final String title;
        public final String explanation;
        public final int severity; // 0 = info, 1 = caution, 2 = severe

        public DtcInfo(String code, String title, String explanation, int severity) {
            this.code = code; this.title = title; this.explanation = explanation; this.severity = severity;
        }
    }

    private static final Map<String, DtcInfo> DB = new HashMap<>();

    private static void add(String code, String title, String explanation, int sev) {
        DB.put(code, new DtcInfo(code, title, explanation, sev));
    }

    static {
        // Fuel & air metering (P0100–P0199)
        add("P0100", "Mass or Volume Air Flow Circuit", "The engine computer is not getting a valid reading from the MAF/MAP air-flow sensor. Check the sensor plug and intake hose for leaks.", 1);
        add("P0101", "MAF Sensor Range / Performance", "The air-flow sensor reading is outside the expected range. A dirty sensor element or leaking intake boot is the usual cause.", 1);
        add("P0102", "MAF Sensor Circuit Low Input", "Air-flow sensor signal is lower than expected — often a dirty sensor, loose connector or wiring fault.", 1);
        add("P0103", "MAF Sensor Circuit High Input", "Air-flow sensor signal is higher than expected — check the connector and sensor.", 1);
        add("P0106", "MAP / Barometric Pressure Range", "Manifold pressure reading is out of range. Check the MAP sensor vacuum hose for cracks or blockage.", 1);
        add("P0107", "MAP Sensor Low Input", "Manifold pressure sensor signal is too low. Inspect hose and wiring.", 1);
        add("P0108", "MAP Sensor High Input", "Manifold pressure sensor signal is too high. Inspect hose and wiring.", 1);
        add("P0110", "Intake Air Temperature Sensor", "Intake air temperature sensor circuit fault. Check its plug and wiring.", 0);
        add("P0113", "Intake Air Temp Circuit High", "Intake air temperature sensor reads abnormally high (open circuit).", 0);
        add("P0115", "Engine Coolant Temperature Sensor", "Coolant temperature sensor circuit fault. The fan or gauge may misbehave until fixed.", 1);
        add("P0116", "Coolant Temp Range / Performance", "Coolant temperature does not reach or hold normal operating range — check thermostat and coolant level.", 1);
        add("P0117", "Coolant Temp Circuit Low", "Coolant temperature sensor reads abnormally low (short circuit).", 1);
        add("P0118", "Coolant Temp Circuit High", "Coolant temperature sensor reads abnormally high (open circuit). Stop if the engine is actually overheating.", 2);
        add("P0120", "Throttle Position Sensor", "Throttle position sensor circuit fault. The engine may idle poorly or hesitate.", 1);
        add("P0121", "Throttle Position Range / Performance", "Throttle sensor reading is inconsistent with pedal input. Clean the throttle body and check wiring.", 1);
        add("P0122", "Throttle Position Low Input", "Throttle position sensor signal is too low.", 1);
        add("P0123", "Throttle Position High Input", "Throttle position sensor signal is too high.", 1);
        add("P0125", "Insufficient Coolant Temp for Closed Loop", "The engine is taking too long to warm up — usually a stuck-open thermostat or low coolant.", 1);
        add("P0128", "Thermostat Below Regulating Temperature", "Engine coolant stays cooler than expected. A failing thermostat is the most common cause.", 0);
        add("P0130", "O2 Sensor Circuit (Bank 1 Sensor 1)", "The upstream oxygen sensor is not responding correctly, affecting fuel mixture.", 1);
        add("P0131", "O2 Sensor Low Voltage (Bank 1 Sensor 1)", "Upstream oxygen sensor reads lean/low — possible vacuum leak or weak sensor.", 1);
        add("P0132", "O2 Sensor High Voltage (Bank 1 Sensor 1)", "Upstream oxygen sensor reads rich/high — possible leaking injector or sensor fault.", 1);
        add("P0133", "O2 Sensor Slow Response", "The oxygen sensor is responding too slowly. May be aged or contaminated.", 1);
        add("P0134", "O2 Sensor No Activity", "No signal from the upstream oxygen sensor. Check its fuse, plug and wiring.", 1);
        add("P0135", "O2 Sensor Heater Circuit (Bank 1 Sensor 1)", "The oxygen sensor heater is not working — the sensor will be slow to warm up.", 0);
        add("P0136", "O2 Sensor Circuit (Bank 1 Sensor 2)", "The rear oxygen sensor circuit is faulty. Check the sensor and wiring.", 0);
        add("P0137", "O2 Sensor Low Voltage (Bank 1 Sensor 2)", "Rear oxygen sensor reads persistently low.", 1);
        add("P0138", "O2 Sensor High Voltage (Bank 1 Sensor 2)", "Rear oxygen sensor reads persistently high.", 1);
        add("P0141", "O2 Sensor Heater Circuit (Bank 1 Sensor 2)", "The rear oxygen sensor heater circuit has failed.", 0);
        add("P0171", "System Too Lean (Bank 1)", "Too much air / not enough fuel. Common causes: vacuum leak, dirty MAF sensor, weak fuel pump or clogged filter.", 1);
        add("P0172", "System Too Rich (Bank 1)", "Too much fuel / not enough air. Common causes: leaking injector, faulty coolant sensor or dirty air filter.", 1);
        add("P0174", "System Too Lean (Bank 2)", "Bank 2 is running lean — check for intake leaks and fuel pressure.", 1);
        add("P0175", "System Too Rich (Bank 2)", "Bank 2 is running rich — check injectors and sensors.", 1);
        add("P0180", "Fuel Temperature Sensor Circuit", "Fuel temperature sensor fault.", 0);
        add("P0190", "Fuel Rail Pressure Sensor Circuit", "Fuel rail pressure sensor fault — may cause hard starting or low power.", 1);
        add("P0191", "Fuel Rail Pressure Range / Performance", "Fuel rail pressure is out of expected range — check fuel filter and pump.", 1);

        // Injectors & ignition (P0200–P0399)
        add("P0200", "Injector Circuit Malfunction", "An injector circuit fault was detected. Check injector plugs and wiring harness.", 1);
        add("P0201", "Injector Circuit — Cylinder 1", "Cylinder 1 injector circuit fault.", 1);
        add("P0202", "Injector Circuit — Cylinder 2", "Cylinder 2 injector circuit fault.", 1);
        add("P0203", "Injector Circuit — Cylinder 3", "Cylinder 3 injector circuit fault.", 1);
        add("P0204", "Injector Circuit — Cylinder 4", "Cylinder 4 injector circuit fault.", 1);
        add("P0230", "Fuel Pump Primary Circuit", "Fuel pump relay/circuit fault — engine may crank but not start.", 2);
        add("P0300", "Random / Multiple Cylinder Misfire", "Multiple cylinders are misfiring. Avoid heavy throttle; check spark plugs, coils and fuel pressure.", 2);
        add("P0301", "Cylinder 1 Misfire Detected", "Cylinder 1 is misfiring — check spark plug, coil/leads and injector.", 2);
        add("P0302", "Cylinder 2 Misfire Detected", "Cylinder 2 is misfiring — check spark plug, coil/leads and injector.", 2);
        add("P0303", "Cylinder 3 Misfire Detected", "Cylinder 3 is misfiring — check spark plug, coil/leads and injector.", 2);
        add("P0304", "Cylinder 4 Misfire Detected", "Cylinder 4 is misfiring — check spark plug, coil/leads and injector.", 2);
        add("P0305", "Cylinder 5 Misfire Detected", "Cylinder 5 is misfiring — check spark plug, coil and injector.", 2);
        add("P0306", "Cylinder 6 Misfire Detected", "Cylinder 6 is misfiring — check spark plug, coil and injector.", 2);
        add("P0325", "Knock Sensor 1 Circuit", "Knock sensor circuit fault — the engine may pull timing and lose power.", 1);
        add("P0335", "Crankshaft Position Sensor A Circuit", "Crank position sensor fault — the engine may stall or fail to start.", 2);
        add("P0340", "Camshaft Position Sensor Circuit", "Cam position sensor fault — may cause hard starting or poor running.", 2);
        add("P0350", "Ignition Coil Primary / Secondary Circuit", "Ignition coil circuit fault. Check coils and wiring.", 1);
        add("P0351", "Ignition Coil A Primary / Secondary", "Coil A circuit fault — check coil pack and plug.", 1);
        add("P0352", "Ignition Coil B Primary / Secondary", "Coil B circuit fault — check coil pack and plug.", 1);
        add("P0353", "Ignition Coil C Primary / Secondary", "Coil C circuit fault — check coil pack and plug.", 1);
        add("P0354", "Ignition Coil D Primary / Secondary", "Coil D circuit fault — check coil pack and plug.", 1);
        add("P0385", "Crankshaft Position Sensor B Circuit", "Secondary crank sensor fault.", 1);

        // Emissions & speed control (P0400–P0599)
        add("P0400", "Exhaust Gas Recirculation Flow", "EGR valve flow is incorrect — often carbon build-up. Can cause rough idle.", 1);
        add("P0401", "EGR Flow Insufficient", "EGR flow is too low — usually a clogged EGR passage or stuck valve.", 1);
        add("P0402", "EGR Flow Excessive", "EGR flow is too high — check for a stuck-open EGR valve.", 1);
        add("P0420", "Catalyst Efficiency Below Threshold (Bank 1)", "The catalytic converter is not cleaning exhaust as expected. Often a rear O2 sensor or aging cat; usually not urgent if car runs fine.", 0);
        add("P0430", "Catalyst Efficiency Below Threshold (Bank 2)", "Bank 2 catalytic converter efficiency is low.", 0);
        add("P0440", "Evaporative Emission System Fault", "EVAP fuel-vapour system fault — often a loose or faulty fuel cap.", 0);
        add("P0441", "EVAP Incorrect Purge Flow", "EVAP purge flow is incorrect — check purge valve and hoses.", 0);
        add("P0442", "EVAP Small Leak Detected", "A small leak in the fuel-vapour system — start by tightening or replacing the fuel cap.", 0);
        add("P0443", "EVAP Purge Control Valve Circuit", "EVAP purge valve circuit fault.", 0);
        add("P0446", "EVAP Vent Control Circuit", "EVAP vent valve circuit fault.", 0);
        add("P0455", "EVAP Gross Leak Detected", "A large leak in the EVAP system — most commonly the fuel cap is loose or missing.", 0);
        add("P0456", "EVAP Very Small Leak Detected", "Very small EVAP leak — check fuel cap seal and vapour hoses.", 0);
        add("P0500", "Vehicle Speed Sensor", "Vehicle speed sensor signal fault — speedometer or gear shifts may be affected.", 1);
        add("P0501", "Vehicle Speed Sensor Range / Performance", "Speed sensor reading is out of range.", 1);
        add("P0505", "Idle Control System Malfunction", "Idle speed control fault — engine may idle high, low or stall. Clean the throttle body / IAC valve.", 1);
        add("P0506", "Idle Speed Lower Than Expected", "Idle is lower than commanded — often carbon build-up in the throttle body.", 1);
        add("P0507", "Idle Speed Higher Than Expected", "Idle is higher than commanded — check for vacuum leaks or throttle body issues.", 1);
        add("P0560", "System Voltage Malfunction", "The ECU detected abnormal system voltage — check battery terminals, alternator and belt.", 1);
        add("P0562", "System Voltage Low", "Charging voltage is low — check battery, alternator and drive belt.", 2);
        add("P0563", "System Voltage High", "Charging voltage is high — the alternator voltage regulator may have failed.", 2);

        // Computer & transmission (P0600–P0999)
        add("P0600", "Serial Communication Link", "Internal communication fault in the engine computer.", 2);
        add("P0601", "Internal Control Module Memory Checksum", "The ECU's internal memory check failed — may need ECU diagnosis.", 2);
        add("P0603", "Internal Control Module Keep Alive Memory", "ECU keep-alive memory error — often battery disconnection or low voltage.", 1);
        add("P0604", "Internal Control Module RAM Error", "ECU RAM error.", 2);
        add("P0605", "Internal Control Module ROM Error", "ECU ROM error.", 2);
        add("P0606", "PCM / ECM Processor Fault", "Engine computer processor fault — check for low voltage / bad ground first.", 2);
        add("P0700", "Transmission Control System Malfunction", "The transmission computer has stored its own codes. Scan the transmission module for details.", 1);
        add("P0705", "Transmission Range Sensor Circuit", "Gear range sensor fault — car may not start in Park or shift oddly.", 1);
        add("P0715", "Input / Turbine Speed Sensor Circuit", "Transmission input speed sensor fault.", 1);
        add("P0720", "Output Speed Sensor Circuit", "Transmission output speed sensor fault.", 1);
        add("P0730", "Incorrect Gear Ratio", "The transmission detected a wrong gear ratio — check fluid level, may need service.", 2);
        add("P0740", "Torque Converter Clutch Circuit", "Torque converter clutch circuit fault — can cause shudder or poor economy.", 1);
        add("P0741", "Torque Converter Clutch Stuck Off", "Torque converter clutch is not engaging properly.", 1);
        add("P0750", "Shift Solenoid A", "Transmission shift solenoid A fault.", 1);
        add("P0755", "Shift Solenoid B", "Transmission shift solenoid B fault.", 1);
        add("P0775", "Pressure Control Solenoid B", "Transmission pressure solenoid fault — may cause harsh shifting.", 1);
        add("P0894", "Transmission Component Slipping", "Transmission is slipping — check fluid level and condition.", 2);

        // Generic body/chassis/network samples
        add("C0035", "Left Front Wheel Speed Sensor Circuit", "ABS wheel speed sensor on the front left is not reporting correctly.", 1);
        add("C0040", "Right Front Wheel Speed Sensor Circuit", "ABS wheel speed sensor on the front right is not reporting correctly.", 1);
        add("U0100", "Lost Communication With ECM/PCM", "Another module can no longer talk to the engine computer — check wiring and battery.", 2);
        add("U0101", "Lost Communication With TCM", "Lost communication with the transmission control module.", 2);
    }

    public static DtcInfo lookup(String code) {
        if (code == null) return new DtcInfo("P0000", "Unknown code", "No description available.", 0);
        String c = code.trim().toUpperCase();
        DtcInfo info = DB.get(c);
        if (info != null) return info;

        // Pattern-based fallback so unknown codes still get useful guidance
        String title;
        String expl;
        int sev = 1;
        char sys = c.isEmpty() ? 'P' : c.charAt(0);
        int num = 0;
        try { num = Integer.parseInt(c.substring(1)); } catch (Exception ignored) {}
        if (sys == 'P') {
            if (num < 100) { title = "Fuel & Air Metering / Auxiliary Emission"; expl = "Powertrain code in the fuel, air or emission control group. Have a workshop inspect the related sensor or circuit."; }
            else if (num < 200) { title = "Fuel & Air Metering Circuit"; expl = "Powertrain code related to fuel/air metering or a sensor circuit. Inspect sensor plugs, hoses and wiring."; }
            else if (num < 300) { title = "Fuel & Air Metering (Injector Circuit)"; expl = "Powertrain code in the fuel injector / metering group. Check injector plugs and harness."; }
            else if (num < 400) { title = "Ignition System or Misfire"; expl = "Powertrain code in the ignition / misfire group. Check spark plugs, coils and leads."; sev = 2; }
            else if (num < 500) { title = "Auxiliary Emission Controls"; expl = "Powertrain code in the emission control group (EGR, EVAP, catalyst). Often not urgent if the car drives normally."; sev = 0; }
            else if (num < 600) { title = "Vehicle Speed, Idle Control & Auxiliary Inputs"; expl = "Powertrain code related to speed sensors, idle control or system voltage."; }
            else if (num < 700) { title = "Computer Output Circuit"; expl = "Powertrain code in the engine computer output circuit group."; }
            else if (num < 900) { title = "Transmission"; expl = "Powertrain code related to the transmission. Check transmission fluid level and condition."; }
            else { title = "Powertrain / Hybrid System"; expl = "Powertrain code in the hybrid or advanced control group."; }
        } else if (sys == 'B') {
            title = "Body System Code"; expl = "Body control code (airbags, climate, lights, etc.). Have a workshop inspect the related module."; sev = 0;
        } else if (sys == 'C') {
            title = "Chassis System Code"; expl = "Chassis code (ABS, traction or suspension). Drive carefully and have the system inspected.";
        } else if (sys == 'U') {
            title = "Network Communication Code"; expl = "Modules are not communicating on the vehicle network. Check battery voltage and wiring."; sev = 2;
        } else {
            title = "Unknown Fault Code";
            expl = "This code is not in Meeru's offline library. Search the code online or consult a workshop.";
            sev = 0;
        }
        return new DtcInfo(c, title, expl, sev);
    }
}
