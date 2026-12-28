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
        int maxAlive
) {
    public SpawnGroup {
        locations = List.copyOf(locations);
        zombieTypes = zombieTypes == null ? Set.of() : Set.copyOf(zombieTypes);
        modifiers = modifiers == null ? Set.of() : Set.copyOf(modifiers);
        minPlayers = minPlayers < 0 ? 0 : minPlayers;
        maxPlayers = maxPlayers < 0 ? Integer.MAX_VALUE : maxPlayers;
        maxAlive = maxAlive < 0 ? Integer.MAX_VALUE : maxAlive;
        if (minPlayers > maxPlayers) {
            throw new IllegalArgumentException("spawn group " + id + " minPlayers exceeds maxPlayers");
        }
        if (locations.isEmpty()) throw new IllegalArgumentException("spawn group " + id + " needs locations");
        if (radius < 0) throw new IllegalArgumentException("spawn group " + id + " radius must be >= 0");
        if (weight <= 0) throw new IllegalArgumentException("spawn group " + id + " weight must be > 0");
        if (fromNight < 1 || toNight < fromNight) {
            throw new IllegalArgumentException("spawn group " + id + " has invalid night range");
        }
        if (headroom < 1) throw new IllegalArgumentException("spawn group " + id + " headroom must be >= 1");
        if (maxRise < 0 || maxDrop < 0) {
            throw new IllegalArgumentException("spawn group " + id + " surface rise/drop must be >= 0");
        }
    }

    /** Convenience constructor with no player-count or per-group cap restrictions. */
    public SpawnGroup(String id, List<BlockPos> locations, int radius, int weight, boolean noBuildPad,
                     int fromNight, int toNight, Set<String> zombieTypes, Set<String> modifiers,
                     int headroom, int maxRise, int maxDrop, int tolerance) {
        this(id, locations, radius, weight, noBuildPad, fromNight, toNight, zombieTypes, modifiers,
                headroom, maxRise, maxDrop, tolerance, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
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
