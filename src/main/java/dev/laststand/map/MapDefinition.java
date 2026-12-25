package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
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
    private final String id;
    private final String displayName;
    private final String worldName;
    private final Cuboid bounds;
    private final BlockPos core;
    private final double coreReach;
    private final BlockPos playerSpawn;
    private final float playerYaw;
    private final List<SpawnGroup> spawnGroups;
    private final List<Cuboid> noBuild;
    private final Map<Material, Integer> buildMaterials;
    private final int maxHeight;
    private final File sourceFile;
    private final BlockPos ammoBox;
    private final float ammoBoxYaw;
    private final SpawnSurface playerSurface;

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw) {
        this(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw,
                spawnGroups, noBuild, buildMaterials, maxHeight, sourceFile, ammoBox, ammoBoxYaw,
                new SpawnSurface(2, 6, 6));
    }

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface) {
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
    }

    public static MapDefinition load(File file) {
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        int schema = cfg.getInt("schema", 1);
        if (schema != 1) throw new IllegalArgumentException("Unsupported map schema: " + schema + " (expected 1)");
        String id = MapIds.requireValid(cfg.getString("id", file.getParentFile() == null ? "map" : file.getParentFile().getName()));
        String displayName = cfg.getString("display-name", id);
        String worldName = str(cfg, "world.name", "laststand_" + id);
        if (!MapIds.isSafeFolderName(worldName)) {
            throw new IllegalArgumentException("map " + id + ": unsafe world name '" + worldName + "'");
        }
        if ("world".equalsIgnoreCase(worldName) || "world_nether".equalsIgnoreCase(worldName) || "world_the_end".equalsIgnoreCase(worldName)) {
            throw new IllegalArgumentException("map " + id + ": refuses to claim server world '" + worldName + "'");
        }

        Cuboid bounds = readBounds(cfg, id);
        BlockPos core = pos(cfg.get("objectives.core.at"), "objectives.core.at", id);
        requireInBounds(bounds, core, "objectives.core.at", id);
        double coreReach = cfg.getDouble("objectives.core.reach", 1.8);

        // player spawn: first entry in player-spawns list, or legacy player-spawn
        BlockPos playerSpawn;
        float playerYaw = 0f;
        List<?> pspawns = cfg.getList("player-spawns");
        if (pspawns != null && !pspawns.isEmpty() && pspawns.get(0) instanceof Map<?, ?> m) {
            playerSpawn = pos(m.get("at"), "player-spawns[0].at", id);
            playerYaw = num(m.get("yaw"), 0f).floatValue();
        } else if (cfg.get("player-spawn") != null) {
            playerSpawn = pos(cfg.get("player-spawn"), "player-spawn", id);
        } else {
            // default: core.x, core.y, core.z + 8
            playerSpawn = new BlockPos(core.x(), core.y(), core.z() + 8);
        }
        requireInBounds(bounds, playerSpawn, "player-spawn", id);
        SpawnSurface playerSurface = readPlayerSurface(cfg);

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

        List<Cuboid> noBuild = readNoBuild(cfg, id, bounds, groups, playerSpawn, playerSurface);
        Map<Material, Integer> materials = readMaterials(cfg, id);
        int maxHeight = cfg.getInt("build.max-height", bounds.max().y());

        BlockPos ammoBox = cfg.get("objectives.ammo-box.at") != null
                ? pos(cfg.get("objectives.ammo-box.at"), "objectives.ammo-box.at", id)
                : new BlockPos(core.x() + 3, core.y(), core.z());
        requireInBounds(bounds, ammoBox, "objectives.ammo-box.at", id);
        float ammoBoxYaw = (float) cfg.getDouble("objectives.ammo-box.yaw", 0);

        return new MapDefinition(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw,
                groups, noBuild, materials, maxHeight, file, ammoBox, ammoBoxYaw, playerSurface);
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

    private static List<SpawnGroup> readSpawnGroups(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<SpawnGroup> groups = new ArrayList<>();
        List<?> raw = cfg.getList("spawn-groups");
        if (raw != null) {
            for (int i = 0; i < raw.size(); i++) {
                if (!(raw.get(i) instanceof Map<?, ?> m)) continue;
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
        return new SpawnGroup(gid, locations, radius, weight, noBuild, fromNight, toNight, types, mods,
                headroom, maxRise, maxDrop, tolerance);
    }

    private static List<Cuboid> readNoBuild(YamlConfiguration cfg, String id, Cuboid bounds,
                                        List<SpawnGroup> groups, BlockPos playerSpawn, SpawnSurface playerSurface) {
        List<Cuboid> out = new ArrayList<>();
        for (Map<?, ?> m : cfg.getMapList("no-build")) {
            out.add(cuboid(m, "no-build", id));
        }
        out.addAll(spawnProtection(bounds, playerSpawn, playerSurface, groups));
        return out;
    }

    /** Pads covering every surface the spawn resolver can pick, including below the configured block. */
    static List<Cuboid> spawnProtection(Cuboid bounds, BlockPos playerSpawn, SpawnSurface playerSurface,
                                        List<SpawnGroup> groups) {
        List<Cuboid> out = new ArrayList<>();
        int top = bounds.max().y();
        out.add(Cuboid.around(playerSpawn, 1, playerSpawn.y() - playerSurface.maxDrop(), top));
        for (SpawnGroup g : groups) {
            if (!g.noBuildPad()) continue;
            for (BlockPos at : g.locations()) {
                out.add(Cuboid.around(at, g.radius(), at.y() - g.maxDrop(), top));
            }
        }
        return out;
    }

    private static SpawnSurface readPlayerSurface(YamlConfiguration cfg) {
        List<?> spawns = cfg.getList("player-spawns");
        if (spawns != null && !spawns.isEmpty() && spawns.get(0) instanceof Map<?, ?> m
                && m.get("surface") instanceof Map<?, ?> s) {
            return new SpawnSurface(
                    num(s.get("headroom"), 2).intValue(),
                    num(s.get("max-rise"), 6).intValue(),
                    num(s.get("max-drop"), 6).intValue());
        }
        return new SpawnSurface(2, 6, 6);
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

    private static Number num(Object v, Number def) {
        return v instanceof Number n ? n : def;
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
    public SpawnSurface playerSurface() { return playerSurface; }
    public List<SpawnGroup> spawnGroups() { return spawnGroups; }
    public List<Cuboid> noBuild() { return noBuild; }
    public Map<Material, Integer> buildMaterials() { return buildMaterials; }
    public int maxHeight() { return maxHeight; }
    public File sourceFile() { return sourceFile; }
    public BlockPos ammoBox() { return ammoBox; }
    public float ammoBoxYaw() { return ammoBoxYaw; }
}
