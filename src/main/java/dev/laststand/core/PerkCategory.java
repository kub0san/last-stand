package dev.laststand.core;

/** Stable perk category identifiers, independent of display names. */
public enum PerkCategory {
    OFFENSE("Offense"),
    DEFENSE("Defense"),
    ECONOMY("Economy");

    public final String displayName;

    PerkCategory(String displayName) {
        this.displayName = displayName;
    }
}