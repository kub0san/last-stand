package dev.laststand.map;

import dev.laststand.core.Cuboid;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Descriptive region metadata for a map. Regions carry no gameplay behavior by themselves;
 * they group map coordinates by tags/properties for later systems (spawns, edits, etc.).
 *
 * @param id        unique region id
 * @param bounds    inclusive cuboid bounds
 * @param tags      descriptive tags (e.g. "zone", "lane"); may be empty
 * @param properties optional key/value string properties; keys must be non-blank and unique
 */
public record MapRegion(String id, Cuboid bounds, Set<String> tags, Map<String, String> properties) {
    public MapRegion {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("region id must not be blank");
        Objects.requireNonNull(bounds, "bounds");
        tags = Set.copyOf(Objects.requireNonNull(tags, "tags"));
        properties = Map.copyOf(Objects.requireNonNull(properties, "properties"));
        properties.keySet().forEach(k -> {
            if (k == null || k.isBlank()) throw new IllegalArgumentException("region property keys must be non-blank");
        });
    }

    public static MapRegion of(String id, Cuboid bounds, Set<String> tags, Map<String, String> properties) {
        return new MapRegion(id, bounds, tags, properties);
    }

    /** @return true when {@code point} lies within this region (inclusive bounds). */
    public boolean contains(dev.laststand.core.BlockPos point) {
        return bounds.contains(point);
    }
}