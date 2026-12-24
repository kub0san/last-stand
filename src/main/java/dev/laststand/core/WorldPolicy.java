package dev.laststand.core;

/** Small world-related helpers. (Map world lifecycle moved to map/MapWorldManager.) */
public final class WorldPolicy {
    /** True when leftover block coordinates stored from {@code stored} may be applied to {@code current}. */
    public static boolean leftoversBelongTo(String stored, String current) {
        // A legacy state.yml has no blocks-world: it belongs to whatever world is configured.
        return stored == null || stored.equals(current);
    }

    private WorldPolicy() {}
}
