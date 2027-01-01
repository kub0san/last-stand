package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * Deterministic layout for the bundled {@code warehouse} structure: a large roofed hall with a
 * south entrance gate, a clear central aisle, shelving rows on both sides, ceiling lights and a
 * raised base platform with stairs at the north end. Geometry is derived from the map definition
 * (bounds, core, first spawn group); every write is clipped to the map bounds.
 */
public final class WarehouseGenerator {
    public static final int WALL_HEIGHT = 20;
    public static final int AISLE_HALF_WIDTH = 3;
    public static final int PLATFORM_HALF = 4;
    public static final int GATE_HALF_WIDTH = 2;
    public static final int GATE_HEIGHT = 4;
    public static final int SHELF_HEIGHT = 3;
    public static final int SHELF_LENGTH = 8;
    public static final int SHELF_GAP = 3;
    private static final int[] SHELF_OFFSETS = {8, 16, 24, 32, 40};
    private static final int[] LIGHT_OFFSETS = {-36, -24, -12, 0, 12, 24, 36};
    private static final int LIGHT_SPACING = 16;
    private static final int LIGHT_EDGE_MARGIN = 8;
    private static final int SHELF_EDGE_MARGIN = 1;
    private static final int PILLAR_SEGMENTS = 4;

    private WarehouseGenerator() {}

    /** Floor block Y: directly below the lowest spawn-group location. Entities stand at floorY + 1. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = Integer.MAX_VALUE;
        for (SpawnGroup g : def.spawnGroups()) {
            for (BlockPos p : g.locations()) minSpawnY = Math.min(minSpawnY, p.y());
        }
        if (minSpawnY == Integer.MAX_VALUE) return def.bounds().min().y() + 1;
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(MapDefinition def, MapStarter.BlockWriter writer) {
        Cuboid bounds = def.bounds();
        int floorY = floorY(def);
        int wallY0 = floorY + 1;
        int wallTop = wallY0 + WALL_HEIGHT - 1;
        int roofY = wallTop + 1;
        int minX = bounds.min().x(), maxX = bounds.max().x();
        int minZ = bounds.min().z(), maxZ = bounds.max().z();
        int wallMinX = minX + 1, wallMaxX = maxX - 1;
        int wallMinZ = minZ + 1, wallMaxZ = maxZ - 1;
        int inMinX = wallMinX + 1, inMaxX = wallMaxX - 1;
        int inMinZ = wallMinZ + 1, inMaxZ = wallMaxZ - 1;

        BlockPos gate = firstSpawn(def);
        int gateX = gate.x();
        int gateZ = wallMaxZ; // south wall (+Z)

        // Floor across the whole bounds.
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                put(writer, bounds, x, floorY, z, Material.LIGHT_GRAY_CONCRETE);
            }
        }
        // Outer wall ring with the gate opening in the south wall.
        for (int y = wallY0; y <= wallTop; y++) {
            for (int x = wallMinX; x <= wallMaxX; x++) {
                put(writer, bounds, x, y, wallMinZ, Material.GRAY_CONCRETE);
                boolean gateCell = x >= gateX - GATE_HALF_WIDTH && x <= gateX + GATE_HALF_WIDTH
                        && y < wallY0 + GATE_HEIGHT;
                if (!gateCell) put(writer, bounds, x, y, gateZ, Material.GRAY_CONCRETE);
            }
            for (int z = wallMinZ; z <= wallMaxZ; z++) {
                put(writer, bounds, wallMinX, y, z, Material.GRAY_CONCRETE);
                put(writer, bounds, wallMaxX, y, z, Material.GRAY_CONCRETE);
            }
        }
        // Roof.
        for (int x = wallMinX; x <= wallMaxX; x++) {
            for (int z = wallMinZ; z <= wallMaxZ; z++) {
                put(writer, bounds, x, roofY, z, Material.SMOOTH_STONE);
            }
        }
        // Interior pillars along the long walls.
        for (int segment = 0; segment <= PILLAR_SEGMENTS; segment++) {
            int z = inMinZ + (inMaxZ - inMinZ) * segment / PILLAR_SEGMENTS;
            for (int y = wallY0; y <= wallTop; y++) {
                put(writer, bounds, inMinX, y, z, Material.IRON_BLOCK);
                put(writer, bounds, inMaxX, y, z, Material.IRON_BLOCK);
            }
        }
        // Ceiling lights embedded in the roof.
        for (int off : LIGHT_OFFSETS) {
            for (int z = inMinZ + LIGHT_EDGE_MARGIN; z <= inMaxZ - LIGHT_EDGE_MARGIN; z += LIGHT_SPACING) {
                put(writer, bounds, gateX + off, roofY, z, Material.SEA_LANTERN);
            }
        }
        // Shelving rows on both sides of the central aisle.
        int shelfTop = floorY + SHELF_HEIGHT;
        for (int side = -1; side <= 1; side += 2) {
            for (int off : SHELF_OFFSETS) {
                int x0 = gateX + side * off;
                int x1 = gateX + side * (off + 1);
                int xFrom = Math.min(x0, x1), xTo = Math.max(x0, x1);
                for (int z0 = inMinZ + SHELF_EDGE_MARGIN; z0 + SHELF_LENGTH - 1 <= inMaxZ - SHELF_EDGE_MARGIN;
                     z0 += SHELF_LENGTH + SHELF_GAP) {
                    for (int x = xFrom; x <= xTo; x++) {
                        for (int z = z0; z < z0 + SHELF_LENGTH; z++) {
                            for (int y = wallY0; y <= shelfTop; y++) {
                                Material material = z == z0 && y == wallY0 ? Material.BARREL : Material.OAK_PLANKS;
                                put(writer, bounds, x, y, z, material);
                            }
                        }
                    }
                }
            }
        }
        // Raised base platform around the core, with stairs up its south edge.
        BlockPos core = def.core();
        int cx = core.x(), cz = core.z();
        for (int x = cx - PLATFORM_HALF; x <= cx + PLATFORM_HALF; x++) {
            for (int z = cz - PLATFORM_HALF; z <= cz + PLATFORM_HALF; z++) {
                for (int y = wallY0; y < core.y(); y++) {
                    put(writer, bounds, x, y, z, Material.POLISHED_ANDESITE);
                }
            }
        }
        put(writer, bounds, cx, core.y(), cz, Material.GLOWSTONE);
        for (int x = cx - PLATFORM_HALF; x <= cx + PLATFORM_HALF; x++) {
            putStairs(writer, bounds, x, wallY0, cz + PLATFORM_HALF + 1,
                    Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH);
        }
    }

    private static BlockPos firstSpawn(MapDefinition def) {
        for (SpawnGroup g : def.spawnGroups()) {
            if (!g.locations().isEmpty()) return g.locations().get(0);
        }
        return def.core();
    }

    private static void put(MapStarter.BlockWriter w, Cuboid b, int x, int y, int z, Material m) {
        if (x < b.min().x() || x > b.max().x() || y < b.min().y() || y > b.max().y()
                || z < b.min().z() || z > b.max().z()) return;
        w.set(x, y, z, m);
    }

    private static void putStairs(MapStarter.BlockWriter w, Cuboid b, int x, int y, int z,
                                  Material m, BlockFace facing) {
        if (x < b.min().x() || x > b.max().x() || y < b.min().y() || y > b.max().y()
                || z < b.min().z() || z > b.max().z()) return;
        w.stairs(x, y, z, m, facing);
    }
}
