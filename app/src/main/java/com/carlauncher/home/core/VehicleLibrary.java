package com.carlauncher.home.core;

import java.util.ArrayList;
import java.util.List;

/** 31 studio-lit vehicles common on Pakistani roads + studio paints, rims and province plates. */
public class VehicleLibrary {

    public static final int[] PAINTS = {
            0xFF101216, // Obsidian Black
            0xFFEDEFF2, // Pearl White
            0xFFD61F2C, // Racing Red
            0xFF122B5C, // Midnight Blue
            0xFFB8C0CA, // Solar Silver
            0xFF4A5058, // Gunmetal Grey
            0xFF0F5C3A, // Emerald Green
            0xFFE0621A, // Sunset Orange
            0xFF4B2A7B, // Royal Purple
            0xFFC9B28B, // Desert Beige
            0xFF1E8FA8, // Ice Cyan
            0xFF7A5A32  // Bronze
    };
    public static final String[] PAINT_NAMES = {
            "Obsidian Black", "Pearl White", "Racing Red", "Midnight Blue", "Solar Silver", "Gunmetal Grey",
            "Emerald Green", "Sunset Orange", "Royal Purple", "Desert Beige", "Ice Cyan", "Bronze"
    };
    public static final String[] RIM_NAMES = {"Sport Alloy", "Mesh Spoke", "Black Steel"};

    public static final int[] PLATE_BG = {0xFF0B6B3A, 0xFF14488C, 0xFFF2C200, 0xFF3A3F47};
    public static final int[] PLATE_FG = {0xFFFFFFFF, 0xFFFFFFFF, 0xFF111111, 0xFFFFFFFF};
    public static final String[] PLATE_PROVINCE = {"Punjab", "Islamabad", "Sindh", "KPK"};

    private static final List<Vehicle> ALL = new ArrayList<>();

    static {
        int WHITE = 0xFFEDEFF2, BLACK = 0xFF101216, RED = 0xFFD61F2C, BLUE = 0xFF122B5C,
                SILVER = 0xFFB8C0CA, GREY = 0xFF4A5058, GREEN = 0xFF0F5C3A, ORANGE = 0xFFE0621A,
                PURPLE = 0xFF4B2A7B, BEIGE = 0xFFC9B28B, CYAN = 0xFF1E8FA8, BRONZE = 0xFF7A5A32;

        // --- Hatchbacks ---
        add("mehran", "Suzuki Mehran", "1989–2019", "The nation's first car", Vehicle.Body.HATCHBACK, WHITE, 0.92f, 0.96f, 13f, false, false, false, false);
        add("alto", "Suzuki Alto", "8th Gen · 2019+", "Compact city runabout", Vehicle.Body.HATCHBACK, SILVER, 0.94f, 0.98f, 15f, false, false, false, false);
        add("cultus", "Suzuki Cultus", "2021+", "Glide through traffic", Vehicle.Body.HATCHBACK, RED, 0.98f, 1.00f, 15f, false, false, false, false);
        add("swift", "Suzuki Swift", "2022+", "Hot hatch spirit", Vehicle.Body.HATCHBACK, RED, 0.98f, 1.00f, 15f, true, false, false, true);
        add("wagonr", "Suzuki Wagon R", "2014+", "Tall-boy practicality", Vehicle.Body.HATCHBACK, SILVER, 0.95f, 1.10f, 15f, false, false, false, false);
        add("aqua", "Toyota Aqua", "2012+", "Hybrid city glide", Vehicle.Body.HATCHBACK, CYAN, 0.98f, 1.02f, 15f, false, false, false, false);
        add("vitz", "Toyota Vitz", "2011+", "Urban compact icon", Vehicle.Body.HATCHBACK, WHITE, 0.95f, 1.00f, 14f, false, false, false, false);

        // --- Sedans ---
        add("corolla92", "Toyota Corolla '92", "8th Gen · 1992", "Timeless Pakistani classic", Vehicle.Body.SEDAN, BEIGE, 0.98f, 0.96f, 15f, false, false, false, false);
        add("civic92", "Civic '92 EG", "5th Gen · 1992", "Street-legal legend", Vehicle.Body.SEDAN, RED, 0.96f, 0.92f, 12f, true, false, false, true);
        add("corolla02", "Corolla '02", "9th Gen · 2002", "The people's sedan", Vehicle.Body.SEDAN, SILVER, 0.99f, 0.98f, 15f, false, false, false, false);
        add("civic_reborn", "Civic Reborn", "8th Gen · 2006", "The enthusiast's favourite", Vehicle.Body.SEDAN, BLACK, 1.00f, 0.95f, 12f, true, false, false, true);
        add("corolla_xli", "Corolla XLI / GLi", "11th Gen · 2014", "Resale king comfort", Vehicle.Body.SEDAN, WHITE, 1.02f, 1.00f, 16f, false, false, false, false);
        add("altis_grande", "Corolla Altis Grande", "12th Gen · 2017", "Executive presence", Vehicle.Body.SEDAN, GREY, 1.03f, 1.01f, 16f, false, false, false, false);
        add("city", "Honda City", "5th Gen · 2021", "Refined city sedan", Vehicle.Body.SEDAN, BLUE, 1.01f, 1.00f, 16f, false, false, false, false);
        add("civic_x", "Honda Civic X", "10th Gen · 2016", "Fastback future", Vehicle.Body.LIFTBACK, RED, 1.04f, 0.94f, 12f, true, false, false, true);
        add("civic_xi", "Honda Civic XI", "11th Gen · 2022", "Sharp modern tourer", Vehicle.Body.SEDAN, WHITE, 1.05f, 0.96f, 13f, false, false, false, true);
        add("yaris", "Toyota Yaris", "2020+", "Clean ASEAN lines", Vehicle.Body.SEDAN, BLUE, 1.00f, 1.00f, 16f, false, false, false, false);
        add("prius", "Toyota Prius", "4th Gen · 2016", "Hybrid wedge silhouette", Vehicle.Body.LIFTBACK, WHITE, 1.02f, 0.94f, 13f, false, false, false, false);

        // --- SUVs & Crossovers ---
        add("landcruiser300", "Land Cruiser 300", "2022+", "Desert royalty", Vehicle.Body.SUV, WHITE, 1.06f, 1.16f, 26f, false, true, false, false);
        add("fortuner", "Fortuner Legender", "2021+", "Command every road", Vehicle.Body.SUV, BLACK, 1.03f, 1.14f, 25f, false, true, false, false);
        add("prado", "Prado TX", "2010+", "Adventure staple", Vehicle.Body.SUV, BEIGE, 1.01f, 1.15f, 26f, false, true, true, false);
        add("brv", "Honda BR-V", "2017+", "Seven-seat family SUV", Vehicle.Body.CROSSOVER, SILVER, 1.01f, 1.10f, 22f, false, true, false, false);
        add("hrv", "Honda HR-V", "2016+", "Coupe crossover flair", Vehicle.Body.CROSSOVER, RED, 0.99f, 1.06f, 20f, false, false, false, false);
        add("sportage", "Kia Sportage", "2022+", "Bold tiger-nose SUV", Vehicle.Body.CROSSOVER, GREY, 1.03f, 1.11f, 21f, true, true, false, false);
        add("jimny", "Suzuki Jimny", "2019+", "Pocket off-roader", Vehicle.Body.SUV, GREEN, 0.84f, 1.06f, 26f, false, false, true, false);
        add("vitara", "Suzuki Vitara", "2016+", "City-slick crossover", Vehicle.Body.CROSSOVER, ORANGE, 0.96f, 1.04f, 20f, false, true, false, false);
        add("tucson", "Hyundai Tucson", "2021+", "Parametric jewel lines", Vehicle.Body.CROSSOVER, SILVER, 1.02f, 1.10f, 21f, false, true, false, false);
        add("mg_hs", "MG HS", "2021+", "Loaded modern SUV", Vehicle.Body.CROSSOVER, BLUE, 1.02f, 1.11f, 21f, false, true, false, false);

        // --- Pickups & Vans ---
        add("hilux", "Hilux Revo", "2016+", "Unbreakable workhorse", Vehicle.Body.PICKUP, WHITE, 1.06f, 1.15f, 27f, false, true, false, false);
        add("ravi", "Suzuki Ravi", "1990+", "Mini pickup hero", Vehicle.Body.PICKUP, WHITE, 0.88f, 1.06f, 20f, false, false, false, false);
        add("bolan", "Suzuki Bolan", "1990+", "Family microvan icon", Vehicle.Body.VAN, WHITE, 0.90f, 1.14f, 17f, false, false, false, false);
    }

    private static void add(String id, String name, String years, String tagline, Vehicle.Body body, int color,
                            float len, float hgt, float clr, boolean spoiler, boolean rails, boolean spare, boolean sporty) {
        ALL.add(new Vehicle(id, name, years, tagline, body, color, len, hgt, clr, spoiler, rails, spare, sporty));
    }

    public static List<Vehicle> all() { return ALL; }

    public static Vehicle get(String id) {
        for (Vehicle v : ALL) {
            if (v.id.equals(id)) return v;
        }
        return ALL.get(0);
    }

    public static int count() { return ALL.size(); }
}
