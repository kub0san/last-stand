package dev.laststand.core;

/** Stable category identifiers, independent of display names. */
public enum ShopCategory {
    BASE("Base"),
    GUNS("Guns"),
    UTILITIES("Utilities"),
    MEDICINE("Medicine");

    public final String displayName;

    ShopCategory(String displayName) {
        this.displayName = displayName;
    }
}