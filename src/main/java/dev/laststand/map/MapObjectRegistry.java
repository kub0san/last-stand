package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Runtime lookup index over a map's declared {@link MapObject}s (issue #48). The map
 * describes what exists and where; gameplay systems own the behavior and query this
 * registry by id, type or position. Rebuilt on every {@code Arena.bind}, so map
 * switches and regenerations never carry stale objects.
 */
public final class MapObjectRegistry {
    private final Map<String, MapObject> byId;
    private final Map<String, List<MapObject>> byType;
    private final Map<BlockPos, MapObject> at;

    public MapObjectRegistry(List<MapObject> objects) {
        Objects.requireNonNull(objects, "objects");
        Map<String, MapObject> ids = new HashMap<>();
        Map<String, List<MapObject>> types = new HashMap<>();
        Map<BlockPos, MapObject> positions = new HashMap<>();
        for (MapObject obj : objects) {
            MapObject prev = ids.put(obj.id(), obj);
            if (prev != null) throw new IllegalArgumentException("duplicate object id '" + obj.id() + "'");
            types.computeIfAbsent(obj.type().toLowerCase(java.util.Locale.ROOT), k -> new ArrayList<>()).add(obj);
            positions.put(obj.at(), obj);
        }
        types.values().forEach(l -> l.sort(java.util.Comparator.comparing(MapObject::id)));
        this.byId = Collections.unmodifiableMap(ids);
        this.byType = Collections.unmodifiableMap(types);
        this.at = Collections.unmodifiableMap(positions);
    }

    /** The object with this id, or null. */
    public MapObject byId(String id) {
        return id == null ? null : byId.get(id);
    }

    /** Every object of one gameplay-system type (case-insensitive), ordered by id; never null. */
    public List<MapObject> byType(String type) {
        if (type == null) return List.of();
        List<MapObject> out = byType.get(type.toLowerCase(java.util.Locale.ROOT));
        return out == null ? List.of() : Collections.unmodifiableList(out);
    }

    /** The object declared at this exact block position, or null. */
    public MapObject at(BlockPos pos) {
        return pos == null ? null : at.get(pos);
    }

    /** Number of declared objects. */
    public int size() { return byId.size(); }

    /** True when no objects are declared for this map. */
    public boolean isEmpty() { return byId.isEmpty(); }
}
