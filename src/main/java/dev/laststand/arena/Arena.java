package dev.laststand.arena;

import dev.laststand.core.*;
import java.util.*;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;

/** The single configured map. Fails fast on bad config. */
public final class Arena {
    private final World world;
    private final BuildRules rules;
    private final BlockPos core;
    private final List<BlockPos> spawns = new ArrayList<>();
    private final Map<Material, Integer> toughness = new EnumMap<>(Material.class);
    private final PlacedBlocks placed = new PlacedBlocks();

    public Arena(World world, FileConfiguration cfg) {
        this.world = world;
        Cuboid bounds = new Cuboid(pos(cfg.getIntegerList("arena.min")), pos(cfg.getIntegerList("arena.max")));
        core = pos(cfg.getIntegerList("core"));

        List<Cuboid> noBuild = new ArrayList<>();
        for (Map<?, ?> m : cfg.getMapList("no-build")) {
            noBuild.add(new Cuboid(pos((List<?>) m.get("min")), pos((List<?>) m.get("max"))));
        }
        for (Map<?, ?> m : cfg.getMapList("spawns")) {
            BlockPos at = pos((List<?>) m.get("at"));
            spawns.add(at);
            if (!(m.get("radius") instanceof Number radius)) throw new IllegalStateException("config: a spawn needs a radius");
            noBuild.add(Cuboid.around(at, radius.intValue(), bounds.max().y()));
        }
        if (spawns.isEmpty()) throw new IllegalStateException("config: at least one spawn is required");

        var section = cfg.getConfigurationSection("blocks");
        if (section == null) throw new IllegalStateException("config: blocks section is required");
        for (String name : section.getKeys(false)) {
            Material material = Material.matchMaterial(name);
            if (material == null || !material.isSolid() || material.hasGravity()) {
                throw new IllegalStateException("config: unusable block " + name);
            }
            toughness.put(material, Math.max(1, section.getInt(name)));
        }
        Set<String> names = new HashSet<>();
        toughness.keySet().forEach(m -> names.add(m.name()));
        rules = new BuildRules(bounds, List.copyOf(noBuild), Set.copyOf(names));
    }

    private static BlockPos pos(List<?> l) {
        if (l == null || l.size() != 3) throw new IllegalStateException("config: a position needs [x, y, z]");
        return new BlockPos(((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue(),
                ((Number) l.get(2)).intValue());
    }

    public static BlockPos pos(Block b) { return new BlockPos(b.getX(), b.getY(), b.getZ()); }

    public World world() { return world; }
    public BuildRules rules() { return rules; }
    public PlacedBlocks placed() { return placed; }
    public List<BlockPos> spawns() { return Collections.unmodifiableList(spawns); }
    public Location core() { return center(core); }
    public Location center(BlockPos p) { return new Location(world, p.x() + 0.5, p.y(), p.z() + 0.5); }
    public Block block(BlockPos p) { return world.getBlockAt(p.x(), p.y(), p.z()); }
    public boolean isPlaced(Block b) { return b.getWorld().equals(world) && placed.contains(pos(b)); }
    public int toughness(Material m) { return toughness.getOrDefault(m, 1); }

    public void removePlaced() {
        placed.all().forEach(p -> block(p).setType(Material.AIR, false));
        placed.clear();
    }

    /** Keeps the arena ticking even when nobody is nearby (headless testing). */
    public void holdChunks(org.bukkit.plugin.Plugin plugin) {
        Cuboid a = rules.arena();
        for (int x = a.min().x() >> 4; x <= a.max().x() >> 4; x++) {
            for (int z = a.min().z() >> 4; z <= a.max().z() >> 4; z++) {
                world.addPluginChunkTicket(x, z, plugin);
            }
        }
    }
}
