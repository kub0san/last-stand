package dev.laststand.core;

import java.util.List;
import java.util.Random;

/**
 * Pure proximity-aware ambience selection (issue #50): given the map's ambient sound
 * keys, emit points and range, decide what a player at a position hears. No Bukkit
 * types; the scheduling/playing lives in {@code AmbientSoundTask}.
 */
public final class AmbientRules {
    private AmbientRules() {}

    /**
     * Picks an ambient sound for one listener position, or null when out of range of
     * every emit point.
     *
     * @param sounds      ambient sound keys from map.yml; empty means no ambience
     * @param emitPoints  positions the ambience radiates from (object locations, or the
     *                    bounds center when the map declares no objects)
     * @param range       block radius around an emit point where the ambience is audible
     * @param listener    the listener's block position
     * @param random      source of randomness for the pick
     * @return a sound key, or null when the listener hears nothing
     */
    public static String pick(List<String> sounds, List<BlockPos> emitPoints, int range,
                              BlockPos listener, Random random) {
        if (sounds == null || sounds.isEmpty() || emitPoints == null || emitPoints.isEmpty()
                || range <= 0 || listener == null || random == null) return null;
        boolean inRange = false;
        for (BlockPos p : emitPoints) {
            if (p == null) continue;
            // Square distance on the horizontal plane plus a vertical tolerance: ambience
            // should not die just because the listener is a few blocks above or below.
            int dx = p.x() - listener.x();
            int dz = p.z() - listener.z();
            int dy = Math.abs(p.y() - listener.y());
            if ((long) dx * dx + (long) dz * dz <= (long) range * range && dy <= range) {
                inRange = true;
                break;
            }
        }
        if (!inRange) return null;
        return sounds.get(random.nextInt(sounds.size()));
    }
}
