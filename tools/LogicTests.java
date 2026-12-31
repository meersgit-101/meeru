import com.carlauncher.home.core.BrandLogos;
import com.carlauncher.home.core.Cities;
import com.carlauncher.home.core.CropMath;
import com.carlauncher.home.core.DayNightManager;
import com.carlauncher.home.core.LightSpots;
import com.carlauncher.home.core.TripMath;
import com.carlauncher.home.core.VisualizerMath;
import com.carlauncher.home.core.RitualText;
import com.carlauncher.home.core.WidgetCatalog;
import com.carlauncher.home.core.Theme;
import com.carlauncher.home.core.Vehicle;
import com.carlauncher.home.core.VehicleLibrary;
import com.carlauncher.home.obd.DtcDatabase;
import com.carlauncher.home.obd.ObdManager;
import com.carlauncher.home.services.Activation;
import com.carlauncher.home.services.QrCode;
import com.carlauncher.home.services.ResultCard;
import com.carlauncher.home.services.TransferServer;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Desktop JVM tests for Meeru's pure logic (no Android runtime required).
 * Run via tools/run-tests.ps1.
 */
public class LogicTests {
    static int passed = 0, failed = 0;
    static final List<String> failures = new ArrayList<>();

    static void check(String name, boolean cond) {
        if (cond) { passed++; }
        else { failed++; failures.add(name); System.out.println("  FAIL: " + name); }
    }

    static void checkEq(String name, Object expected, Object actual) {
        boolean ok = expected == null ? actual == null : expected.equals(actual);
        if (ok) passed++;
        else { failed++; failures.add(name); System.out.println("  FAIL: " + name + " — expected <" + expected + "> got <" + actual + ">"); }
    }

    static void checkNear(String name, double expected, double actual, double tol) {
        boolean ok = Math.abs(expected - actual) <= tol;
        if (ok) passed++;
        else { failed++; failures.add(name); System.out.println("  FAIL: " + name + " — expected ~" + expected + " got " + actual); }
    }

    public static void main(String[] args) throws Exception {
        File outDir = new File(args.length > 0 ? args[0] : "tools/qr_out");
        outDir.mkdirs();

        section("Themes");
        checkEq("7 themes", 7, Theme.NAMES.length);
        checkEq("7 taglines", 7, Theme.TAGLINES.length);
        Set<Integer> accents = new HashSet<>();
        for (int i = 0; i < 7; i++) {
            Theme t = Theme.of(i, true);
            check("theme " + i + " accent non-zero", (t.accent >>> 24) == 0xFF);
            check("theme " + i + " distinct", t.night && !t.name.isEmpty());
            accents.add(t.accent);
            Theme day = Theme.of(i, false);
            check("theme " + i + " day bg lighter", sum(day.bg0) > sum(t.bg0));
            check("theme " + i + " night text light", sum(t.text) > sum(t.bg0));
        }
        checkEq("7 distinct accents", 7, accents.size());
        checkEq("out-of-range theme clamps", 0, Theme.of(99, true).index);
        checkEq("withAlpha", 0x80FF3B4E, Theme.withAlpha(0xFFFF3B4E, 128));
        checkEq("lighten white", 0xFFFFFFFF, Theme.lighten(0xFF123456, 1f));
        checkEq("darken black", 0xFF000000, Theme.darken(0xFF123456, 1f));

        section("Vehicle library");
        List<Vehicle> all = VehicleLibrary.all();
        checkEq("31 vehicles", 31, all.size());
        checkEq("count()", 31, VehicleLibrary.count());
        Set<String> ids = new HashSet<>();
        for (Vehicle v : all) {
            check("vehicle id non-empty & unique: " + v.id, v.id != null && !v.id.isEmpty() && ids.add(v.id));
            check("vehicle name: " + v.id, v.name != null && !v.name.isEmpty());
            check("vehicle years: " + v.id, v.years != null && v.years.length() >= 4);
            check("unknown id falls back", VehicleLibrary.get("__nope__") != null);
            check("get(id) roundtrip: " + v.id, VehicleLibrary.get(v.id) == v);
        }
        checkEq("12 paints", 12, VehicleLibrary.PAINTS.length);
        checkEq("12 paint names", 12, VehicleLibrary.PAINT_NAMES.length);
        checkEq("3 rims", 3, VehicleLibrary.RIM_NAMES.length);
        checkEq("4 provinces", 4, VehicleLibrary.PLATE_PROVINCE.length);
        checkEq("plate colours", 4, VehicleLibrary.PLATE_BG.length);
        checkEq("plate fg", 4, VehicleLibrary.PLATE_FG.length);

        section("Cities + solar sunset");
        checkEq("12 cities", 12, Cities.names.length);
        for (int i = 0; i < 12; i++) {
            int[] c = Cities.coords(i);
            double lat = c[0] / 1e6, lon = c[1] / 1e6;
            check("city " + Cities.name(i) + " lat in PK", lat > 23 && lat < 38);
            check("city " + Cities.name(i) + " lon in PK", lon > 60 && lon < 78);
        }
        int[] isb = Cities.coords(0);
        double lat = isb[0] / 1e6, lon = isb[1] / 1e6;
        // Islamabad 21 June: sunrise ~04:57 PKT, sunset ~19:22 PKT
        double srJun = DayNightManager.sunriseHour(lat, lon, 172);
        double ssJun = DayNightManager.sunsetHour(lat, lon, 172);
        System.out.println("  Islamabad 21 Jun: sunrise " + DayNightManager.formatHour(srJun) + " (" + srJun + "), sunset " + DayNightManager.formatHour(ssJun) + " (" + ssJun + ")");
        checkNear("Islamabad Jun sunrise ~4.95", 4.95, srJun, 0.25);
        checkNear("Islamabad Jun sunset ~19.37", 19.37, ssJun, 0.25);
        // 21 Dec: sunrise ~07:05, sunset ~17:08 PKT
        double srDec = DayNightManager.sunriseHour(lat, lon, 355);
        double ssDec = DayNightManager.sunsetHour(lat, lon, 355);
        System.out.println("  Islamabad 21 Dec: sunrise " + DayNightManager.formatHour(srDec) + " (" + srDec + "), sunset " + DayNightManager.formatHour(ssDec) + " (" + ssDec + ")");
        checkNear("Islamabad Dec sunrise ~7.08", 7.08, srDec, 0.3);
        checkNear("Islamabad Dec sunset ~17.13", 17.13, ssDec, 0.3);
        check("summer day longer than winter day", (ssJun - srJun) > (ssDec - srDec) + 3.0);
        // Karachi (24.86, 67.00) sunset later in clock time than Islamabad in June? (further west & south)
        double ssKar = DayNightManager.sunsetHour(24.86, 67.0, 172);
        System.out.println("  Karachi 21 Jun sunset: " + DayNightManager.formatHour(ssKar) + " (" + ssKar + ")");
        check("Karachi Jun sunset between 19.0 and 19.6", ssKar > 19.0 && ssKar < 19.6);
        checkEq("formatHour 19.333", "7:20 PM", DayNightManager.formatHour(19.3333));
        checkEq("formatHour 0.0", "12:00 AM", DayNightManager.formatHour(0.0));
        checkEq("formatHour 12.0", "12:00 PM", DayNightManager.formatHour(12.0));
        checkEq("formatHour 23.999 round", "12:00 AM", DayNightManager.formatHour(23.999));

        section("OBD-II PID parsers");
        checkNear("RPM 1AF8", 1726.0, ObdManager.parsePid("010C", "41 0C 1A F8"), 0.01);
        checkNear("RPM with headers", 1726.0, ObdManager.parsePid("010C", "7E8 04 41 0C 1A F8 00 00"), 0.01);
        checkNear("RPM zero", 0.0, ObdManager.parsePid("010C", "41 0C 00 00"), 0.01);
        checkNear("Coolant 7B=83C", 83.0, ObdManager.parsePid("0105", "41 05 7B"), 0.01);
        checkNear("Coolant cold 28=0C", 0.0, ObdManager.parsePid("0105", "41 05 28"), 0.01);
        checkNear("Speed 3C=60", 60.0, ObdManager.parsePid("010D", "41 0D 3C"), 0.01);
        checkNear("Voltage 3039=12.345", 12.345, ObdManager.parsePid("0142", "41 42 30 39"), 0.001);
        checkNear("Fuel 80=50.2%", 50.2, ObdManager.parsePid("012F", "41 2F 80"), 0.1);
        checkNear("Load FF=100%", 100.0, ObdManager.parsePid("0104", "41 04 FF"), 0.01);
        checkNear("Throttle 33=20%", 20.0, ObdManager.parsePid("0111", "41 11 33"), 0.1);
        checkNear("Intake 3C=20C", 20.0, ObdManager.parsePid("010F", "41 0F 3C"), 0.01);
        check("NO DATA → null", ObdManager.parsePid("010C", "NO DATA") == null);
        check("empty → null", ObdManager.parsePid("010C", "") == null);
        check("null → null", ObdManager.parsePid(null, "41 0C 1A F8") == null);
        check("wrong pid → null", ObdManager.parsePid("0105", "41 0C 1A F8") == null);
        check("truncated → null", ObdManager.parsePid("010C", "41 0C 1A") == null);
        check("multi-ECU picks first", Math.abs(ObdManager.parsePid("010C", "41 0C 1A F8\r41 0C 00 00") - 1726f) < 0.01);
        checkNear("parseVoltageText 12.6V", 12.6, ObdManager.parseVoltageText("12.6V"), 0.001);
        checkNear("parseVoltageText 13.1V crlf", 13.1, ObdManager.parseVoltageText("13.1V\r\n"), 0.001);
        check("parseVoltageText garbage → null", ObdManager.parseVoltageText("VOLTAGE?") == null);

        section("DTC parsing");
        check("isCanProtocol", ObdManager.isCanProtocol("AUTO, ISO 15765-4 (CAN 11/500)"));
        check("isCanProtocol SAE", ObdManager.isCanProtocol("SAE J1939 (CAN 29/250)"));
        check("!isCanProtocol ISO", !ObdManager.isCanProtocol("AUTO, ISO 9141-2"));
        check("!isCanProtocol KWP", !ObdManager.isCanProtocol("AUTO, ISO 14230-4 (KWP FAST)"));
        check("!isCanProtocol null", !ObdManager.isCanProtocol(null));

        checkEq("legacy ISO 1 code", Arrays.asList("P0133"), ObdManager.parseDtcs("43 01 33 00 00 00 00"));
        checkEq("legacy ISO 2 codes", Arrays.asList("P0133", "P0134"), ObdManager.parseDtcs("4301330134000000"));
        checkEq("legacy no codes", Arrays.asList(), ObdManager.parseDtcs("43 00 00 00 00 00 00"));
        checkEq("legacy U code", Arrays.asList("U1123"), ObdManager.parseDtcs("43 D1 23 00 00 00 00"));
        checkEq("legacy B/C codes", Arrays.asList("B0123", "C0456"), ObdManager.parseDtcs("43 81 23 44 56 00 00"));
        checkEq("legacy multi-line dedupe", Arrays.asList("P0133", "P0420"), ObdManager.parseDtcs("43 01 33 00 00\r43 01 33 04 20\r"));
        checkEq("CAN ATH0 1 code", Arrays.asList("P0133"), ObdManager.parseDtcs("43 01 01 33 00 00 00 00", true));
        checkEq("CAN ATH0 2 codes", Arrays.asList("P0133", "P0420"), ObdManager.parseDtcs("4302013304200000", true));
        checkEq("CAN ATH0 3 codes", Arrays.asList("P0100", "P0200", "P0300"), ObdManager.parseDtcs("43 03 01 00 02 00 03 00 00 00", true));
        checkEq("CAN ATH0 no codes", Arrays.asList(), ObdManager.parseDtcs("43 00 00 00 00 00 00 00", true));
        checkEq("CAN ATH1 11-bit", Arrays.asList("P0133"), ObdManager.parseDtcs("7E8 06 43 01 01 33 00 00 00 00"));
        checkEq("CAN ATH1 29-bit", Arrays.asList("P0133", "P0420"), ObdManager.parseDtcs("18DAF110 08 43 02 01 33 04 20 00 00"));
        checkEq("CAN ATH1 multi-ECU", Arrays.asList("P0133", "P0171"), ObdManager.parseDtcs("7E8 06 43 01 01 33 00 00 00 00\r7E9 06 43 01 01 71 00 00 00 00"));
        checkEq("CAN ATH1 no codes", Arrays.asList(), ObdManager.parseDtcs("7E8 06 43 00 00 00 00 00 00 00"));
        checkEq("SEEKING noise", Arrays.asList("P0420"), ObdManager.parseDtcs("SEARCHING...\r43 04 20 00 00 00 00"));
        checkEq("null raw", Arrays.asList(), ObdManager.parseDtcs(null));

        section("DTC database");
        DtcDatabase.DtcInfo p0133 = DtcDatabase.lookup("P0133");
        checkEq("P0133 code", "P0133", p0133.code);
        check("P0133 has title", p0133.title != null && !p0133.title.isEmpty());
        check("P0133 has explanation", p0133.explanation != null && p0133.explanation.length() > 25);
        DtcDatabase.DtcInfo p0420 = DtcDatabase.lookup("P0420");
        check("P0420 explained", p0420.title != null && p0420.explanation.length() > 25);
        DtcDatabase.DtcInfo unknown = DtcDatabase.lookup("P3999");
        checkEq("unknown code preserved", "P3999", unknown.code);
        check("unknown code has generic explanation", unknown.explanation != null && unknown.explanation.length() > 20 && !unknown.explanation.equals(p0420.explanation));
        DtcDatabase.DtcInfo lower = DtcDatabase.lookup("p0133");
        checkEq("lookup case-insensitive", "P0133", lower.code);
        DtcDatabase.DtcInfo u0100 = DtcDatabase.lookup("U0100");
        check("U0100 known", u0100.explanation.length() > 25 && u0100.severity >= 1);
        int known = 0;
        for (String c : new String[]{"P0100", "P0101", "P0110", "P0115", "P0116", "P0117", "P0118", "P0120", "P0128", "P0171", "P0172", "P0300", "P0301", "P0302", "P0303", "P0304", "P0325", "P0335", "P0340", "P0401", "P0420", "P0430", "P0442", "P0455", "P0500", "P0505", "P0560", "P0562", "P0563", "P0600", "P0700", "P0720"}) {
            if (!DtcDatabase.lookup(c).title.equals("Generic / manufacturer-specific code")) known++;
        }
        System.out.println("  known DTC entries in sample set: " + known + "/32");
        check("most common DTCs are in database", known >= 26);

        section("Activation");
        String code = Activation.generate("ALTO");
        System.out.println("  sample activation code: " + code);
        check("generated validates", Activation.validate(code));
        check("lowercase validates", Activation.validate(code.toLowerCase()));
        check("spaces validate", Activation.validate(" meeru-alto-" + Activation.checksum("ALTO").toLowerCase() + " "));
        check("bad checksum rejected", !Activation.validate("MEERU-ALTO-0000") || Activation.checksum("ALTO").equals("0000"));
        check("wrong prefix rejected", !Activation.validate("MEERU-ALT-" + Activation.checksum("ALTO")));
        check("empty rejected", !Activation.validate(""));
        check("null rejected", !Activation.validate(null));
        check("garbage rejected", !Activation.validate("HELLO-WORLD"));
        int valid = 0;
        for (String seed : new String[]{"MEER", "ALTO", "CIVC", "PAK1", "2026", "ABCD", "0000", "ZZZZ"}) {
            if (Activation.validate(Activation.generate(seed))) valid++;
        }
        checkEq("8 seeds roundtrip", 8, valid);

        section("ResultCard formatting");
        checkEq("formatTime 8210", "8.21 s", ResultCard.formatTime(8210));
        checkEq("formatTimeShort 8210", "8.21", ResultCard.formatTimeShort(8210));
        checkEq("formatTime 0 → em dash", "—", ResultCard.formatTime(0));
        checkEq("formatTimeShort 0 → em dash", "—", ResultCard.formatTimeShort(0));
        checkEq("formatTime negative → em dash", "—", ResultCard.formatTime(-5));
        checkEq("formatTime 65432", "65.43 s", ResultCard.formatTime(65432));

        section("TransferServer multipart extraction");
        byte[] jpegPayload = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46, 0x49, 0x46, 0x00, 0x01, 0x11, 0x22, 0x33, (byte) 0xFF, (byte) 0xD9};
        String head = "--BOUND\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"car.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n";
        String tail = "\r\n--BOUND--\r\n";
        byte[] body = concat(head.getBytes(StandardCharsets.US_ASCII), jpegPayload, tail.getBytes(StandardCharsets.US_ASCII));
        byte[] extracted = TransferServer.extractImage(body, "multipart/form-data; boundary=BOUND");
        check("JPEG extracted", extracted != null && Arrays.equals(jpegPayload, extracted));
        byte[] pngPayload = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52, 0x01, 0x02, 0x49, 0x45, 0x4E, 0x44, (byte) 0xAE, 0x42, 0x60, (byte) 0x82};
        byte[] pngBody = concat(head.getBytes(StandardCharsets.US_ASCII), pngPayload, tail.getBytes(StandardCharsets.US_ASCII));
        byte[] extractedPng = TransferServer.extractImage(pngBody, "multipart/form-data; boundary=BOUND");
        check("PNG extracted", extractedPng != null && Arrays.equals(pngPayload, extractedPng));
        check("no image → null", TransferServer.extractImage("hello world".getBytes(StandardCharsets.US_ASCII), "multipart/form-data") == null);
        check("null body → null", TransferServer.extractImage(null, null) == null);

        section("QR encoder (matrices dumped for jsQR verification)");
        String transferUrl = "http://192.168.43.21:8765/";
        String[][] qrCases = {
                {"transfer", transferUrl},
                {"pair", "MEERU:482913"},
                {"short", "HELLO"},
                {"v1max", "http://10.0.0.5:8765/ABCDEF"},
                {"url_long", "http://192.168.100.254:8765/transfer?code=482913&from=meeru-headunit"}
        };
        StringBuilder manifest = new StringBuilder("[\n");
        boolean first = true;
        for (String[] qc : qrCases) {
            boolean[][] m = QrCode.encode(qc[1]);
            check("QR encode " + qc[0], m != null && m.length >= 21);
            if (m == null) continue;
            int n = m.length;
            check("QR square " + qc[0], m[0].length == n && (n - 17) % 4 == 0);
            // Finder pattern check at top-left: 7x7 ring
            check("QR finder TL " + qc[0], m[0][0] && m[0][6] && m[6][0] && !m[1][1] && m[3][3] && !m[0][7] && !m[7][0]);
            check("QR finder TR " + qc[0], m[0][n - 1] && m[0][n - 7] && m[6][n - 1] && m[6][n - 7] && !m[0][n - 8] && !m[1][n - 6] && m[3][n - 4]);
            check("QR finder BL " + qc[0], m[n - 1][0] && m[n - 7][0] && m[n - 1][6] && m[n - 7][6] && !m[n - 8][0] && !m[n - 6][1] && m[n - 4][3]);
            check("QR timing " + qc[0], m[6][8] && !m[6][9] && m[6][10]);
            check("QR dark module " + qc[0], m[n - 8][8]);
            String safe = qc[0];
            try (FileOutputStream fo = new FileOutputStream(new File(outDir, safe + ".txt"))) {
                fo.write(QrCode.matrixToString(m).getBytes(StandardCharsets.US_ASCII));
            }
            if (!first) manifest.append(",\n");
            first = false;
            manifest.append("  {\"name\":\"").append(safe).append("\",\"version\":").append((n - 17) / 4)
                    .append(",\"text\":\"").append(qc[1].replace("\"", "\\\"")).append("\"}");
        }
        manifest.append("\n]\n");
        try (FileOutputStream fo = new FileOutputStream(new File(outDir, "manifest.json"))) {
            fo.write(manifest.toString().getBytes(StandardCharsets.UTF_8));
        }
        check("QR too long → null", QrCode.encode(new String(new char[200]).replace('\0', 'A')) == null);
        System.out.println("  QR matrices written to " + outDir.getAbsolutePath());

        runV2Tests();

        System.out.println();
        System.out.println("RESULT: " + passed + " passed, " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    // ---------------------- v2: widgets, rituals, crop ----------------------

    static void runV2Tests() {
        section("Widget catalog (v2)");
        checkEq("9 widget ids", 9, WidgetCatalog.IDS.length);
        checkEq("9 widget names", 9, WidgetCatalog.NAMES.length);
        checkEq("9 widget titles", 9, WidgetCatalog.TITLES.length);
        checkEq("9 stage titles", 9, WidgetCatalog.STAGE_TITLES.length);
        checkEq("max 5 widgets", 5, WidgetCatalog.MAX_WIDGETS);
        checkEq("5 default widgets", 5, WidgetCatalog.DEFAULTS.length);
        check("defaults include weather", WidgetCatalog.contains(WidgetCatalog.DEFAULTS, "weather"));
        check("defaults include trip", WidgetCatalog.contains(WidgetCatalog.DEFAULTS, "trip"));
        for (String d : WidgetCatalog.DEFAULTS) check("default valid " + d, WidgetCatalog.isValid(d));
        check("obd: rpm", WidgetCatalog.isObdDependent("rpm"));
        check("obd: coolant", WidgetCatalog.isObdDependent("coolant"));
        check("obd: battery", WidgetCatalog.isObdDependent("battery"));
        check("obd: fuel", WidgetCatalog.isObdDependent("fuel"));
        check("not obd: speed", !WidgetCatalog.isObdDependent("speed"));
        check("not obd: weather", !WidgetCatalog.isObdDependent("weather"));
        check("not obd: trip", !WidgetCatalog.isObdDependent("trip"));
        check("not obd: date", !WidgetCatalog.isObdDependent("date"));
        check("not obd: gps", !WidgetCatalog.isObdDependent("gps"));
        check("picker name rpm", "Engine RPM".equals(WidgetCatalog.pickerName("rpm")));
        check("title weather", "WEATHER".equals(WidgetCatalog.title("weather")));
        check("stage title weather", "OUTSIDE".equals(WidgetCatalog.stageTitle("weather")));
        check("pickerName unknown passthrough", "x".equals(WidgetCatalog.pickerName("x")));

        checkEq("parse empty -> defaults", 5, WidgetCatalog.parse("").length);
        checkEq("parse null -> defaults", 5, WidgetCatalog.parse(null).length);
        checkEq("parse 6 valid caps at 5", 5, WidgetCatalog.parse("rpm,coolant,battery,fuel,speed,weather").length);
        String[] parsed = WidgetCatalog.parse("rpm, rpm , bogus, coolant");
        checkEq("parse dedupes + drops invalid", 2, parsed.length);
        checkEq("parse keeps first", "rpm", parsed[0]);
        checkEq("parse keeps second", "coolant", parsed[1]);

        String[] visOff = WidgetCatalog.visible(WidgetCatalog.DEFAULTS, false);
        checkEq("OBD off hides rpm/coolant/battery", 2, visOff.length);
        checkEq("OBD off keeps weather first", "weather", visOff[0]);
        checkEq("OBD off keeps trip second", "trip", visOff[1]);
        String[] visOn = WidgetCatalog.visible(WidgetCatalog.DEFAULTS, true);
        checkEq("OBD on shows all 5", 5, visOn.length);
        checkEq("visibleCount off", 2, WidgetCatalog.visibleCount(WidgetCatalog.DEFAULTS, false));
        checkEq("visible on unknown null", 0, WidgetCatalog.visible(null, true).length);
        checkEq("visible off empty", 0, WidgetCatalog.visible(new String[0], false).length);
        checkEq("visible off all-OBD -> empty", 0, WidgetCatalog.visible(new String[]{"rpm", "fuel"}, false).length);

        String[] four = {"rpm", "coolant", "battery", "weather"};
        String[] five = WidgetCatalog.add(four, "trip");
        checkEq("add -> 5", 5, five.length);
        checkEq("add appends at end", "trip", five[4]);
        checkEq("add when full unchanged", 5, WidgetCatalog.add(five, "speed").length);
        checkEq("add duplicate unchanged", 4, WidgetCatalog.add(four, "rpm").length);
        checkEq("add invalid unchanged", 4, WidgetCatalog.add(four, "bogus").length);
        String[] rem = WidgetCatalog.remove(five, "trip");
        checkEq("remove -> 4", 4, rem.length);
        check("remove drops id", !WidgetCatalog.contains(rem, "trip"));
        checkEq("remove missing unchanged len", 4, WidgetCatalog.remove(rem, "gps").length);
        String[] rep = WidgetCatalog.replace(four, "coolant", "gps");
        checkEq("replace keeps length", 4, rep.length);
        checkEq("replace keeps slot", "gps", rep[1]);
        check("replace removed old", !WidgetCatalog.contains(rep, "coolant"));
        String[] repDup = WidgetCatalog.replace(four, "rpm", "weather");
        checkEq("replace with existing removes old", 3, repDup.length);
        check("replace dup no weather duplicate", !WidgetCatalog.contains(repDup, "rpm"));
        checkEq("normalize empty -> defaults", 5, WidgetCatalog.normalize(new String[0]).length);
        checkEq("normalize caps", 5, WidgetCatalog.normalize(new String[]{"a", "rpm", "coolant", "battery", "fuel", "speed", "weather"}).length);
        checkEq("normalize drops invalid", 1, WidgetCatalog.normalize(new String[]{"nope", "date"}).length);
        checkEq("toCsv", "rpm,coolant", WidgetCatalog.toCsv(new String[]{"rpm", "coolant"}));
        checkEq("csv roundtrip", 2, WidgetCatalog.parse(WidgetCatalog.toCsv(new String[]{"rpm", "weather"})).length);

        section("Ritual text (v2)");
        checkEq("owner default", "Driver", RitualText.effectiveOwner(""));
        checkEq("owner null default", "Driver", RitualText.effectiveOwner(null));
        checkEq("owner trimmed", "Ali", RitualText.effectiveOwner("  Ali "));
        checkEq("airline default", "Honda Airlines", RitualText.effectiveAirline("   "));
        checkEq("template default", "Welcome to {airline}, {name}", RitualText.effectiveTemplate(null));
        checkEq("default welcome line", "Welcome to Honda Airlines, Saad",
                RitualText.welcomeLine(null, null, "Saad", "Civic"));
        checkEq("welcome placeholders", "Hi Saad, welcome to Honda Airlines! (Civic)",
                RitualText.welcomeLine("Hi {name}, welcome to {airline}! ({car})", "Honda Airlines", "Saad", "Civic"));
        checkEq("welcome {owner}", "Welcome aboard, Ali", RitualText.welcomeLine("Welcome aboard, {owner}", null, "Ali", ""));
        String speech = RitualText.welcomeSpeech("Honda Airlines", "Saad");
        check("speech has airline", speech.contains("Honda Airlines"));
        check("speech has owner", speech.contains("Saad"));
        check("speech seatbelt", speech.contains("seatbelt"));
        check("speech starts Welcome aboard", speech.startsWith("Welcome aboard "));
        checkEq("goodbye line", "Goodbye, Ali", RitualText.goodbyeLine("Ali"));
        checkEq("goodbye default owner", "Goodbye, Driver", RitualText.goodbyeLine(" "));
        check("goodbye speech", RitualText.goodbyeSpeech("Ali").contains("Goodbye, Ali"));
        checkEq("time 4", "Late night", RitualText.timeOfDay(4));
        checkEq("time 5", "Good morning", RitualText.timeOfDay(5));
        checkEq("time 11", "Good morning", RitualText.timeOfDay(11));
        checkEq("time 12", "Good afternoon", RitualText.timeOfDay(12));
        checkEq("time 16", "Good afternoon", RitualText.timeOfDay(16));
        checkEq("time 17", "Good evening", RitualText.timeOfDay(17));
        checkEq("time 23", "Good evening", RitualText.timeOfDay(23));
        checkEq("eyebrow evening", "GOOD EVENING · ALL SYSTEMS READY", RitualText.welcomeEyebrow(20));
        checkEq("eyebrow morning", "GOOD MORNING · ALL SYSTEMS READY", RitualText.welcomeEyebrow(8));
        checkEq("drive line", "TODAY'S DRIVE · 4 MIN · 3.9 KM", RitualText.driveLine(4 * 60000L, 3.9, true));
        checkEq("drive line under a minute", "TODAY'S DRIVE · <1 MIN · — KM", RitualText.driveLine(30000L, 0.0, false));
        checkEq("drive line rounds minutes", "TODAY'S DRIVE · 61 MIN · 12.3 KM", RitualText.driveLine(3600000L + 30000L, 12.34, true));
        checkEq("drive line hour", "TODAY'S DRIVE · 60 MIN · 0.0 KM", RitualText.driveLine(3600000L, 0.0, true));
        checkEq("place temp", "Islamabad · 28°", RitualText.placeTemp("Islamabad", 28.4f));
        checkEq("place temp unknown", "Islamabad · —°", RitualText.placeTemp("Islamabad", null));
        checkEq("place temp no city", "20°", RitualText.placeTemp("", 20f));

        section("Crop math (v2)");
        checkNear("crop aspect 820:366", 820.0 / 366.0, CropMath.ASPECT, 1e-6);
        checkEq("crop output width", 1600, CropMath.OUTPUT_WIDTH);
        checkEq("crop output height", 714, CropMath.OUTPUT_HEIGHT);
        checkNear("output keeps aspect", CropMath.ASPECT, CropMath.OUTPUT_WIDTH / (double) CropMath.OUTPUT_HEIGHT, 0.01);
        int[] outSize = CropMath.outputSize();
        check("outputSize w", outSize[0] == 1600);
        check("outputSize h", outSize[1] == 714);
        checkNear("minScale halves", 0.5, CropMath.minScale(820, 366, 1640, 732), 1e-6);
        checkNear("minScale portrait width", 2.05, CropMath.minScale(820, 366, 400, 800), 1e-6);
        checkNear("minScale landscape height", 366.0 / 300.0, CropMath.minScale(820, 366, 2000, 300), 1e-6);
        checkNear("minScale invalid", 1.0, CropMath.minScale(0, 366, 400, 800), 1e-6);
        checkNear("clampScale below", 0.5, CropMath.clampScale(0.1f, 0.5f, 8f), 1e-6);
        checkNear("clampScale above", 8f, CropMath.clampScale(100f, 0.5f, 8f), 1e-6);
        checkNear("clampScale NaN", 0.5, CropMath.clampScale(Float.NaN, 0.5f, 8f), 1e-6);
        checkNear("clampScale inside", 2.25, CropMath.clampScale(2.25f, 0.5f, 8f), 1e-6);

        // View 1000x500, crop window 100..900 x 67..433 (800x366), centre (500,250).
        checkNear("clampTx exact cover", 0f, CropMath.clampTx(0f, 400f, 2f, 100f, 900f, 500f), 1e-4);
        checkNear("clampTx upper", 400f, CropMath.clampTx(900f, 400f, 4f, 100f, 900f, 500f), 1e-4);
        checkNear("clampTx lower", -400f, CropMath.clampTx(-900f, 400f, 4f, 100f, 900f, 500f), 1e-4);
        checkNear("clampTx inside", 120f, CropMath.clampTx(120f, 400f, 4f, 100f, 900f, 500f), 1e-4);
        checkNear("clampTy exact cover", 0f, CropMath.clampTy(0f, 400f, 1f, 67f, 433f, 250f), 1e-4);
        checkNear("clampTy upper", 217f, CropMath.clampTy(999f, 400f, 2f, 67f, 433f, 250f), 1e-4);
        checkNear("clampTy lower", -217f, CropMath.clampTy(-999f, 400f, 2f, 67f, 433f, 250f), 1e-4);
        checkNear("bitmapLeft", 100f, CropMath.bitmapLeft(500f, 0f, 800f, 1f), 1e-4);
        checkNear("bitmapTop", 50f, CropMath.bitmapTop(250f, 0f, 400f, 1f), 1e-4);

        // 820x366 crop window (90..910 x 67..433) with an 820x366 bitmap at scale 1 fills it exactly.
        float[] sr = CropMath.sourceRect(500f, 250f, 0f, 0f, 1f, 820f, 366f, 90f, 67f, 910f, 433f);
        checkNear("sourceRect sx", 0f, sr[0], 1e-3);
        checkNear("sourceRect sy", 0f, sr[1], 1e-3);
        checkNear("sourceRect sw", 820f, sr[2], 1e-3);
        checkNear("sourceRect sh", 366f, sr[3], 1e-3);
        checkNear("sourceRect aspect matches", CropMath.ASPECT, sr[2] / sr[3], 1e-3);
        float[] sr2 = CropMath.sourceRect(500f, 250f, 0f, 0f, 2f, 820f, 366f, 90f, 67f, 910f, 433f);
        checkNear("zoomed sourceRect sx", 205f, sr2[0], 1e-3);
        checkNear("zoomed sourceRect sw", 410f, sr2[2], 1e-3);
        checkNear("zoomed sourceRect sh", 183f, sr2[3], 1e-3);
        checkNear("zoomed aspect matches", CropMath.ASPECT, sr2[2] / sr2[3], 1e-3);
        float[] clamped = CropMath.sourceRect(500f, 250f, -9999f, -9999f, 1f, 820f, 366f, 90f, 67f, 910f, 433f);
        check("sourceRect clamps x >= 0", clamped[0] >= 0f);
        check("sourceRect clamps y >= 0", clamped[1] >= 0f);
        check("sourceRect clamps inside w", clamped[0] + clamped[2] <= 820f + 1e-3f);
        check("sourceRect clamps inside h", clamped[1] + clamped[3] <= 366f + 1e-3f);

        checkNear("zoom around centre doubles offset", 20f, CropMath.zoomTx(10f, 2f, 1f, 500f, 500f), 1e-4);
        checkNear("zoom around focal point", 250f, CropMath.zoomTx(0f, 2f, 1f, 250f, 500f), 1e-4);
        checkNear("zoomTy", 30f, CropMath.zoomTy(15f, 4f, 2f, 0f, 0f), 1e-4);
        checkNear("zoom oldScale zero keeps tx", 7f, CropMath.zoomTx(7f, 2f, 0f, 10f, 0f), 1e-4);

        runV3Tests();
    }

    static void runV3Tests() {
        section("Brand logos (v3)");
        checkEq("27 brand ids", 27, BrandLogos.IDS.length);
        checkEq("27 brand labels", 27, BrandLogos.LABELS.length);
        Set<String> brandSet = new HashSet<>();
        for (String id : BrandLogos.IDS) {
            brandSet.add(id);
            check("brand id valid " + id, BrandLogos.isValidPref(id));
            check("brand id has label " + id, !BrandLogos.labelForBrand(id).isEmpty());
        }
        checkEq("brand ids distinct", 27, brandSet.size());
        check("meeru pref valid", BrandLogos.isValidPref(BrandLogos.MEERU));
        check("auto pref valid", BrandLogos.isValidPref(BrandLogos.AUTO));
        check("unknown pref invalid", !BrandLogos.isValidPref("not-a-brand"));
        checkEq("make mehran -> suzuki", "suzuki", BrandLogos.makeForVehicleId("mehran"));
        checkEq("make alto -> suzuki", "suzuki", BrandLogos.makeForVehicleId("alto"));
        checkEq("make corolla_xli -> toyota", "toyota", BrandLogos.makeForVehicleId("corolla_xli"));
        checkEq("make civic_x -> honda", "honda", BrandLogos.makeForVehicleId("civic_x"));
        checkEq("make sportage -> kia", "kia", BrandLogos.makeForVehicleId("sportage"));
        checkEq("make tucson -> hyundai", "hyundai", BrandLogos.makeForVehicleId("tucson"));
        checkEq("make mg_hs -> mg", "mg", BrandLogos.makeForVehicleId("mg_hs"));
        checkEq("resolve meeru", "", BrandLogos.resolve(BrandLogos.MEERU, "mehran"));
        checkEq("resolve explicit brand", "bmw", BrandLogos.resolve("bmw", "mehran"));
        checkEq("resolve auto uses car make", "suzuki", BrandLogos.resolve(BrandLogos.AUTO, "mehran"));
        checkEq("resolve unknown falls back to auto", "toyota", BrandLogos.resolve("junk", "corolla_xli"));
        checkEq("pref label meeru", "Meeru emblem", BrandLogos.prefLabel(BrandLogos.MEERU, "mehran"));
        checkEq("pref label auto with make", "Match my car \u00B7 Suzuki", BrandLogos.prefLabel(BrandLogos.AUTO, "mehran"));
        checkEq("pref label explicit", "Honda", BrandLogos.prefLabel("honda", "mehran"));

        section("Light spots (v3)");
        List<LightSpots.Spot> spots = new ArrayList<>();
        spots = LightSpots.add(spots, LightSpots.WHITE, 0.2f, 0.6f);
        spots = LightSpots.add(spots, LightSpots.WHITE, 0.3f, 0.6f);
        spots = LightSpots.add(spots, LightSpots.WHITE, 0.4f, 0.6f);
        checkEq("max 2 white spots", 2, LightSpots.count(spots, LightSpots.WHITE));
        spots = LightSpots.add(spots, LightSpots.RED, 0.75f, 0.55f);
        spots = LightSpots.add(spots, LightSpots.RED, -3f, 9f);
        checkEq("max 2 red spots", 2, LightSpots.count(spots, LightSpots.RED));
        checkEq("total spots 4", 4, spots.size());
        LightSpots.Spot clamped = spots.get(3);
        checkNear("clamp x low", 0f, clamped.x, 1e-6);
        checkNear("clamp y high", 1f, clamped.y, 1e-6);
        checkNear("clamp NaN -> 0.5", 0.5f, LightSpots.clamp01(Float.NaN), 1e-6);
        spots = LightSpots.remove(spots, 0);
        checkEq("remove drops one white", 1, LightSpots.count(spots, LightSpots.WHITE));
        checkEq("remove keeps reds", 2, LightSpots.count(spots, LightSpots.RED));
        checkEq("remove out of range unchanged", 3, LightSpots.remove(spots, 99).size());

        List<LightSpots.Spot> many = new ArrayList<>();
        for (int i = 0; i < 5; i++) many.add(new LightSpots.Spot(LightSpots.WHITE, 0.1f * i, 0.5f));
        for (int i = 0; i < 5; i++) many.add(new LightSpots.Spot(LightSpots.RED, 0.1f * i, 0.5f));
        checkEq("copy caps to 4", 4, LightSpots.copy(many).size());
        checkEq("copy keeps max 2 per kind", 2, LightSpots.count(LightSpots.copy(many), LightSpots.RED));
        checkEq("copy handles null", 0, LightSpots.copy(null).size());

        String encoded = LightSpots.encode(spots);
        List<LightSpots.Spot> decoded = LightSpots.parse(encoded);
        checkEq("encode/parse count", spots.size(), decoded.size());
        checkEq("encode/parse roundtrip", encoded, LightSpots.encode(decoded));
        checkEq("decode kind preserved", LightSpots.RED, decoded.get(decoded.size() - 1).kind);
        checkEq("parse null empty", 0, LightSpots.parse(null).size());
        checkEq("parse junk empty", 0, LightSpots.parse("nope;w:abc:0.2;r:1").size());
        checkEq("parse caps per kind", 2, LightSpots.count(LightSpots.parse("w:0.1:0.1;w:0.2:0.2;w:0.3:0.3;red:0.5:0.5"), LightSpots.WHITE));
        check("default white spot kind", LightSpots.defaultSpot(spots, LightSpots.WHITE).kind == LightSpots.WHITE);
        check("default white x varies by count", LightSpots.defaultSpot(spots, LightSpots.WHITE).x > 0.5f);
        check("default red spot kind", LightSpots.defaultSpot(spots, LightSpots.RED).kind == LightSpots.RED);

        check("lights on at night", LightSpots.lightsOn(true, -1));
        check("lights on at night even full brightness", LightSpots.lightsOn(true, 255));
        check("lights on brightness 0", LightSpots.lightsOn(false, 0));
        check("lights on brightness 127", LightSpots.lightsOn(false, 127));
        check("lights off brightness 128", !LightSpots.lightsOn(false, 128));
        check("lights off brightness 255", !LightSpots.lightsOn(false, 255));
        check("lights off unknown brightness in day", !LightSpots.lightsOn(false, -1));

        section("Trip math (v3)");
        checkNear("default fuel price", 1.10, TripMath.DEFAULT_FUEL_PRICE_PER_L, 1e-9);
        checkNear("default fuel average", 14.0, TripMath.DEFAULT_FUEL_AVERAGE_KML, 1e-9);
        checkNear("clamp price below zero -> default", 1.10, TripMath.clampPricePerL(-2), 1e-9);
        checkNear("clamp price NaN -> default", 1.10, TripMath.clampPricePerL(Double.NaN), 1e-9);
        checkNear("clamp price high", 1000.0, TripMath.clampPricePerL(99999), 1e-9);
        checkNear("clamp average zero -> default", 14.0, TripMath.clampAverageKmL(0), 1e-9);
        checkNear("clamp average negative -> default", 14.0, TripMath.clampAverageKmL(-5), 1e-9);
        checkNear("clamp average high", 200.0, TripMath.clampAverageKmL(5000), 1e-9);
        checkNear("fuel cost 140 km @14 km/L $1.10", 11.0, TripMath.fuelCost(140, 14, 1.10), 1e-6);
        checkNear("fuel cost 0 km", 0.0, TripMath.fuelCost(0, 14, 1.10), 1e-9);
        checkNear("fuel cost negative km", 0.0, TripMath.fuelCost(-3, 14, 1.10), 1e-9);
        checkNear("fuel cost zero average", 0.0, TripMath.fuelCost(10, 0, 1.10), 1e-9);
        checkEq("cost text $", "$11.00", TripMath.costText(140, 14, 1.10));
        checkEq("cost text cents", "$0.04", TripMath.costText(0.5, 14, 1.10));
        checkEq("km text", "12.3 km", TripMath.kmText(12.34));
        checkEq("km text zero", "0.0 km", TripMath.kmText(0));
        checkEq("km text negative -> 0", "0.0 km", TripMath.kmText(-4));
        checkEq("duration 0", "0m", TripMath.durationText(0));
        checkEq("duration seconds under a minute", "0m", TripMath.durationText(59000));
        checkEq("duration 1m", "1m", TripMath.durationText(60000));
        checkEq("duration 90m", "1:30", TripMath.durationText(90L * 60000L));
        checkEq("duration negative -> 0m", "0m", TripMath.durationText(-5000));
        checkEq("trip label A", "Trip A", TripMath.tripLabel(0));
        checkEq("trip label B", "Trip B", TripMath.tripLabel(1));
        checkEq("trip label other -> A", "Trip A", TripMath.tripLabel(7));

        section("Visualizer sensitivity (v3)");
        checkNear("viz min", 0.25, VisualizerMath.MIN, 1e-6);
        checkNear("viz max", 3.00, VisualizerMath.MAX, 1e-6);
        checkNear("viz step", 0.25, VisualizerMath.STEP, 1e-6);
        checkNear("viz default", 1.00, VisualizerMath.DEFAULT, 1e-6);
        checkEq("viz max progress", 11, VisualizerMath.maxProgress());
        checkEq("viz progress default", 3, VisualizerMath.toProgress(1.00f));
        checkEq("viz progress clamp low", 0, VisualizerMath.toProgress(0.01f));
        checkEq("viz progress clamp high", 11, VisualizerMath.toProgress(99f));
        checkNear("viz fromProgress 0", 0.25, VisualizerMath.fromProgress(0), 1e-6);
        checkNear("viz fromProgress 3", 1.00, VisualizerMath.fromProgress(3), 1e-6);
        checkNear("viz fromProgress 11", 3.00, VisualizerMath.fromProgress(11), 1e-6);
        checkNear("viz fromProgress clamps", 0.25, VisualizerMath.fromProgress(-4), 1e-6);
        for (int p = 0; p <= VisualizerMath.maxProgress(); p++) {
            checkNear("viz progress roundtrip " + p, p, VisualizerMath.toProgress(VisualizerMath.fromProgress(p)), 1e-6);
        }
        checkEq("viz label", "1.00\u00D7", VisualizerMath.label(1.00f));
        checkEq("viz label clamps", "3.00\u00D7", VisualizerMath.label(12f));
        checkEq("viz label NaN", "1.00\u00D7", VisualizerMath.label(Float.NaN));
        checkNear("viz clamp NaN", 1.00, VisualizerMath.clampSensitivity(Float.NaN), 1e-6);
        checkNear("viz apply doubles energy", 0.8, VisualizerMath.applyToEnergy(0.4f, 2.0f), 1e-6);
        checkNear("viz apply quarter", 0.1, VisualizerMath.applyToEnergy(0.4f, 0.25f), 1e-6);
        checkNear("viz apply negative energy -> 0", 0.0, VisualizerMath.applyToEnergy(-1f, 2f), 1e-9);
    }

    static int sum(int c) { return ((c >> 16) & 0xFF) + ((c >> 8) & 0xFF) + (c & 0xFF); }

    static byte[] concat(byte[] a, byte[] b, byte[] c) {
        byte[] out = new byte[a.length + b.length + c.length];
        System.arraycopy(a, 0, out, 0, a.length);
        System.arraycopy(b, 0, out, a.length, b.length);
        System.arraycopy(c, 0, out, a.length + b.length, c.length);
        return out;
    }

    static void section(String s) { System.out.println("== " + s); }
}
