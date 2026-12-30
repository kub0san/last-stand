package dev.laststand.core;

import java.util.Locale;

/** Perk colours as in Final Stand 2: Offense (red), Defense (blue), Utility (green), Monetary (yellow). */
public enum PerkCategory {
    OFFENSE("Offense"),
    DEFENSE("Defense"),
    UTILITY("Utility"),
    MONETARY("Monetary");

    public final String displayName;

    PerkCategory(String displayName) {
        this.displayName = displayName;
    }

    /** Parses a stored key. The legacy key ECONOMY (old profiles) maps to MONETARY. Returns null when unknown. */
    public static PerkCategory parse(String raw) {
        if (raw == null) return null;
        String key = raw.trim().toUpperCase(Locale.ROOT);
        if (key.equals("ECONOMY")) return MONETARY;
        try {
            return valueOf(key);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}