package com.carlauncher.home.core;

import java.util.Locale;

/**
 * Car manufacturer brand marks offered for the startup welcome emblem.
 * "auto" matches the selected studio car's make; "meeru" keeps the default Meeru emblem.
 * Brand vector drawables live in res/drawable/brand_&lt;id&gt;.xml (Simple Icons paths, see About).
 */
public class BrandLogos {
    public static final String AUTO = "auto";
    public static final String MEERU = "meeru";

    public static final String[] IDS = {
            "toyota", "honda", "suzuki", "kia", "hyundai", "mg", "nissan", "mitsubishi",
            "mazda", "subaru", "ford", "chevrolet", "audi", "bmw", "volkswagen", "proton",
            "tesla", "renault", "fiat", "jeep", "volvo", "mini", "skoda", "opel",
            "dacia", "tata", "mahindra"
    };
    public static final String[] LABELS = {
            "Toyota", "Honda", "Suzuki", "Kia", "Hyundai", "MG", "Nissan", "Mitsubishi",
            "Mazda", "Subaru", "Ford", "Chevrolet", "Audi", "BMW", "Volkswagen", "Proton",
            "Tesla", "Renault", "Fiat", "Jeep", "Volvo", "MINI", "Skoda", "Opel",
            "Dacia", "Tata", "Mahindra"
    };

    private BrandLogos() {}

    public static boolean isBrand(String id) {
        if (id == null) return false;
        for (String s : IDS) if (s.equals(id)) return true;
        return false;
    }

    public static String labelForBrand(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) return LABELS[i];
        }
        return "";
    }

    public static boolean isValidPref(String id) {
        return AUTO.equals(id) || MEERU.equals(id) || isBrand(id);
    }

    /** Manufacturer id for a VehicleLibrary model id (falls back to matching the model name). */
    public static String makeForVehicleId(String vehicleId) {
        String id = vehicleId == null ? "" : vehicleId;
        switch (id) {
            case "mehran": case "alto": case "cultus": case "swift": case "wagonr":
            case "jimny": case "vitara": case "ravi": case "bolan":
                return "suzuki";
            case "aqua": case "vitz": case "corolla92": case "corolla02": case "corolla_xli":
            case "altis_grande": case "yaris": case "prius": case "landcruiser300":
            case "fortuner": case "prado": case "hilux":
                return "toyota";
            case "civic92": case "civic_reborn": case "city": case "civic_x": case "civic_xi":
            case "brv": case "hrv":
                return "honda";
            case "sportage":
                return "kia";
            case "tucson":
                return "hyundai";
            case "mg_hs":
                return "mg";
            default:
                break;
        }
        String name = VehicleLibrary.get(vehicleId).name.toLowerCase(Locale.US);
        if (name.contains("suzuki")) return "suzuki";
        if (name.contains("toyota") || name.contains("corolla") || name.contains("land cruiser")
                || name.contains("fortuner") || name.contains("prado") || name.contains("hilux")) return "toyota";
        if (name.contains("honda") || name.contains("civic")) return "honda";
        if (name.contains("kia")) return "kia";
        if (name.contains("hyundai")) return "hyundai";
        if (name.startsWith("mg ") || name.equals("mg")) return "mg";
        return "";
    }

    /**
     * Resolve the preference into a brand id to draw. Returns "" when the default Meeru emblem
     * should be shown instead.
     */
    public static String resolve(String pref, String vehicleId) {
        if (MEERU.equals(pref)) return "";
        if (isBrand(pref)) return pref;
        // "auto" (or anything unknown) matches the selected studio car
        return makeForVehicleId(vehicleId);
    }

    /** Label shown in pickers / settings for the current preference. */
    public static String prefLabel(String pref, String vehicleId) {
        if (MEERU.equals(pref)) return "Meeru emblem";
        if (isBrand(pref)) return labelForBrand(pref);
        String make = makeForVehicleId(vehicleId);
        String label = labelForBrand(make);
        return label.isEmpty() ? "Match my car" : "Match my car · " + label;
    }
}
