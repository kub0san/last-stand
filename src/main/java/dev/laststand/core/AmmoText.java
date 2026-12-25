package dev.laststand.core;

/** Wording of the ammo box sign. */
public final class AmmoText {
    private AmmoText() {}

    public static final int BAR = 20;

    public static String count(int units, int capacity) { return units + " / " + capacity; }

    public static String used(int used) { return used + " used"; }

    /** Lit segments; any ammo at all lights at least one. */
    public static int lit(double fraction) {
        if (fraction <= 0) return 0;
        return Math.clamp((int) Math.ceil(fraction * BAR - 1e-9), 1, BAR);
    }
}
