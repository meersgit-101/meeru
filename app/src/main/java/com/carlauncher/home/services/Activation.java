package com.carlauncher.home.services;

import java.util.Locale;

/**
 * Offline activation code check for Meeru.
 * Format: MEERU-XXXX-YYYY where YYYY is a 4-hex checksum derived from XXXX.
 * The matching generator lives in tools/meeru-activation.js (same algorithm).
 */
public class Activation {

    /** Compute the 4-hex checksum for a 4-character block (letters/digits, uppercase). */
    public static String checksum(String block) {
        String b = block.toUpperCase(Locale.US);
        int sum = 0;
        for (int i = 0; i < b.length(); i++) {
            sum += b.charAt(i) * (i + 3);
        }
        int v = ((sum * 37) + 0x5A3C) & 0xFFFF;
        return String.format(Locale.US, "%04X", v);
    }

    /** Generate a full activation code from a 4-character seed block. */
    public static String generate(String block) {
        String b = block.toUpperCase(Locale.US);
        return "MEERU-" + b + "-" + checksum(b);
    }

    /** Returns true when the entered code matches the offline checksum scheme. */
    public static boolean validate(String code) {
        if (code == null) return false;
        String c = code.toUpperCase(Locale.US).replace(" ", "").replace("_", "-");
        String[] parts = c.split("-");
        if (parts.length != 3) return false;
        if (!parts[0].equals("MEERU")) return false;
        if (!parts[1].matches("[A-Z0-9]{4}")) return false;
        if (!parts[2].matches("[0-9A-F]{4}")) return false;
        return checksum(parts[1]).equals(parts[2]);
    }
}
