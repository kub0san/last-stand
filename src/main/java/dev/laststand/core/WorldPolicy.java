package dev.laststand.core;

/** Decides which world the arena uses and whether the plugin owns it. Pure: no Bukkit. */
public final class WorldPolicy {
    public enum Decision { USE_EXISTING, CREATE, FAIL }

    /** The world name for a configured value: {@code auto} means the plugin-owned void world. */
    public static String worldName(String configured) {
        return isAuto(configured) ? "laststand" : configured;
    }

    public static Decision decide(String configured, boolean exists) {
        if (exists) return Decision.USE_EXISTING;
        return isAuto(configured) ? Decision.CREATE : Decision.FAIL;
    }

    /** True when the plugin owns the world and may lock it down: {@code auto}, but never the server's main world. */
    public static boolean owned(String configured, boolean mainWorld) {
        return isAuto(configured) && !mainWorld;
    }

    /** True when leftover block coordinates stored from {@code stored} may be applied to {@code current}. */
    public static boolean leftoversBelongTo(String stored, String current) {
        // A legacy state.yml has no blocks-world: it belongs to whatever world is configured.
        return stored == null || stored.equals(current);
    }

    private static boolean isAuto(String configured) {
        return configured != null && configured.equalsIgnoreCase("auto");
    }

    private WorldPolicy() {}
}
