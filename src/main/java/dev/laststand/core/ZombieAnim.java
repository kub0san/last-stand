package dev.laststand.core;

import java.util.Locale;
import java.util.Set;

/** Pure zombie animation choices. No Bukkit types. */
public final class ZombieAnim {
    /** Animations that loop. Every other animation plays once and locomotion resumes after it. */
    private static final Set<String> LOOPING = Set.of("idle", "walk", "climb");

    /** Blocks moved in one sample period (2 ticks) before a zombie counts as walking. */
    public static final double MOVE_THRESHOLD = 0.05;
    /** Vertical blocks moved in one sample period before a climber counts as climbing. */
    public static final double CLIMB_THRESHOLD = 0.04;

    private ZombieAnim() {}

    /** Model name for a ZombieType name, e.g. WALKER -> zombie_walker. Matches the .bbmodel file name. */
    public static String modelName(String typeName) {
        return "zombie_" + typeName.toLowerCase(Locale.ROOT);
    }

    /** The locomotion animation for one sample period. */
    public static String locomotion(double horizontalMoved, double verticalMoved, boolean climber) {
        if (climber && Math.abs(verticalMoved) > CLIMB_THRESHOLD) return "climb";
        return horizontalMoved > MOVE_THRESHOLD ? "walk" : "idle";
    }

    public static boolean loops(String animation) {
        return LOOPING.contains(animation);
    }

    /**
     * Picks the corpse animation for a death cause. Accepts our custom source tags
     * ({@code BURN}, {@code EXPLODE}) and Bukkit {@code DamageCause} names; anything else
     * falls back to the generic {@code death} topple.
     */
    public static String deathAnimation(String cause) {
        if (cause == null) return "death";
        return switch (cause.trim().toUpperCase(Locale.ROOT)) {
            case "BURN", "FIRE", "FIRE_TICK", "LAVA", "HOT_FLOOR", "MELTING", "CAMPFIRE" -> "death_burn";
            case "EXPLODE", "EXPLOSION", "ENTITY_EXPLOSION", "BLOCK_EXPLOSION" -> "death_explode";
            default -> "death";
        };
    }
}
