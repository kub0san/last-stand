package dev.laststand.map;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Per-map environmental/atmosphere settings declared under {@code environment:} in map.yml.
 * Pure data only: world state is applied after {@link MapWorldManager#lockDown}, and visual/audio
 * effects remain separate from the world lifecycle. The match's day/night clock still drives sky
 * time; {@link #timeOffset()} shifts it so a map can change its lighting without taking over time.
 *
 * @param timeOffset     ticks added to the match sky clock (0..23999; 0 = no shift)
 * @param weather        fixed weather applied on world bind
 * @param fog            optional visual/atmosphere effect identifier, or null for the match default
 * @param ambientSounds  optional ambient sound keys for a proximity-aware ambience system
 * @param ambientRange   block radius used by proximity-aware ambience
 */
public record MapEnvironment(int timeOffset, Weather weather, String fog,
                             List<String> ambientSounds, int ambientRange) {
    public enum Weather { CLEAR, RAIN, THUNDER }

    public static final int DEFAULT_AMBIENT_RANGE = 32;

    public MapEnvironment {
        if (timeOffset < 0 || timeOffset >= 24000) {
            throw new IllegalArgumentException("environment.time-offset must be in 0..23999");
        }
        if (weather == null) weather = Weather.CLEAR;
        String trimmedFog = fog == null ? null : fog.trim();
        fog = trimmedFog == null || trimmedFog.isEmpty() ? null : trimmedFog;
        List<String> sounds = new ArrayList<>();
        if (ambientSounds != null) {
            for (String s : ambientSounds) {
                if (s == null) continue;
                String key = s.trim();
                if (!key.isEmpty()) sounds.add(key);
            }
        }
        ambientSounds = List.copyOf(sounds);
        if (ambientRange < 1) throw new IllegalArgumentException("environment.ambient-range must be >= 1");
    }

    public static MapEnvironment defaults() {
        return new MapEnvironment(0, Weather.CLEAR, null, List.of(), DEFAULT_AMBIENT_RANGE);
    }

    public boolean hasTimeOffset() { return timeOffset != 0; }
}
