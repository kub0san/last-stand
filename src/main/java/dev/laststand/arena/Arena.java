package dev.laststand.arena;

import dev.laststand.core.*;
import dev.laststand.core.SpawnAnimation;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapDefinition.SpawnSurface;
import dev.laststand.map.MapObjectRegistry;
import dev.laststand.map.SpawnGroup;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/** Active map facade. Stable API for gameplay code; bound to a map definition + world. */
public final class Arena {
    private World world;
    private MapDefinition def;
    private BuildRules rules;
    private MapObjectRegistry objects = new MapObjectRegistry(List.of());
    private final PlacedBlocks placed = new PlacedBlocks();
    /** Pre-bypass block states keyed by position, restored by removePlaced()/soft reset. */
    private final Map<BlockPos, BlockData> bypassRestore = new LinkedHashMap<>();

    public Arena(MapDefinition def, World world) {
        bind(def, world);
    }

    public void bind(MapDefinition def, World world) {
        this.def = Objects.requireNonNull(def, "def");
        this.world = Objects.requireNonNull(world, "world");
        Set<String> names = new HashSet<>();
        def.buildMaterials().keySet().forEach(m -> names.add(m.name()));
        this.rules = new BuildRules(def.bounds(), def.noBuild(), Set.copyOf(names), def.maxHeight());
        this.objects = new MapObjectRegistry(def.objects()); // rebuilt per bind: map-scoped (#48)
        this.placed.clear(); // map-scoped: never carry placed blocks across maps
        this.bypassRestore.clear();
    }

    public static BlockPos pos(Block b) { return new BlockPos(b.getX(), b.getY(), b.getZ()); }

    public World world() { return world; }
    public MapDefinition definition() { return def; }
    public BuildRules rules() { return rules; }
    public PlacedBlocks placed() { return placed; }
    /** Runtime lookup index over the bound map's declared interactive objects (#48). */
    public MapObjectRegistry objects() { return objects; }

    public List<BlockPos> spawns() {
        List<BlockPos> out = new ArrayList<>();
        for (SpawnGroup g : def.spawnGroups()) out.addAll(g.locations());
        return Collections.unmodifiableList(out);
    }

    public List<SpawnGroup> spawnGroups() { return def.spawnGroups(); }

    public Location core() { return center(def.core()); }
    public double coreReach() { return def.coreReach(); }
    public Location center(BlockPos p) { return new Location(world, p.x() + 0.5, p.y(), p.z() + 0.5); }
    public Block block(BlockPos p) { return world.getBlockAt(p.x(), p.y(), p.z()); }
    public boolean isPlaced(Block b) { return b.getWorld().equals(world) && placed.contains(pos(b)); }
    public int toughness(Material m) { return def.buildMaterials().getOrDefault(m, 1); }

    public Location playerSpawn() {
        return playerSpawn(def.playerSpawn(), def.playerYaw());
    }

    /** Every configured player spawn resolved to a safe surface location; throws if any has none. */
    public List<Location> playerSpawns() {
        List<Location> out = new ArrayList<>();
        for (MapDefinition.PlayerSpawn spawn : def.playerSpawns()) {
            out.add(playerSpawn(spawn.at(), spawn.yaw(), spawn.pitch()));
        }
        return Collections.unmodifiableList(out);
    }

    private Location playerSpawn(BlockPos p, float yaw) {
        return playerSpawn(p, yaw, 0f);
    }

    private Location playerSpawn(BlockPos p, float yaw, float pitch) {
        SpawnSurface surface = def.playerSurface();
        int y = resolveSurfaceY(p.x(), p.z(), p.y(), surface.maxDrop(), surface.maxRise(), surface.headroom());
        if (y == Integer.MIN_VALUE) {
            throw new IllegalStateException("No safe player spawn surface for map " + def.id() + " near " + p);
        }
        return new Location(world, p.x() + 0.5, y, p.z() + 0.5, yaw, pitch);
    }

    public int resolveSurfaceY(int x, int z, int startY, int maxDrop, int maxRise, int headroom) {
        java.util.function.IntPredicate solid = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.getType().isSolid() && !b.isLiquid();
        };
        java.util.function.IntPredicate clear = yy -> {
            var b = world.getBlockAt(x, yy, z);
            return b.isPassable() && !b.isLiquid();
        };
        return SpawnAnimation.ground(startY, Math.max(0, maxDrop), Math.max(0, maxRise), Math.max(1, headroom), solid, clear);
    }

    /** Remembers the pre-bypass state of a block the first time bypass changes it. */
    public void recordBypassRestore(BlockPos pos, BlockData original) {
        if (pos == null || original == null) return;
        Material material = original.getMaterial();
        if (material == Material.AIR || material == Material.CAVE_AIR || material == Material.VOID_AIR) return;
        bypassRestore.putIfAbsent(pos, original);
    }

    /** Number of remembered bypass-restore states (test/diagnostic helper). */

    /**
     * Clears player-placed blocks and restores every block changed by creative bypass:
     * bypass placements are reset to their pre-bypass state (normally air) and natural
     * blocks broken by bypass are put back. Soft reset relies on this.
     */
    public void removePlaced() {
        Set<BlockPos> handled = new HashSet<>();
        for (BlockPos p : placed.all()) {
            BlockData original = bypassRestore.get(p);
            if (original != null) block(p).setBlockData(original, false);
            else block(p).setType(Material.AIR, false);
            handled.add(p);
        }
        for (Map.Entry<BlockPos, BlockData> entry : bypassRestore.entrySet()) {
            if (!handled.contains(entry.getKey())) block(entry.getKey()).setBlockData(entry.getValue(), false);
        }
        placed.clear();
        bypassRestore.clear();
    }

    /**
     * Drops the in-memory placed-block and bypass-restore records without touching any world
     * block. For a world that was just unloaded (map regeneration): the blocks die with the
     * world save, and removePlaced() must not run against the unloaded world.
     */
    public void discardPlaced() {
        placed.clear();
        bypassRestore.clear();
    }

    /** Keeps map chunks around core/spawns ticking (bounded). */
    public void holdChunks(org.bukkit.plugin.Plugin plugin) {
        Set<Long> seen = new HashSet<>();
        holdAround(plugin, seen, def.core().x() >> 4, def.core().z() >> 4, 2);
        for (SpawnGroup g : def.spawnGroups()) {
            for (BlockPos p : g.locations()) holdAround(plugin, seen, p.x() >> 4, p.z() >> 4, 1);
        }
    }

    private void holdAround(org.bukkit.plugin.Plugin plugin, Set<Long> seen, int cx, int cz, int r) {
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                long key = (((long) x) << 32) ^ (z & 0xffffffffL);
                if (!seen.add(key)) continue;
                world.addPluginChunkTicket(x, z, plugin);
            }
        }
    }

    public void releaseChunks(org.bukkit.plugin.Plugin plugin) {
        Set<Long> seen = new HashSet<>();
        releaseAround(plugin, seen, def.core().x() >> 4, def.core().z() >> 4, 2);
        for (SpawnGroup g : def.spawnGroups()) {
            for (BlockPos p : g.locations()) releaseAround(plugin, seen, p.x() >> 4, p.z() >> 4, 1);
        }
    }

    private void releaseAround(org.bukkit.plugin.Plugin plugin, Set<Long> seen, int cx, int cz, int r) {
        for (int x = cx - r; x <= cx + r; x++) {
            for (int z = cz - r; z <= cz + r; z++) {
                long key = (((long) x) << 32) ^ (z & 0xffffffffL);
                if (!seen.add(key)) continue;
                world.removePluginChunkTicket(x, z, plugin);
            }
        }
    }
}
