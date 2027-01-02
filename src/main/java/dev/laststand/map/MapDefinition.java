package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.PieceRules;
import dev.laststand.core.PlayerSpawnStrategy;
import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Immutable map metadata loaded from maps/<id>/map.yml. */
public final class MapDefinition {
    /** Vertical search bounds for a player spawn surface, derived from map.yml. */
    public record SpawnSurface(int headroom, int maxRise, int maxDrop) {
        public SpawnSurface {
            if (headroom < 1) throw new IllegalArgumentException("spawn surface headroom must be >= 1");
            if (maxRise < 0 || maxDrop < 0) throw new IllegalArgumentException("spawn surface rise/drop must be >= 0");
        }
    }
    /** One configured player spawn point with its facing. */
    public record PlayerSpawn(BlockPos at, float yaw, float pitch) {
        public PlayerSpawn {
            Objects.requireNonNull(at, "at");
            if (pitch < -90f || pitch > 90f) {
                throw new IllegalArgumentException("player spawn pitch must be between -90 and 90");
            }
        }
    }
    private final String id;
    private final String displayName;
    private final String worldName;
    private final Cuboid bounds;
    private final BlockPos core;
    private final double coreReach;
    private final BlockPos playerSpawn;
    private final float playerYaw;
    private final List<PlayerSpawn> playerSpawns;
    private final PlayerSpawnStrategy playerSpawnStrategy;
    private final List<SpawnGroup> spawnGroups;
    private final List<Cuboid> noBuild;
    private final Map<Material, Integer> buildMaterials;
    private final int maxHeight;
    private final File sourceFile;
    private final BlockPos ammoBox;
    private final float ammoBoxYaw;
    private final SpawnSurface playerSurface;
    /** Per-map build-piece catalog; null when the map declares none (all pieces allowed). */
    private final List<PieceRules.Piece> buildPieces;
    private final List<MapRegion> regions;
    private final MapBase base;
    private final List<MapObject> objects;
    private final MapEnvironment environment;
    /** Declared objectives; defaults to the implicit single core objective. */
    private final List<Objective> objectives;
    private final List<MapPath> paths;
    private final String structure;

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw) {
        this(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw, spawnGroups, noBuild,
                buildMaterials, maxHeight, sourceFile, ammoBox, ammoBoxYaw, new SpawnSurface(2, 6, 6),
                List.of(new PlayerSpawn(playerSpawn, playerYaw, 0f)), PlayerSpawnStrategy.SPREAD,
                List.<MapRegion>of(), MapBase.defaults(), List.of(), MapEnvironment.defaults(), null, null);
    }

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface) {
        this(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw, spawnGroups, noBuild,
                buildMaterials, maxHeight, sourceFile, ammoBox, ammoBoxYaw, playerSurface,
                List.of(new PlayerSpawn(playerSpawn, playerYaw, 0f)), PlayerSpawnStrategy.SPREAD,
                List.<MapRegion>of(), MapBase.defaults(), List.of(), MapEnvironment.defaults(), null, null);
    }

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface,
                         List<PlayerSpawn> playerSpawns, PlayerSpawnStrategy playerSpawnStrategy,
                         List<MapRegion> regions, MapBase base, List<MapObject> objects,
                         MapEnvironment environment, List<PieceRules.Piece> buildPieces,
                         List<Objective> objectives) {
        this(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw, spawnGroups, noBuild,
                buildMaterials, maxHeight, sourceFile, ammoBox, ammoBoxYaw, playerSurface, playerSpawns,
                playerSpawnStrategy, regions, base, objects, environment, buildPieces, objectives,
                List.of(), null);
    }

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface,
                         List<PlayerSpawn> playerSpawns, PlayerSpawnStrategy playerSpawnStrategy,
                         List<MapRegion> regions, MapBase base, List<MapObject> objects,
                         MapEnvironment environment, List<PieceRules.Piece> buildPieces,
                         List<Objective> objectives, List<MapPath> paths, String structure) {
        if (playerSpawns == null || playerSpawns.isEmpty()) {
            throw new IllegalArgumentException("at least one player spawn is required");
        }
        this.playerSpawns = List.copyOf(playerSpawns);
        this.playerSpawnStrategy = Objects.requireNonNull(playerSpawnStrategy, "playerSpawnStrategy");
        this.playerSurface = Objects.requireNonNull(playerSurface, "playerSurface");
        this.ammoBox = ammoBox;
        this.ammoBoxYaw = ammoBoxYaw;
        this.id = id;
        this.displayName = displayName;
        this.worldName = worldName;
        this.bounds = bounds;
        this.core = core;
        this.coreReach = coreReach;
        this.playerSpawn = playerSpawn;
        this.playerYaw = playerYaw;
        this.spawnGroups = List.copyOf(spawnGroups);
        this.noBuild = List.copyOf(noBuild);
        this.buildMaterials = Map.copyOf(buildMaterials);
        this.maxHeight = maxHeight;
        this.sourceFile = sourceFile;
        this.regions = List.copyOf(regions == null ? List.of() : regions);
        this.base = base == null ? MapBase.defaults() : base;
        this.objects = List.copyOf(objects == null ? List.of() : objects);
        this.environment = environment == null ? MapEnvironment.defaults() : environment;
        this.buildPieces = buildPieces == null ? null : List.copyOf(buildPieces);
        this.objectives = objectives == null || objectives.isEmpty()
                ? List.of(new Objective("core", core, coreReach))
                : List.copyOf(objectives);
        this.paths = List.copyOf(paths == null ? List.of() : paths);
        this.structure = structure == null || structure.isBlank() ? null : structure.trim();
    }

    public static MapDefinition load(File file) {
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            // loadFromString propagates InvalidConfigurationException with the real YAML error;
            // YamlConfiguration.loadConfiguration(File) swallows it and returns an empty config,
            // producing the misleading "bounds are required" secondary error (#189).
            cfg.loadFromString(java.nio.file.Files.readString(file.toPath(), java.nio.charset.StandardCharsets.UTF_8));
        } catch (java.io.IOException e) {
            throw new IllegalArgumentException("Could not read map " + file + ": " + e.getMessage(), e);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalArgumentException("Invalid YAML in " + file + ": " + e.getMessage(), e);
        }
        int schema = cfg.getInt("schema", 1);
        if (schema != 1) throw new IllegalArgumentException("Unsupported map schema: " + schema + " (expected 1)");
        String id = MapIds.requireValid(cfg.getString("id", file.getParentFile() == null ? "map" : file.getParentFile().getName()));
        String displayName = cfg.getString("display-name", id);
        String worldName = str(cfg, "world.name", "laststand_" + id);
        if (!MapIds.isValidWorldName(worldName)) {
            throw new IllegalArgumentException("map " + id + ": invalid world name '" + worldName
                    + "' (use 1-64 letters, digits, spaces or . _ -; no path separators)");
        }
        if ("world".equalsIgnoreCase(worldName) || "world_nether".equalsIgnoreCase(worldName) || "world_the_end".equalsIgnoreCase(worldName)) {
            throw new IllegalArgumentException("map " + id + ": refuses to claim server world '" + worldName + "'");
        }

        Cuboid bounds = readBounds(cfg, id);
        validateBoundsSpan(bounds, id);
        List<Objective> objectives = readObjectives(cfg, id, bounds);
        BlockPos core;
        double coreReach;
        if (objectives.isEmpty()) {
            // legacy section form: the implicit single core objective
            core = pos(cfg.get("objectives.core.at"), "objectives.core.at", id);
            requireInBounds(bounds, core, "objectives.core.at", id);
            coreReach = cfg.getDouble("objectives.core.reach", 1.8);
            objectives = List.of(new Objective("core", core, coreReach));
        } else {
            core = objectives.get(0).at();
            coreReach = objectives.get(0).reach();
        }

        LoadedSpawns loadedSpawns = readPlayerSpawns(cfg, id, bounds, core);
        List<PlayerSpawn> playerSpawns = loadedSpawns.spawns();
        PlayerSpawnStrategy playerSpawnStrategy = loadedSpawns.strategy();
        SpawnSurface playerSurface = loadedSpawns.surface();
        BlockPos playerSpawn = playerSpawns.get(0).at();
        float playerYaw = playerSpawns.get(0).yaw();

        List<MapPath> paths = readPaths(cfg, id, bounds);
        List<SpawnGroup> groups = readSpawnGroups(cfg, id, bounds);
        if (groups.isEmpty()) throw new IllegalArgumentException("map " + id + ": at least one spawn group is required");
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (SpawnGroup g : groups) {
            if (!seen.add(g.id())) throw new IllegalArgumentException("map " + id + ": duplicate spawn group id '" + g.id() + "'");
            for (BlockPos loc : g.locations()) {
                if (loc.x() - g.radius() < bounds.min().x() || loc.x() + g.radius() > bounds.max().x()
                        || loc.z() - g.radius() < bounds.min().z() || loc.z() + g.radius() > bounds.max().z()) {
                    throw new IllegalArgumentException("map " + id + ": spawn group '" + g.id() + "' radius exceeds bounds at " + loc);
                }
            }
        }
        validatePathBindings(groups, paths, id);

        List<Cuboid> noBuild = readNoBuild(cfg, id, bounds, groups, playerSpawns, playerSurface);
        Map<Material, Integer> materials = readMaterials(cfg, id);
        List<PieceRules.Piece> buildPieces = readBuildPieces(cfg, id);
        int maxHeight = cfg.getInt("build.max-height", bounds.max().y());
        if (maxHeight > bounds.max().y()) {
            throw new IllegalArgumentException("map " + id + ": build.max-height " + maxHeight
                    + " exceeds bounds.max().y " + bounds.max().y());
        }
        warnUnimplementedKeys(cfg, id);
        List<MapRegion> regions = readRegions(cfg, id, bounds);
        MapBase base = readBase(cfg, id, bounds, core);
        Cuboid basePad = base.noBuildPadAround(core);
        if (basePad != null) noBuild.add(basePad);
        List<MapObject> objects = readObjects(cfg, id, bounds);
        for (MapObject obj : objects) {
            requireObjectPadInBounds(bounds, obj, id);
            if (obj.noBuildPad() > 0) noBuild.add(objectPadCuboid(obj));
        }

        BlockPos ammoBox = cfg.get("objectives.ammo-box.at") != null
                ? pos(cfg.get("objectives.ammo-box.at"), "objectives.ammo-box.at", id)
                : new BlockPos(core.x() + 3, core.y(), core.z());
        requireInBounds(bounds, ammoBox, "objectives.ammo-box.at", id);
        float ammoBoxYaw = (float) cfg.getDouble("objectives.ammo-box.yaw", 0);

        String structure = readStructure(cfg, id);
        return new MapDefinition(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw,
                groups, noBuild, materials, maxHeight, file, ammoBox, ammoBoxYaw, playerSurface,
                playerSpawns, playerSpawnStrategy, regions, base, objects, readEnvironment(cfg, id), buildPieces,
                objectives, paths, structure);
    }

    record LoadedSpawns(List<PlayerSpawn> spawns, PlayerSpawnStrategy strategy, SpawnSurface surface) {}

    /**
     * Reads player spawns from either the map form
     * ({@code player-spawns: {strategy: spread, surface: {...}, locations: [{at, yaw, pitch}]}})
     * or the legacy list form ({@code player-spawns: [{at, yaw, pitch}]}), the legacy single
     * {@code player-spawn: [x, y, z]}, or the default eight blocks south of the core.
     */
    static LoadedSpawns readPlayerSpawns(YamlConfiguration cfg, String id, Cuboid bounds, BlockPos core) {
        List<PlayerSpawn> spawns = new ArrayList<>();
        PlayerSpawnStrategy strategy = PlayerSpawnStrategy.SPREAD;
        SpawnSurface surface = new SpawnSurface(2, 6, 6);
        Object raw = cfg.get("player-spawns");
        if (raw instanceof ConfigurationSection sec) {
            try {
                strategy = PlayerSpawnStrategy.parse(sec.getString("strategy"));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("map " + id + ": " + e.getMessage());
            }
            if (sec.isConfigurationSection("surface")) {
                surface = readPlayerSurface(sec.getConfigurationSection("surface").getValues(false));
            }
            List<?> locations = sec.getList("locations");
            if (locations != null && !locations.isEmpty()) {
                for (int i = 0; i < locations.size(); i++) {
                    spawns.add(readPlayerSpawn(locations.get(i), "player-spawns.locations[" + i + "]", id, bounds));
                }
            } else if (sec.get("at") != null) {
                spawns.add(readPlayerSpawn(sec.getValues(false), "player-spawns", id, bounds));
            } else {
                throw new IllegalArgumentException("map " + id + ": player-spawns needs locations");
            }
        } else if (raw instanceof List<?> list && !list.isEmpty()) {
            for (int i = 0; i < list.size(); i++) {
                spawns.add(readPlayerSpawn(list.get(i), "player-spawns[" + i + "]", id, bounds));
            }
            if (list.get(0) instanceof Map<?, ?> first && first.get("surface") instanceof Map<?, ?> s) {
                surface = readPlayerSurface(s);
            }
        } else if (cfg.get("player-spawn") != null) {
            BlockPos at = pos(cfg.get("player-spawn"), "player-spawn", id);
            requireInBounds(bounds, at, "player-spawn", id);
            spawns.add(new PlayerSpawn(at, 0f, 0f));
        } else {
            // default: core.x, core.y, core.z + 8
            BlockPos at = new BlockPos(core.x(), core.y(), core.z() + 8);
            requireInBounds(bounds, at, "player-spawn", id);
            spawns.add(new PlayerSpawn(at, 0f, 0f));
        }
        if (spawns.isEmpty()) throw new IllegalArgumentException("map " + id + ": player-spawns needs at least one location");
        return new LoadedSpawns(List.copyOf(spawns), strategy, surface);
    }

    private static PlayerSpawn readPlayerSpawn(Object raw, String path, String id, Cuboid bounds) {
        if (!(raw instanceof Map<?, ?> m)) {
            throw new IllegalArgumentException("map " + id + ": " + path + " needs {at: [x, y, z], yaw, pitch}");
        }
        BlockPos at = pos(m.get("at"), path + ".at", id);
        requireInBounds(bounds, at, path + ".at", id);
        float yaw = num(m.get("yaw"), 0f).floatValue();
        float pitch = num(m.get("pitch"), 0f).floatValue();
        try {
            return new PlayerSpawn(at, yaw, pitch);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("map " + id + ": " + path + " " + e.getMessage());
        }
    }

    private static SpawnSurface readPlayerSurface(Map<?, ?> s) {
        try {
            return new SpawnSurface(
                    num(s.get("headroom"), 2).intValue(),
                    num(s.get("max-rise"), 6).intValue(),
                    num(s.get("max-drop"), 6).intValue());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("player-spawns surface: " + e.getMessage());
        }
    }

    /**
     * Upper bound on each axis span. A typo'd huge bound makes the fresh-world starter iterate
     * millions of columns on the main thread; fail at load with a path-specific message instead
     * (#133). 512 covers every realistic arena while keeping starter work bounded.
     */
    static final int MAX_BOUNDS_SPAN = 512;

    static void validateBoundsSpan(Cuboid bounds, String id) {
        int dx = bounds.max().x() - bounds.min().x();
        int dy = bounds.max().y() - bounds.min().y();
        int dz = bounds.max().z() - bounds.min().z();
        if (dx > MAX_BOUNDS_SPAN || dy > MAX_BOUNDS_SPAN || dz > MAX_BOUNDS_SPAN) {
            throw new IllegalArgumentException("map " + id + ": bounds span is too large ("
                    + dx + "x" + dy + "x" + dz + "); each axis must be <= " + MAX_BOUNDS_SPAN
                    + " blocks. Check bounds min/max for a typo.");
        }
    }

    private static Cuboid readBounds(YamlConfiguration cfg, String id) {
        // preferred: bounds: [{min,max}] or bounds.min/max
        List<?> list = cfg.getList("bounds");
        if (list != null && !list.isEmpty()) {
            if (list.size() > 1) {
                throw new IllegalArgumentException("map " + id + ": multiple bounds entries are not supported; use a single cuboid");
            }
            if (list.get(0) instanceof Map<?, ?> m) return cuboid(m, "bounds[0]", id);
        }
        ConfigurationSection sec = cfg.getConfigurationSection("bounds");
        if (sec != null && sec.contains("min") && sec.contains("max")) {
            return cuboid(sec.getValues(false), "bounds", id);
        }
        // legacy arena.min/max
        if (cfg.get("arena.min") != null) {
            return new Cuboid(pos(cfg.get("arena.min"), "arena.min", id), pos(cfg.get("arena.max"), "arena.max", id));
        }
        throw new IllegalArgumentException("map " + id + ": bounds are required");
    }

    static List<SpawnGroup> readSpawnGroups(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<SpawnGroup> groups = new ArrayList<>();
        List<?> raw = cfg.getList("spawn-groups");
        if (raw != null) {
            for (int i = 0; i < raw.size(); i++) {
                if (!(raw.get(i) instanceof Map<?, ?> m)) {
                    // Fail fast with the index instead of silently skipping: an all-malformed list
                    // otherwise surfaces only as a downstream "at least one group" error (#139).
                    throw new IllegalArgumentException("map " + id + ": spawn-groups[" + i + "] must be a map");
                }
                groups.add(readSpawnGroup(m, "spawn-groups[" + i + "]", id, bounds));
            }
            return groups;
        }
        // legacy spawns: [{at, radius}]
        List<Map<?, ?>> legacy = cfg.getMapList("spawns");
        for (int i = 0; i < legacy.size(); i++) {
            Map<?, ?> m = legacy.get(i);
            BlockPos at = pos(m.get("at"), "spawns[" + i + "].at", id);
            requireInBounds(bounds, at, "spawns[" + i + "].at", id);
            int radius = num(m.get("radius"), 4).intValue();
            groups.add(new SpawnGroup("spawn_" + (i + 1), List.of(at), radius, 1, true,
                    1, 99, Set.of(), Set.of("NONE", "FOG", "SWARM", "CLIMBERS"), 3, 4, 4, 4));
        }
        return groups;
    }

    @SuppressWarnings("unchecked")
    private static SpawnGroup readSpawnGroup(Map<?, ?> m, String path, String id, Cuboid bounds) {
        String gid = str(m, "id", path);
        List<BlockPos> locations = new ArrayList<>();
        Object locs = m.get("locations");
        if (locs instanceof List<?> list) {
            for (Object o : list) locations.add(pos(o, path + ".locations", id));
        }
        if (locations.isEmpty() && m.get("at") != null) locations.add(pos(m.get("at"), path + ".at", id));
        if (locations.isEmpty()) throw new IllegalArgumentException("map " + id + ": " + path + " needs locations");
        for (BlockPos p : locations) requireInBounds(bounds, p, path + ".locations", id);
        int radius = num(m.get("radius"), 4).intValue();
        int weight = num(m.get("weight"), 1).intValue();
        boolean noBuild = bool(m.get("no-build"), true);
        int fromNight = num(m.get("from-night"), 1).intValue();
        int toNight = num(m.get("to-night"), 99).intValue();
        Set<String> types = upperSet(m.get("zombie-types"));
        Set<String> mods = upperSet(m.get("modifiers"));
        if (mods.isEmpty()) mods = Set.of("NONE", "FOG", "SWARM", "CLIMBERS");
        int headroom = 3, maxRise = 4, maxDrop = 4, tolerance = 4;
        if (m.get("surface") instanceof Map<?, ?> s) {
            headroom = num(s.get("headroom"), 3).intValue();
            maxRise = num(s.get("max-rise"), 4).intValue();
            maxDrop = num(s.get("max-drop"), 4).intValue();
            tolerance = num(s.get("tolerance"), 4).intValue();
        }
        int minPlayers = num(m.get("min-players"), -1).intValue();
        int maxPlayers = num(m.get("max-players"), -1).intValue();
        int maxAlive = num(m.get("max-alive"), -1).intValue();
        String pathBinding = str(m, "path", "");
        return new SpawnGroup(gid, locations, radius, weight, noBuild, fromNight, toNight, types, mods,
                headroom, maxRise, maxDrop, tolerance, minPlayers, maxPlayers, maxAlive, pathBinding);
    }

    static List<MapPath> readPaths(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<?> raw = cfg.getList("paths");
        if (raw == null || raw.isEmpty()) return List.of();
        List<MapPath> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException("map " + id + ": paths[" + i + "] must be a map");
            }
            Object idRaw = m.get("id");
            if (!(idRaw instanceof String rawId) || rawId.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": paths[" + i + "] needs an id");
            }
            String pid = rawId.trim();
            if (!seen.add(pid.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("map " + id + ": duplicate path id '" + pid + "'");
            }
            Object wps = m.get("waypoints");
            if (!(wps instanceof List<?> list) || list.isEmpty()) {
                throw new IllegalArgumentException("map " + id + ": path '" + pid + "' needs waypoints");
            }
            List<BlockPos> points = new ArrayList<>();
            for (int k = 0; k < list.size(); k++) {
                BlockPos p = pos(list.get(k), "paths[" + i + "].waypoints[" + k + "]", id);
                requireInBounds(bounds, p, "paths[" + i + "].waypoints[" + k + "]", id);
                points.add(p);
            }
            double radius = num(m.get("advance-radius"), 2.0).doubleValue();
            try {
                out.add(new MapPath(pid, points, radius));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("map " + id + ": " + e.getMessage());
            }
        }
        return out;
    }

    static void validatePathBindings(List<SpawnGroup> groups, List<MapPath> paths, String id) {
        for (SpawnGroup g : groups) {
            if (!g.path().isEmpty() && findPath(paths, g.path()) == null) {
                throw new IllegalArgumentException("map " + id + ": spawn group '" + g.id()
                        + "' references unknown path '" + g.path() + "'");
            }
        }
    }

    static MapPath findPath(List<MapPath> paths, String id) {
        if (id == null) return null;
        for (MapPath p : paths) if (p.id().equalsIgnoreCase(id.trim())) return p;
        return null;
    }

    static String readStructure(YamlConfiguration cfg, String id) {
        String raw = cfg.getString("structure");
        if (raw == null || raw.isBlank()) return null;
        String canonical = MapStructures.canonical(raw);
        if (canonical == null) {
            throw new IllegalArgumentException("map " + id + ": unknown structure '" + raw.trim()
                    + "' (known: " + String.join(", ", MapStructures.ALL) + ")");
        }
        return canonical;
    }

    static List<MapRegion> readRegions(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<?> raw = cfg.getList("regions");
        if (raw == null || raw.isEmpty()) return List.of();
        List<MapRegion> regions = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException("map " + id + ": regions[" + i + "] must be a map");
            }
            String rid = str(m, "id", "regions[" + i + "].id");
            // Case-insensitive to match MapEditor.removeRegion's equalsIgnoreCase lookup (#193).
            if (!seen.add(rid.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("map " + id + ": duplicate region id '" + rid + "'");
            }
            Cuboid regionBounds;
            if (m.get("bounds") instanceof Map<?, ?> b) regionBounds = cuboid(b, "regions[" + i + "].bounds", id);
            else if (m.get("min") != null) regionBounds = new Cuboid(pos(m.get("min"), "regions[" + i + "].min", id), pos(m.get("max"), "regions[" + i + "].max", id));
            else throw new IllegalArgumentException("map " + id + ": region '" + rid + "' needs bounds or min/max");
            if (regionBounds.min().x() < bounds.min().x() || regionBounds.max().x() > bounds.max().x()
                    || regionBounds.min().y() < bounds.min().y() || regionBounds.max().y() > bounds.max().y()
                    || regionBounds.min().z() < bounds.min().z() || regionBounds.max().z() > bounds.max().z()) {
                throw new IllegalArgumentException("map " + id + ": region '" + rid + "' is outside map bounds");
            }
            Set<String> tags = new java.util.HashSet<>();
            if (m.get("tags") instanceof List<?> tagList) {
                for (Object tag : tagList) tags.add(String.valueOf(tag).trim().toUpperCase(Locale.ROOT));
            }
            Map<String, String> properties = new java.util.LinkedHashMap<>();
            if (m.get("properties") instanceof Map<?, ?> props) {
                for (Map.Entry<?, ?> e : props.entrySet()) {
                    String key = String.valueOf(e.getKey()).trim();
                    if (key.isBlank()) throw new IllegalArgumentException("map " + id + ": region '" + rid + "' has a blank property key");
                    properties.put(key, String.valueOf(e.getValue()));
                }
            }
            regions.add(new MapRegion(rid, regionBounds, Set.copyOf(tags), properties));
        }
        return regions;
    }

    /** Reads the optional {@code build.pieces} list; null when absent (all pieces allowed). */
    static List<PieceRules.Piece> readBuildPieces(YamlConfiguration cfg, String id) {
        Object raw = cfg.get("build.pieces");
        if (raw == null) return null;
        if (!(raw instanceof List<?> list)) {
            throw new IllegalArgumentException("map " + id + ": build.pieces must be a list of piece names");
        }
        List<PieceRules.Piece> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof String name) || name.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": build.pieces[" + i + "] must be a piece name");
            }
            PieceRules.Piece piece = null;
            for (PieceRules.Piece p : PieceRules.Piece.values()) {
                if (p.name().equalsIgnoreCase(name.trim())) {
                    piece = p;
                    break;
                }
            }
            if (piece == null) {
                throw new IllegalArgumentException("map " + id + ": unknown build piece '" + name.trim()
                        + "' (expected WALL, RAMP, FLOOR, CORNER)");
            }
            if (seen.add(piece.name())) out.add(piece);
        }
        if (out.isEmpty()) throw new IllegalArgumentException("map " + id + ": build.pieces needs at least one piece");
        return out;
    }

    /**
     * Reads the objectives: a list of {@code - id, at, reach, role, health} maps, or nothing when
     * the map uses the legacy {@code objectives.core.at} section form. The first entry defaults
     * to CORE; later entries to SECONDARY (issue #51).
     */
    static List<Objective> readObjectives(YamlConfiguration cfg, String id, Cuboid bounds) {
        Object raw = cfg.get("objectives");
        if (!(raw instanceof List<?> list)) return List.of();
        if (cfg.get("objectives.core.at") != null || cfg.get("objectives.ammo-box.at") != null) {
            throw new IllegalArgumentException("map " + id + ": objectives cannot mix the list form and the legacy core/ammo-box keys");
        }
        List<Objective> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < list.size(); i++) {
            if (!(list.get(i) instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException("map " + id + ": objectives[" + i + "] must be a map");
            }
            Object idRaw = m.get("id");
            if (!(idRaw instanceof String rawId) || rawId.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": objectives[" + i + "] needs an id");
            }
            String oid = rawId.trim();
            if (!seen.add(oid)) throw new IllegalArgumentException("map " + id + ": duplicate objective id '" + oid + "'");
            BlockPos at = pos(m.get("at"), "objectives[" + i + "].at", id);
            requireInBounds(bounds, at, "objectives[" + i + "].at", id);
            double reach = num(m.get("reach"), 1.8).doubleValue();
            Objective.Role role = readObjectiveRole(m.get("role"), i, id);
            int health = num(m.get("health"), -1).intValue();
            if (health == 0 || health < -1) {
                throw new IllegalArgumentException("map " + id + ": objectives[" + i + "] health must be positive (or omitted to inherit the shop max)");
            }
            out.add(new Objective(oid, at, reach, role, health));
        }
        if (out.isEmpty()) throw new IllegalArgumentException("map " + id + ": objectives needs at least one entry");
        return out;
    }

    /** Role of a declared objective; the first entry defaults to CORE, later entries to SECONDARY. */
    private static Objective.Role readObjectiveRole(Object raw, int index, String id) {
        if (raw == null) return index == 0 ? Objective.Role.CORE : Objective.Role.SECONDARY;
        String name = String.valueOf(raw).trim().toUpperCase(Locale.ROOT);
        try {
            return Objective.Role.valueOf(name);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("map " + id + ": objectives[" + index
                    + "] has unknown role '" + name + "' (expected CORE, SECONDARY or OPTIONAL)");
        }
    }

    /** Reads the optional {@code environment:} section; defaults when absent. */
    static MapEnvironment readEnvironment(YamlConfiguration cfg, String id) {
        if (!(cfg.get("environment") instanceof ConfigurationSection sec)) return MapEnvironment.defaults();
        int timeOffset = sec.getInt("time-offset", 0);
        String weatherRaw = sec.getString("weather", "CLEAR").trim().toUpperCase(Locale.ROOT);
        MapEnvironment.Weather weather;
        try {
            weather = MapEnvironment.Weather.valueOf(weatherRaw);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("map " + id + ": unknown environment.weather '" + weatherRaw + "'");
        }
        String fog = sec.getString("fog");
        List<String> sounds = sec.getStringList("ambient-sounds");
        int ambientRange = sec.getInt("ambient-range", MapEnvironment.DEFAULT_AMBIENT_RANGE);
        return new MapEnvironment(timeOffset, weather, fog, sounds, ambientRange);
    }

    /** Reads the optional {@code objects:} list; empty when absent. Type-agnostic: no per-type logic here. */
    static List<MapObject> readObjects(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<?> raw = cfg.getList("objects");
        if (raw == null || raw.isEmpty()) return List.of();
        List<MapObject> objects = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException("map " + id + ": objects[" + i + "] must be a map");
            }
            Object idRaw = m.get("id");
            if (!(idRaw instanceof String rawId) || rawId.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": objects[" + i + "] needs an id");
            }
            String oid = rawId.trim();
            if (!seen.add(oid)) throw new IllegalArgumentException("map " + id + ": duplicate object id '" + oid + "'");
            Object typeRaw = m.get("type");
            if (!(typeRaw instanceof String rawType) || rawType.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": object '" + oid + "' needs a type");
            }
            String type = rawType.trim();
            BlockPos at = pos(m.get("location"), "objects[" + i + "].location", id);
            requireInBounds(bounds, at, "objects[" + i + "].location", id);
            int noBuildPad = num(m.get("no-build-pad"), 1).intValue();
            Map<String, Object> settings = new LinkedHashMap<>();
            if (m.get("settings") instanceof Map<?, ?> s) {
                for (Map.Entry<?, ?> e : s.entrySet()) {
                    String key = String.valueOf(e.getKey()).trim();
                    if (key.isBlank()) {
                        throw new IllegalArgumentException("map " + id + ": object '" + oid + "' has a blank settings key");
                    }
                    settings.put(key, e.getValue());
                }
            }
            objects.add(new MapObject(oid, type, at, noBuildPad, settings));
        }
        return objects;
    }

    /** The automatic no-build cuboid around a declared object: pad blocks around it, y..y+2 (#48). */
    static Cuboid objectPadCuboid(MapObject obj) {
        return Cuboid.around(obj.at(), obj.noBuildPad(), obj.at().y(), obj.at().y() + 2);
    }

    /**
     * An object's no-build pad must stay inside the map bounds, mirroring the base pad check:
     * a pad spilling outside bounds would silently extend protection past the arena cuboid (#48).
     */
    static void requireObjectPadInBounds(Cuboid bounds, MapObject obj, String id) {
        if (obj.noBuildPad() <= 0) return;
        Cuboid pad = objectPadCuboid(obj);
        if (pad.min().x() < bounds.min().x() || pad.max().x() > bounds.max().x()
                || pad.min().z() < bounds.min().z() || pad.max().z() > bounds.max().z()) {
            throw new IllegalArgumentException("map " + id + ": object '" + obj.id()
                    + "' no-build-pad exceeds map bounds");
        }
    }

    /** Reads the optional {@code base:} section; defaults when absent. */
    static MapBase readBase(YamlConfiguration cfg, String id, Cuboid bounds, BlockPos core) {
        if (!(cfg.get("base") instanceof ConfigurationSection sec)) return MapBase.defaults();
        int health = sec.getInt("health", -1);
        if (health == 0 || health < -1) {
            throw new IllegalArgumentException("map " + id + ": base.health must be positive (or omitted for the configured default)");
        }
        int repairRadius = sec.getInt("repair-radius", 0);
        int noBuildPad = sec.getInt("no-build-pad", 0);
        MapBase base = new MapBase(health, repairRadius, noBuildPad);
        Cuboid pad = base.noBuildPadAround(core);
        if (pad != null && (pad.min().x() < bounds.min().x() || pad.max().x() > bounds.max().x()
                || pad.min().z() < bounds.min().z() || pad.max().z() > bounds.max().z())) {
            throw new IllegalArgumentException("map " + id + ": base.no-build-pad exceeds map bounds");
        }
        return base;
    }

    /** Warns (instead of silently ignoring) map.yml keys whose gameplay systems are not shipped
     *  yet: #50 (environment fog) and #50 (base repair-radius). Ambient sounds (#50) and
     *  multi-objectives (#51) are implemented; objects (#48) are type-agnostic by design. */
    private static void warnUnimplementedKeys(YamlConfiguration cfg, String id) {
        java.util.logging.Logger log = java.util.logging.Logger.getLogger(MapDefinition.class.getName());
        if (cfg.get("environment.fog") != null) {
            log.warning("map " + id + ": environment.fog is parsed but not implemented yet (#50)");
        }
        if (cfg.get("base.repair-radius") != null) {
            log.warning("map " + id + ": base.repair-radius is parsed but not implemented yet (#50)");
        }
    }

    private static List<Cuboid> readNoBuild(YamlConfiguration cfg, String id, Cuboid bounds,
                                        List<SpawnGroup> groups, List<PlayerSpawn> playerSpawns, SpawnSurface playerSurface) {
        List<Cuboid> out = new ArrayList<>();
        List<?> raw = cfg.getList("no-build");
        if (raw != null) {
            for (int i = 0; i < raw.size(); i++) {
                if (!(raw.get(i) instanceof Map<?, ?> m)) {
                    throw new IllegalArgumentException("map " + id + ": no-build[" + i + "] must be a map");
                }
                out.add(cuboid(m, "no-build", id));
            }
        }
        out.addAll(spawnProtection(bounds, playerSpawns, playerSurface, groups));
        return out;
    }

    /** Pads covering every surface the spawn resolver can pick, including below the configured block. */
    static List<Cuboid> spawnProtection(Cuboid bounds, List<PlayerSpawn> playerSpawns, SpawnSurface playerSurface,
                                        List<SpawnGroup> groups) {
        List<Cuboid> out = new ArrayList<>();
        int top = bounds.max().y();
        for (PlayerSpawn spawn : playerSpawns) {
            BlockPos at = spawn.at();
            out.add(Cuboid.around(at, 1, at.y() - playerSurface.maxDrop(), top));
        }
        for (SpawnGroup g : groups) {
            if (!g.noBuildPad()) continue;
            for (BlockPos at : g.locations()) {
                out.add(Cuboid.around(at, g.radius(), at.y() - g.maxDrop(), top));
            }
        }
        return out;
    }

    static List<Cuboid> spawnProtection(Cuboid bounds, BlockPos playerSpawn, SpawnSurface playerSurface,
                                        List<SpawnGroup> groups) {
        return spawnProtection(bounds, List.of(new PlayerSpawn(playerSpawn, 0f, 0f)), playerSurface, groups);
    }

    private static Map<Material, Integer> readMaterials(YamlConfiguration cfg, String id) {
        ConfigurationSection sec = cfg.getConfigurationSection("build.materials");
        if (sec == null) sec = cfg.getConfigurationSection("blocks");
        if (sec == null) throw new IllegalArgumentException("map " + id + ": build.materials/blocks is required");
        Map<Material, Integer> out = new LinkedHashMap<>();
        for (String name : sec.getKeys(false)) {
            Material material = Material.matchMaterial(name);
            if (material == null || !material.isSolid() || material.hasGravity()) {
                throw new IllegalArgumentException("map " + id + ": unusable block " + name);
            }
            out.put(material, Math.max(1, sec.getInt(name)));
        }
        if (out.isEmpty()) throw new IllegalArgumentException("map " + id + ": at least one build material is required");
        return out;
    }

    private static Cuboid cuboid(Map<?, ?> m, String path, String mapId) {
        return new Cuboid(pos(m.get("min"), path + ".min", mapId), pos(m.get("max"), path + ".max", mapId));
    }

    static BlockPos pos(Object raw, String path, String mapId) {
        if (raw instanceof List<?> l && l.size() == 3) {
            return new BlockPos(num(l.get(0), 0).intValue(), num(l.get(1), 0).intValue(), num(l.get(2), 0).intValue());
        }
        throw new IllegalArgumentException("map " + mapId + ": " + path + " needs [x, y, z]");
    }

    private static void requireInBounds(Cuboid bounds, BlockPos p, String path, String mapId) {
        if (!bounds.contains(p)) {
            throw new IllegalArgumentException("map " + mapId + ": " + path + " " + p + " is outside bounds");
        }
    }

    private static String str(ConfigurationSection cfg, String key, String def) {
        String v = cfg.getString(key);
        return v == null || v.isBlank() ? def : v.trim();
    }

    private static String str(Map<?, ?> m, String key, String def) {
        Object v = m.get(key);
        return v == null ? def : String.valueOf(v).trim();
    }

    /**
     * Numeric coercion that also accepts quoted numeric strings (a common YAML authoring typo,
     * e.g. {@code radius: "8"}) instead of silently substituting the default. Truly non-numeric
     * values still fall back to the default; callers that need strictness validate the result.
     */
    static Number num(Object v, Number def) {
        if (v instanceof Number n) return n;
        if (v instanceof String s && !s.isBlank()) {
            String t = s.trim();
            try {
                if (t.indexOf('.') >= 0) return Double.parseDouble(t);
                return Integer.parseInt(t);
            } catch (NumberFormatException ignored) {
                // Fall through to default.
            }
        }
        return def;
    }

    private static boolean bool(Object v, boolean def) {
        return v instanceof Boolean b ? b : def;
    }

    private static Set<String> upperSet(Object raw) {
        if (!(raw instanceof List<?> list)) return Set.of();
        Set<String> out = new HashSet<>();
        for (Object o : list) if (o != null) out.add(String.valueOf(o).trim().toUpperCase(Locale.ROOT));
        return out;
    }

    public String id() { return id; }
    public String displayName() { return displayName; }
    public String worldName() { return worldName; }
    public Cuboid bounds() { return bounds; }
    public BlockPos core() { return core; }
    public double coreReach() { return coreReach; }
    public BlockPos playerSpawn() { return playerSpawn; }
    public float playerYaw() { return playerYaw; }
    /** Every configured player spawn point; never empty. */
    public List<PlayerSpawn> playerSpawns() { return playerSpawns; }
    /** How players are distributed across {@link #playerSpawns()}. */
    public PlayerSpawnStrategy playerSpawnStrategy() { return playerSpawnStrategy; }
    public SpawnSurface playerSurface() { return playerSurface; }
    public List<SpawnGroup> spawnGroups() { return spawnGroups; }
    /** Optional descriptive regions; empty when the map has no {@code regions:} key. */
    public List<MapRegion> regions() { return regions; }
    /** Base (shop/core) metadata; defaults when the map has no {@code base:} key. */
    public MapBase base() { return base; }
    /** Declared objectives; the implicit single core objective when the map uses the legacy form. */
    public List<Objective> objectives() { return objectives; }

    /** The declared objective with this id, or null. */
    public Objective objectiveById(String id) {
        for (Objective o : objectives) if (o.id().equalsIgnoreCase(id)) return o;
        return null;
    }
    /** Named zombie routes declared under {@code paths:}; empty when the map has none. */
    public List<MapPath> paths() { return paths; }
    /** Route by id (case-insensitive), or null when the map declares no such path. */
    public MapPath path(String id) { return findPath(paths, id); }
    /** Built-in structure written into a freshly generated world, or null for the generic starter. */
    public String structure() { return structure; }
    /** Interactive objects declared under {@code objects:}; empty when the map has none. */
    public List<MapObject> objects() { return objects; }
    /** Objects of one gameplay-system type, for systems that own that type's behavior. */
    public List<MapObject> objectsOfType(String type) {
        List<MapObject> out = new ArrayList<>();
        for (MapObject o : objects) if (o.type().equalsIgnoreCase(type)) out.add(o);
        return out;
    }
    /** Per-map environment/atmosphere settings; defaults when the map has no {@code environment:} key. */
    public MapEnvironment environment() { return environment; }
    public List<Cuboid> noBuild() { return noBuild; }
    public Map<Material, Integer> buildMaterials() { return buildMaterials; }
    /** The build pieces this map allows; all pieces when the map declares none. */
    public List<PieceRules.Piece> buildPieces() {
        return buildPieces == null ? List.of(PieceRules.Piece.values()) : buildPieces;
    }
    public int maxHeight() { return maxHeight; }
    public File sourceFile() { return sourceFile; }
    public BlockPos ammoBox() { return ammoBox; }
    public float ammoBoxYaw() { return ammoBoxYaw; }
}
