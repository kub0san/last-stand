package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Pure YAML edits for map authoring commands. No Bukkit world access.
 *
 * <p><b>Full-rewrite policy:</b> edits are applied to parsed YAML and serialized with
 * {@link YamlConfiguration#saveToString()}, so comments and original formatting are not
 * preserved. Callers must validate the result before replacing {@code map.yml} on disk.
 */
public final class MapEditor {
    private MapEditor() {}

    public static String setCore(String yaml, BlockPos at) {
        YamlConfiguration cfg = load(yaml);
        Object objectives = cfg.get("objectives");
        if (objectives instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> firstRaw) {
            // List-form objectives (multi-objective): dotted paths cannot mutate a list element and
            // cfg.set("objectives.core.at", ...) would replace the whole list with a legacy section,
            // deleting every objective except core. Rewrite element 0 in place and replace the list.
            Map<String, Object> first = new LinkedHashMap<>();
            firstRaw.forEach((k, v) -> first.put(String.valueOf(k), v));
            first.put("at", coords(at));
            List<Object> updated = new ArrayList<>(list);
            updated.set(0, first);
            cfg.set("objectives", updated);
        } else {
            // Legacy single-objective section form.
            cfg.set("objectives.core.at", coords(at));
        }
        return save(cfg);
    }

    /**
     * Sets the legacy {@code objectives.ammo-box} position/facing. List-form objectives cannot
     * carry the legacy ammo-box key (the loader treats them as an either/or form); for those maps
     * the ammo box is derived as core+3, so refuse with guidance instead of writing an unreadable mix.
     */
    public static String setAmmo(String yaml, BlockPos at, float yaw) {
        YamlConfiguration cfg = load(yaml);
        if (cfg.get("objectives") instanceof List<?>) {
            throw new IllegalArgumentException("This map uses list-form objectives; its ammo-box position is "
                    + "derived from the core (core+3). Move the core, or use the legacy objectives.core/ammo-box form.");
        }
        cfg.set("objectives.ammo-box.at", coords(at));
        cfg.set("objectives.ammo-box.yaw", yaw);
        return save(cfg);
    }

    /** Appends a player spawn, migrating legacy list/single-spawn forms into the map form. */
    public static String addSpawn(String yaml, BlockPos at, float yaw, float pitch) {
        YamlConfiguration cfg = load(yaml);
        List<Object> spawns = readSpawns(cfg);
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("at", coords(at));
        entry.put("yaw", yaw);
        entry.put("pitch", pitch);
        spawns.add(entry);
        cfg.set("player-spawns", spawnMap(cfg, spawns));
        cfg.set("player-spawn", null);
        return save(cfg);
    }

    /** Removes a player spawn by 0-based index; refuses to remove the last spawn. */
    public static String removeSpawn(String yaml, int index) {
        YamlConfiguration cfg = load(yaml);
        List<Object> spawns = readSpawns(cfg);
        if (index < 0 || index >= spawns.size()) {
            throw new IllegalArgumentException("spawn index " + index + " out of range (0.." + (spawns.size() - 1) + ")");
        }
        if (spawns.size() == 1) throw new IllegalArgumentException("cannot remove the only player spawn");
        spawns.remove(index);
        cfg.set("player-spawns", spawnMap(cfg, spawns));
        cfg.set("player-spawn", null);
        return save(cfg);
    }

    /** Appends a descriptive region to the {@code regions:} list. */
    public static String addRegion(String yaml, MapRegion region) {
        YamlConfiguration cfg = load(yaml);
        List<Map<?, ?>> regions = new ArrayList<>(cfg.getMapList("regions"));
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", region.id());
        entry.put("min", coords(region.bounds().min()));
        entry.put("max", coords(region.bounds().max()));
        if (!region.tags().isEmpty()) entry.put("tags", new ArrayList<>(region.tags()));
        if (!region.properties().isEmpty()) entry.put("properties", new LinkedHashMap<>(region.properties()));
        regions.add(entry);
        cfg.set("regions", regions);
        return save(cfg);
    }

    /** Removes a region by id; throws when no region has that id. */
    public static String removeRegion(String yaml, String regionId) {
        YamlConfiguration cfg = load(yaml);
        List<Map<?, ?>> regions = new ArrayList<>();
        boolean found = false;
        for (Map<?, ?> m : cfg.getMapList("regions")) {
            if (regionId.equalsIgnoreCase(String.valueOf(m.get("id")))) found = true;
            else regions.add(m);
        }
        if (!found) throw new IllegalArgumentException("unknown region: " + regionId);
        cfg.set("regions", regions);
        return save(cfg);
    }

    /** Replaces the top-level {@code bounds} with a single cuboid in the canonical list form. */
    public static String setBounds(String yaml, Cuboid bounds) {
        YamlConfiguration cfg = load(yaml);
        Map<String, Object> box = new LinkedHashMap<>();
        box.put("min", coords(bounds.min()));
        box.put("max", coords(bounds.max()));
        cfg.set("bounds", List.of(box));
        return save(cfg);
    }

    /** Appends an explicit {@code no-build} cuboid (additive with the automatic spawn pads). */
    public static String addNoBuild(String yaml, Cuboid box) {
        YamlConfiguration cfg = load(yaml);
        List<Object> entries = new ArrayList<>(cfg.getMapList("no-build"));
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("min", coords(box.min()));
        entry.put("max", coords(box.max()));
        entries.add(entry);
        cfg.set("no-build", entries);
        return save(cfg);
    }

    /**
     * Appends a zombie spawn group at the given position with explicit id, weight and radius
     * (issue #52). Legacy {@code spawns:} maps are migrated into the modern {@code spawn-groups:}
     * list form first, preserving each entry's position/radius so nothing is silently dropped;
     * group defaults (surface, modifiers, night window) match the parser's.
     */
    public static String addSpawnGroup(String yaml, String groupId, BlockPos at, int weight, int radius) {
        YamlConfiguration cfg = load(yaml);
        List<Map<String, Object>> groups = readSpawnGroupsForEdit(cfg);
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("id", groupId);
        entry.put("locations", List.of(coords(at)));
        entry.put("radius", radius);
        entry.put("weight", weight);
        groups.add(entry);
        cfg.set("spawn-groups", groups);
        cfg.set("spawns", null);
        return save(cfg);
    }

    /** Reads existing spawn groups for editing: modern list form, or legacy {@code spawns:} migrated. */
    private static List<Map<String, Object>> readSpawnGroupsForEdit(YamlConfiguration cfg) {
        List<Map<String, Object>> out = new ArrayList<>();
        List<Map<?, ?>> modern = cfg.getMapList("spawn-groups");
        if (!modern.isEmpty()) {
            for (Map<?, ?> m : modern) out.add(copyStrings(m));
            return out;
        }
        // Legacy spawns: [{at, radius}] — migrate to spawn-groups with the parser's implicit ids.
        int i = 0;
        for (Map<?, ?> m : cfg.getMapList("spawns")) {
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("id", "spawn_" + (++i));
            Object at = m.get("at");
            if (at != null) g.put("locations", List.of(at));
            if (m.get("radius") != null) g.put("radius", m.get("radius"));
            out.add(g);
        }
        return out;
    }

    private static Map<String, Object> copyStrings(Map<?, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        m.forEach((k, v) -> out.put(String.valueOf(k), v));
        return out;
    }

    // ---- paths (zombie routes) ----

    /**
     * Creates a path or replaces an existing path's waypoints. The path id is matched
     * case-insensitively. When replacing, every other key (notably {@code advance-radius} and
     * any custom metadata) is preserved; a non-null {@code advanceRadiusOrNull} overrides it.
     * A newly created path with a null radius omits the key so the loader default (2.0) applies.
     *
     * <p>Waypoints must be non-empty: {@link MapPath} and {@code readPaths} reject an empty
     * route, so an "empty path" is held as a session draft until its first waypoint exists.
     */
    public static String upsertPath(String yaml, String pathId, List<BlockPos> waypoints,
                                    Double advanceRadiusOrNull) {
        String wanted = requirePathId(pathId);
        if (waypoints == null || waypoints.isEmpty()) {
            throw new IllegalArgumentException("path '" + wanted + "' needs at least one waypoint");
        }
        if (advanceRadiusOrNull != null
                && (!(advanceRadiusOrNull > 0.0) || !Double.isFinite(advanceRadiusOrNull))) {
            throw new IllegalArgumentException("path '" + wanted + "' advance-radius must be a positive number");
        }
        YamlConfiguration cfg = load(yaml);
        List<Map<String, Object>> paths = editablePaths(cfg);
        int index = findPathIndex(paths, wanted);
        Map<String, Object> entry;
        if (index >= 0) {
            // Keep the existing entry (and its id casing/unknown keys); only waypoints/radius change.
            entry = paths.get(index);
        } else {
            entry = new LinkedHashMap<>();
            entry.put("id", wanted);
        }
        if (advanceRadiusOrNull != null) entry.put("advance-radius", advanceRadiusOrNull);
        entry.put("waypoints", waypoints.stream().map(MapEditor::coords).toList());
        if (index >= 0) paths.set(index, entry);
        else paths.add(entry);
        cfg.set("paths", paths);
        return save(cfg);
    }

    /** Removes the path with this id (case-insensitive); throws when no path matches. */
    public static String removePath(String yaml, String pathId) {
        String wanted = requirePathId(pathId);
        YamlConfiguration cfg = load(yaml);
        List<Map<String, Object>> paths = editablePaths(cfg);
        int index = findPathIndex(paths, wanted);
        if (index < 0) {
            throw new IllegalArgumentException("unknown path '" + wanted + "' (known: " + pathIds(paths) + ")");
        }
        paths.remove(index);
        cfg.set("paths", paths);
        return save(cfg);
    }

    /**
     * Inserts a waypoint at {@code index} (0-based insertion position; {@code index == size}
     * appends). Friendly range errors name the path and its current waypoint count.
     */
    public static String insertWaypoint(String yaml, String pathId, int index, BlockPos p) {
        String wanted = requirePathId(pathId);
        if (p == null) throw new IllegalArgumentException("waypoint position is required");
        YamlConfiguration cfg = load(yaml);
        List<Map<String, Object>> paths = editablePaths(cfg);
        Map<String, Object> path = requirePath(paths, wanted);
        List<Object> waypoints = editableWaypoints(path);
        if (index < 0 || index > waypoints.size()) {
            throw new IllegalArgumentException("waypoint index " + index + " out of range for path '"
                    + wanted + "' with " + waypoints.size() + " waypoint(s) (valid insert positions: 0.."
                    + waypoints.size() + ")");
        }
        waypoints.add(index, coords(p));
        path.put("waypoints", waypoints);
        cfg.set("paths", paths);
        return save(cfg);
    }

    /** Removes the waypoint at a 0-based index. The caller decides whether the last point may go. */
    public static String removeWaypoint(String yaml, String pathId, int index) {
        String wanted = requirePathId(pathId);
        YamlConfiguration cfg = load(yaml);
        List<Map<String, Object>> paths = editablePaths(cfg);
        Map<String, Object> path = requirePath(paths, wanted);
        List<Object> waypoints = editableWaypoints(path);
        if (index < 0 || index >= waypoints.size()) {
            String valid = waypoints.isEmpty() ? "path has no waypoints"
                    : "valid indices: 0.." + (waypoints.size() - 1);
            throw new IllegalArgumentException("waypoint index " + index + " out of range for path '"
                    + wanted + "' with " + waypoints.size() + " waypoint(s) (" + valid + ")");
        }
        waypoints.remove(index);
        path.put("waypoints", waypoints);
        cfg.set("paths", paths);
        return save(cfg);
    }

    private static String requirePathId(String pathId) {
        if (pathId == null || pathId.isBlank()) throw new IllegalArgumentException("path id is required");
        return pathId.trim();
    }

    private static List<Map<String, Object>> editablePaths(YamlConfiguration cfg) {
        List<Map<String, Object>> paths = new ArrayList<>();
        for (Map<?, ?> m : cfg.getMapList("paths")) paths.add(copyStrings(m));
        return paths;
    }

    private static Map<String, Object> requirePath(List<Map<String, Object>> paths, String pathId) {
        int index = findPathIndex(paths, pathId);
        if (index < 0) {
            throw new IllegalArgumentException("unknown path '" + pathId + "' (known: " + pathIds(paths) + ")");
        }
        return paths.get(index);
    }

    private static int findPathIndex(List<Map<String, Object>> paths, String pathId) {
        for (int i = 0; i < paths.size(); i++) {
            Object id = paths.get(i).get("id");
            if (id != null && String.valueOf(id).trim().equalsIgnoreCase(pathId)) return i;
        }
        return -1;
    }

    private static String pathIds(List<Map<String, Object>> paths) {
        if (paths.isEmpty()) return "none";
        return paths.stream()
                .map(m -> String.valueOf(m.getOrDefault("id", "?")))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .reduce((a, b) -> a + ", " + b)
                .orElse("none");
    }

    private static List<Object> editableWaypoints(Map<String, Object> path) {
        Object raw = path.get("waypoints");
        if (raw instanceof List<?> list) return new ArrayList<>(list);
        return new ArrayList<>();
    }

    private static YamlConfiguration load(String yaml) {
        return YamlConfiguration.loadConfiguration(new StringReader(yaml));
    }

    private static String save(YamlConfiguration cfg) {
        return cfg.saveToString();
    }

    private static List<Integer> coords(BlockPos at) {
        return List.of(at.x(), at.y(), at.z());
    }

    private static List<Object> readSpawns(YamlConfiguration cfg) {
        List<Object> out = new ArrayList<>();
        Object raw = cfg.get("player-spawns");
        if (raw instanceof ConfigurationSection sec) {
            List<Map<?, ?>> locations = sec.getMapList("locations");
            if (!locations.isEmpty()) {
                for (Map<?, ?> m : locations) out.add(normalize(m));
            } else if (sec.get("at") != null) {
                // Section-level single spawn: player-spawns: { at: [...], yaw, pitch, ... } — the
                // parser accepts this form, so the editor must not drop it (#131).
                out.add(normalize(sec.getValues(false)));
            }
        } else if (raw instanceof List<?> list) {
            for (Object o : list) if (o instanceof Map<?, ?> m) out.add(normalize(m));
        } else if (cfg.get("player-spawn") != null) {
            out.add(normalize(Map.of("at", cfg.get("player-spawn"))));
        }
        return out;
    }

    private static Map<String, Object> normalize(Map<?, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        Object at = m.get("at");
        if (at == null) at = m.get("location");
        if (at != null) out.put("at", at);
        if (m.get("yaw") != null) out.put("yaw", m.get("yaw"));
        if (m.get("pitch") != null) out.put("pitch", m.get("pitch"));
        return out;
    }

    private static Map<String, Object> spawnMap(YamlConfiguration cfg, List<Object> spawns) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (cfg.get("player-spawns") instanceof ConfigurationSection sec) {
            if (sec.get("strategy") != null) out.put("strategy", sec.getString("strategy"));
            if (sec.get("surface") instanceof ConfigurationSection surface) {
                out.put("surface", surface.getValues(true));
            }
        } else {
            // Legacy list form: preserve a tuned spawn surface embedded in the first element
            // instead of silently resetting it to defaults (#191).
            Object raw = cfg.get("player-spawns");
            Map<String, Object> surface = null;
            if (raw instanceof List<?> list && !list.isEmpty() && list.get(0) instanceof Map<?, ?> first
                    && first.get("surface") instanceof Map<?, ?> s) {
                surface = new LinkedHashMap<>();
                for (Map.Entry<?, ?> e : s.entrySet()) surface.put(String.valueOf(e.getKey()), e.getValue());
            }
            out.put("strategy", "spread");
            out.put("surface", surface == null
                    ? Map.of("headroom", 2, "max-rise", 6, "max-drop", 6) : surface);
        }
        out.put("locations", spawns);
        return out;
    }
}
