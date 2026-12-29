package dev.laststand.map;

import dev.laststand.core.BlockPos;
import org.bukkit.Material;
import org.bukkit.World;

/**
 * Writes the small starter layout into a freshly generated void map world. Every material write
 * is clipped to {@link MapDefinition#bounds()}; the void generator owns everything else.
 */
public final class MapStarter {
    @FunctionalInterface
    public interface BlockWriter {
        void set(int x, int y, int z, Material material);
    }

    private MapStarter() {}

    /** Floor height used for a fresh world: inside bounds and directly below the lowest spawn if possible. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = def.playerSpawns().stream()
                .mapToInt(spawn -> spawn.at().y()).min().orElse(def.playerSpawn().y());
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(World world, MapDefinition def) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        build(def, (x, y, z, material) -> {
            if (y >= minY && y <= maxY) world.getBlockAt(x, y, z).setType(material, false);
        });
    }

    /** Enumerates the starter layout; out-of-bounds cells are never passed to the writer. */
    public static void build(MapDefinition def, BlockWriter writer) {
        BlockPos min = def.bounds().min();
        BlockPos max = def.bounds().max();
        int floorY = floorY(def);
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                putIfInside(writer, def, x, floorY, z, Material.STONE);
            }
        }
        // Side and back walls keep the lane readable. They are clipped like every other write.
        for (int z = min.z(); z <= max.z(); z++) {
            wallColumn(writer, def, min.x(), floorY + 1, z, 4);
            wallColumn(writer, def, max.x(), floorY + 1, z, 4);
        }
        for (int x = min.x(); x <= max.x(); x++) {
            wallColumn(writer, def, x, floorY + 1, max.z(), 4);
        }
        buildBase(def, writer, floorY);
    }

    private static void wallColumn(BlockWriter writer, MapDefinition def, int x, int y, int z, int height) {
        for (int dy = 0; dy < height; dy++) {
            putIfInside(writer, def, x, y + dy, z, Material.STONE_BRICKS);
        }
    }

    /** Small shelter around the core with a north-facing opening; clipped to the map's bounds. */
    private static void buildBase(MapDefinition def, BlockWriter writer, int floorY) {
        int cx = def.core().x();
        int cz = def.core().z();
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                boolean edge = x == cx - 2 || x == cx + 2 || z == cz - 2 || z == cz + 2;
                boolean door = z == cz - 2 && x == cx;
                if (!edge || door) continue;
                for (int y = floorY + 1; y <= floorY + 3; y++) {
                    putIfInside(writer, def, x, y, z, Material.COBBLESTONE);
                }
            }
        }
        putIfInside(writer, def, cx, floorY, cz, Material.GLOWSTONE);
    }

    private static void putIfInside(BlockWriter writer, MapDefinition def, int x, int y, int z, Material material) {
        BlockPos p = new BlockPos(x, y, z);
        if (def.bounds().contains(p)) writer.set(x, y, z, material);
    }
}
