package dev.laststand.map;

import dev.laststand.core.BlockPos;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

/**
 * Turns a map definition into a {@link Blueprint} and flushes that blueprint into a freshly
 * generated void map world. Every material write is clipped to {@link MapDefinition#bounds()};
 * the void generator owns everything else. Maps declaring {@code structure:} get that structure;
 * every other map gets the minimal generic starter (flat floor plus a raised base platform).
 */
public final class MapStarter {
    private MapStarter() {}

    /** Floor height used for a fresh generic map: inside bounds and directly below the lowest spawn if possible. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = def.playerSpawns().stream()
                .mapToInt(spawn -> spawn.at().y()).min().orElse(def.playerSpawn().y());
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(World world, MapDefinition def) {
        placeInto(world, blueprint(def));
    }

    /** Builds the pure-Java layout for this map, with shape connections already resolved. */
    public static Blueprint blueprint(MapDefinition def) {
        Blueprint out = new Blueprint();
        if (MapStructures.WAREHOUSE.equals(def.structure())) {
            WarehouseGenerator.build(def, out);
        } else if (MapStructures.MINE.equals(def.structure())) {
            MineSchematic.build(out, def.bounds());
        } else {
            buildGeneric(def, out);
        }
        out.connectShapes();
        return out;
    }

    /** Writes every block of the blueprint into the world without physics updates. */
    public static void placeInto(World world, Blueprint blueprint) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        java.util.Map<String, BlockData> parsed = new java.util.HashMap<>();
        for (var entry : blueprint.blocks().entrySet()) {
            BlockPos p = entry.getKey();
            if (p.y() < minY || p.y() > maxY) continue;
            BlockSpec spec = entry.getValue();
            String state = spec.dataString();
            BlockData data = parsed.get(state);
            if (data == null) {
                try {
                    data = Bukkit.createBlockData(state);
                } catch (IllegalArgumentException e) {
                    throw new IllegalStateException("Invalid block state " + state + " at " + p, e);
                }
                parsed.put(state, data);
            }
            world.getBlockAt(p.x(), p.y(), p.z()).setBlockData(data, false);
        }
    }

    /** Minimal, direct starter: a flat floor across the bounds and a raised 9x9 base platform at the core. */
    static void buildGeneric(MapDefinition def, Blueprint out) {
        BlockPos min = def.bounds().min();
        BlockPos max = def.bounds().max();
        int floorY = floorY(def);
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                putIfInside(out, def, x, floorY, z, Material.STONE);
            }
        }
        int cx = def.core().x();
        int cz = def.core().z();
        for (int x = cx - 4; x <= cx + 4; x++) {
            for (int z = cz - 4; z <= cz + 4; z++) {
                for (int y = floorY + 1; y <= floorY + 2; y++) {
                    putIfInside(out, def, x, y, z, Material.STONE_BRICKS);
                }
            }
        }
        putIfInside(out, def, cx, floorY + 2, cz, Material.GLOWSTONE);
    }

    private static void putIfInside(Blueprint out, MapDefinition def, int x, int y, int z, Material material) {
        if (def.bounds().contains(new BlockPos(x, y, z))) out.set(x, y, z, material);
    }
}
