package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.List;
import java.util.Set;

/** Weighted zombie spawn group loaded from map.yml. */
public record SpawnGroup(
        String id,
        List<BlockPos> locations,
        int radius,
        int weight,
        boolean noBuildPad,
        int fromNight,
        int toNight,
        Set<String> zombieTypes,
        Set<String> modifiers,
        int headroom,
        int maxRise,
        int maxDrop,
        int tolerance,
        int minPlayers,
        int maxPlayers,
        int maxAlive,
        String path
) {
    /** Scatter radius cap: keeps randomization arithmetic and bounds checks overflow-safe (#133). */
    public static final int MAX_RADIUS = 256;
    /** Weight cap: weighted selection sums weights in an int and must not overflow (#139). */
    public static final int MAX_WEIGHT = 10_000;

    public SpawnGroup {
        locations = List.copyOf(locations);
        zombieTypes = zombieTypes == null ? Set.of() : Set.copyOf(zombieTypes);
        modifiers = modifiers == null ? Set.of() : Set.copyOf(modifiers);
        path = path == null ? "" : path.trim();
        minPlayers = minPlayers < 0 ? 0 : minPlayers;
        maxPlayers = maxPlayers < 0 ? Integer.MAX_VALUE : maxPlayers;
        maxAlive = maxAlive < 0 ? Integer.MAX_VALUE : maxAlive;
        if (minPlayers > maxPlayers) {
            throw new IllegalArgumentException("spawn group " + id + " minPlayers exceeds maxPlayers");
        }
        if (locations.isEmpty()) throw new IllegalArgumentException("spawn group " + id + " needs locations");
        if (radius < 0 || radius > MAX_RADIUS) {
            throw new IllegalArgumentException("spawn group " + id + " radius must be between 0 and " + MAX_RADIUS);
        }
        if (weight <= 0 || weight > MAX_WEIGHT) {
            throw new IllegalArgumentException("spawn group " + id + " weight must be between 1 and " + MAX_WEIGHT);
        }
        if (fromNight < 1 || toNight < fromNight) {
            throw new IllegalArgumentException("spawn group " + id + " has invalid night range");
        }
        if (headroom < 1) throw new IllegalArgumentException("spawn group " + id + " headroom must be >= 1");
        if (maxRise < 0 || maxDrop < 0) {
            throw new IllegalArgumentException("spawn group " + id + " surface rise/drop must be >= 0");
        }
    }

    /** Convenience constructor without a path binding. */
    public SpawnGroup(String id, List<BlockPos> locations, int radius, int weight, boolean noBuildPad,
                      int fromNight, int toNight, Set<String> zombieTypes, Set<String> modifiers,
                      int headroom, int maxRise, int maxDrop, int tolerance,
                      int minPlayers, int maxPlayers, int maxAlive) {
        this(id, locations, radius, weight, noBuildPad, fromNight, toNight, zombieTypes, modifiers,
                headroom, maxRise, maxDrop, tolerance, minPlayers, maxPlayers, maxAlive, "");
    }

    /** Convenience constructor with no player-count, cap or path restrictions. */
    public SpawnGroup(String id, List<BlockPos> locations, int radius, int weight, boolean noBuildPad,
                     int fromNight, int toNight, Set<String> zombieTypes, Set<String> modifiers,
                     int headroom, int maxRise, int maxDrop, int tolerance) {
        this(id, locations, radius, weight, noBuildPad, fromNight, toNight, zombieTypes, modifiers,
                headroom, maxRise, maxDrop, tolerance, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, "");
    }

    /** @return true when this group may spawn given the current player count and live-group zombies. */
    public boolean eligible(int players, int groupAlive) {
        if (players >= 0 && (players < minPlayers || players > maxPlayers)) return false;
        return groupAlive < maxAlive;
    }

    public boolean active(int night, String modifier, String zombieType) {
        if (night < fromNight || night > toNight) return false;
        if (modifiers.isEmpty() || !modifiers.contains(modifier)) return false;
        return zombieTypes.isEmpty() || zombieTypes.contains(zombieType);
    }
}
