package dev.laststand.core;

import java.util.Locale;
import java.util.Random;

/** How players are assigned to a map's configured player spawn points. */
public enum PlayerSpawnStrategy {
    /** Hand players to spawn points in turn: nobody shares a point until every point is used. */
    SPREAD,
    /** Pick a random spawn point independently for each player. */
    RANDOM;

    /** Parses a map.yml strategy name; blank defaults to {@link #SPREAD}, unknown names are rejected. */
    public static PlayerSpawnStrategy parse(String raw) {
        if (raw == null || raw.isBlank()) return SPREAD;
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "spread" -> SPREAD;
            case "random" -> RANDOM;
            default -> throw new IllegalArgumentException(
                    "Unknown player spawn strategy '" + raw + "' (use spread or random)");
        };
    }

    /**
     * Returns the spawn point index for each player, in the order given.
     * With {@code SPREAD} indices cycle through 0..spawnCount-1 so players are spread out
     * before any point is reused; with {@code RANDOM} each index is drawn from {@code random}.
     */
    public int[] assign(int spawnCount, int playerCount, Random random) {
        if (spawnCount < 1) throw new IllegalArgumentException("spawnCount must be >= 1");
        if (playerCount < 0) throw new IllegalArgumentException("playerCount must be >= 0");
        if (this == RANDOM && random == null) throw new IllegalArgumentException("random is required for RANDOM");
        int[] out = new int[playerCount];
        for (int i = 0; i < playerCount; i++) {
            out[i] = this == SPREAD ? i % spawnCount : random.nextInt(spawnCount);
        }
        return out;
    }
}
