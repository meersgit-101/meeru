package com.carlauncher.home.core;

/** Major Pakistani cities for weather, map card and sunset calculation (lat/lon in micro-degrees to avoid float drift). */
public class Cities {
    public static final String[] names = {
            "Islamabad", "Lahore", "Karachi", "Rawalpindi", "Faisalabad", "Multan",
            "Peshawar", "Quetta", "Sialkot", "Hyderabad", "Murree", "Gilgit"
    };
    // lat*1e6, lon*1e6
    private static final int[][] COORDS = {
            {33684400, 73047900}, // Islamabad
            {31520400, 74358700}, // Lahore
            {24860700, 67001100}, // Karachi
            {33565100, 73016900}, // Rawalpindi
            {31418000, 73079000}, // Faisalabad
            {30157500, 71524900}, // Multan
            {34015100, 71524900}, // Peshawar
            {30179800, 66975000}, // Quetta
            {32494500, 74522900}, // Sialkot
            {25396000, 68357800}, // Hyderabad
            {33907000, 73394300}, // Murree
            {35920800, 74314400}  // Gilgit
    };

    public static int[] coords(int index) {
        if (index < 0 || index >= COORDS.length) index = 0;
        return COORDS[index];
    }

    public static String name(int index) {
        if (index < 0 || index >= names.length) index = 0;
        return names[index];
    }
}
