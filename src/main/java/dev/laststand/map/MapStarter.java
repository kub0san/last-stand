package dev.laststand.map;

import dev.laststand.core.BlockPos;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/**
 * Writes the built-in layout into a freshly generated void map world. Every material write is
 * clipped to {@link MapDefinition#bounds()}; the void generator owns everything else.
 * Maps declaring {@code structure:} get that structure; every other map gets the minimal generic
 * starter (flat floor across the bounds plus a raised base platform at the core).
 */
public final class MapStarter {
    @FunctionalInterface
    public interface BlockWriter {
        void set(int x, int y, int z, Material material);

        /** Places a stair block with its high side facing the given direction; plain block by default. */
        default void stairs(int x, int y, int z, Material material, BlockFace facing) {
            set(x, y, z, material);
        }
    }

    private MapStarter() {}

    /** Floor height used for a fresh generic map: inside bounds and directly below the lowest spawn if possible. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = def.playerSpawns().stream()
                .mapToInt(spawn -> spawn.at().y()).min().orElse(def.playerSpawn().y());
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(World world, MapDefinition def) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        build(def, new BlockWriter() {
            @Override
            public void set(int x, int y, int z, Material material) {
                if (y >= minY && y <= maxY) world.getBlockAt(x, y, z).setType(material, false);
            }

            @Override
            public void stairs(int x, int y, int z, Material material, BlockFace facing) {
                if (y < minY || y > maxY) return;
                Block block = world.getBlockAt(x, y, z);
                block.setType(material, false);
                if (block.getBlockData() instanceof org.bukkit.block.data.type.Stairs stairs) {
                    stairs.setFacing(facing);
                    block.setBlockData(stairs, false);
                }
            }
        });
    }

    /** Enumerates the layout for this map; out-of-bounds cells are never passed to the writer. */
    public static void build(MapDefinition def, BlockWriter writer) {
        if (MapStructures.WAREHOUSE.equals(def.structure())) {
            WarehouseGenerator.build(def, writer);
            return;
        }
        buildGeneric(def, writer);
    }

    /** Minimal, direct starter: a flat floor across the bounds and a raised 9x9 base platform at the core. */
    static void buildGeneric(MapDefinition def, BlockWriter writer) {
        BlockPos min = def.bounds().min();
        BlockPos max = def.bounds().max();
        int floorY = floorY(def);
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                putIfInside(writer, def, x, floorY, z, Material.STONE);
            }
        }
        int cx = def.core().x();
        int cz = def.core().z();
        for (int x = cx - 4; x <= cx + 4; x++) {
            for (int z = cz - 4; z <= cz + 4; z++) {
                for (int y = floorY + 1; y <= floorY + 2; y++) {
                    putIfInside(writer, def, x, y, z, Material.STONE_BRICKS);
                }
            }
        }
        putIfInside(writer, def, cx, floorY + 2, cz, Material.GLOWSTONE);
    }

    private static void putIfInside(BlockWriter writer, MapDefinition def, int x, int y, int z, Material material) {
        if (def.bounds().contains(new BlockPos(x, y, z))) writer.set(x, y, z, material);
    }
}
