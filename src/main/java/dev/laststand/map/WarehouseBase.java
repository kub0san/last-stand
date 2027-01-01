package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * The defended survivor base inside the warehouse's north end: a raised two-block platform with
 * a sandbag firing line, a caged supply cache (the shop core) under an open copper canopy,
 * a command tent, a medical tent, a generator station, an ammo dump, corner floodlights, two
 * guard towers flanking the kill zone and a steel bulkhead across the wall behind it. The base's
 * defensive line (chain-link partition + sandbag barricades) stretches across the hall so the
 * three zombie lanes are funneled into the central stairs.
 */
final class WarehouseBase {
    private WarehouseBase() {}

    static void build(Blueprint bp, WarehouseGenerator.Site s, MapDefinition def) {
        BlockPos core = s.core();
        int cx = core.x(), cz = core.z(), cy = core.y();
        int minX = cx - 18, maxX = cx + 18;
        int minZ = cz - 4, maxZ = cz + 10; // -62 .. -48

        platform(bp, s, minX, maxX, minZ, maxZ, cx, cz, cy);
        stairs(bp, s, cx, cz, cy, maxZ);
        firingLine(bp, s, minX, maxX, maxZ, cx, cy);
        cache(bp, s, cx, cz, cy);
        commandTent(bp, s, cx, cz, cy);
        medicalTent(bp, s, cx, cz, cy);
        generator(bp, s, cx, cz, cy);
        ammoDump(bp, s, cx, cz, cy);
        floodlight(bp, s, cx - 15, cy, maxZ - 1);
        floodlight(bp, s, cx + 15, cy, maxZ - 1);
        guardTower(bp, s, cx - 21, s.floorY() + 1, -44);
        guardTower(bp, s, cx + 21, s.floorY() + 1, -44);
        bulkhead(bp, s, cx);
        partition(bp, s, cx, maxZ);
        flankStaging(bp, s, cx, cz);
    }

    // ---- platform and stairs ----

    private static void platform(Blueprint bp, WarehouseGenerator.Site s, int minX, int maxX, int minZ, int maxZ,
                                 int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean edge = x == minX || x == maxX || z == minZ || z == maxZ;
                for (int y = cy - 2; y < cy; y++) {
                    Material m;
                    if (y == cy - 1) {
                        if (z == maxZ) m = Material.DEEPSLATE_TILES;
                        else if (edge) m = Material.POLISHED_BLACKSTONE_BRICKS;
                        else m = platformTop(x, z);
                    } else if (edge) {
                        m = Material.DEEPSLATE_BRICKS;
                    } else {
                        m = BuildShapes.rand(x, y, z, 0xBA5E) < 0.25 ? Material.STONE_BRICKS : Material.DEEPSLATE_BRICKS;
                    }
                    set(bp, b, x, y, z, m);
                }
            }
        }
        // Core pad: polished blackstone tiles around the cache.
        for (int x = cx - 2; x <= cx + 2; x++) {
            for (int z = cz - 2; z <= cz + 2; z++) {
                boolean corner = Math.abs(x - cx) == 2 && Math.abs(z - cz) == 2;
                set(bp, b, x, cy - 1, z, corner ? Material.CHISELED_POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        // Black edge stripe along the firing-line lip.
        for (int x = minX + 1; x <= maxX - 1; x++) {
            set(bp, b, x, cy - 1, maxZ - 1, Material.BLACK_CONCRETE);
        }
    }

    private static Material platformTop(int x, int z) {
        double r = BuildShapes.rand(x, 11, z, 0xBA5E);
        if (r < 0.74) return Material.POLISHED_ANDESITE;
        if (r < 0.88) return Material.STONE_BRICKS;
        return Material.SMOOTH_STONE;
    }

    private static void stairs(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy, int maxZ) {
        Cuboid b = s.bounds();
        // Two-step stair up the middle of the south edge (x cx-4..cx+4).
        for (int x = cx - 4; x <= cx + 4; x++) {
            set(bp, b, x, cy - 2, maxZ + 1, Material.POLISHED_ANDESITE);
            bp.stairs(x, cy - 1, maxZ + 1, Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH);
            bp.stairs(x, cy - 2, maxZ + 2, Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH);
        }
        // Newel posts with lanterns flanking the stair.
        for (int x : new int[]{cx - 5, cx + 5}) {
            for (int y = cy - 2; y <= cy - 1; y++) {
                for (int z = maxZ + 1; z <= maxZ + 2; z++) {
                    set(bp, b, x, y, z, Material.DEEPSLATE_TILE_WALL);
                }
            }
            place(bp, b, x, cy, maxZ + 2, Material.LANTERN, "hanging=false");
        }
    }

    // ---- firing line ----

    private static void firingLine(Blueprint bp, WarehouseGenerator.Site s, int minX, int maxX, int maxZ,
                                   int cx, int cy) {
        sandbags(bp, s, minX + 1, cx - 7, maxZ, cy, 0x51);
        sandbags(bp, s, cx + 7, maxX - 1, maxZ, cy, 0x52);
        // Ammo crates and lanterns tucked behind the barricade.
        for (int x : new int[]{cx - 13, cx - 8, cx + 8, cx + 13}) {
            crate(bp, s, x, cy, maxZ - 2);
            if (Math.abs(x - cx) == 13) lanternPost(bp, s, x, cy, maxZ - 3);
        }
        // Forward crate barricade on the hall floor in front of the stairs (staggered V).
        int fy = s.floorY() + 1;
        for (int x : new int[]{cx - 9, cx - 8, cx - 7, cx + 7, cx + 8, cx + 9}) {
            set(bp, s.bounds(), x, fy, -43, Material.NOTE_BLOCK);
            if (Math.abs(x - cx) == 8) set(bp, s.bounds(), x, fy + 1, -43, Material.NOTE_BLOCK);
        }
        for (int x : new int[]{cx - 11, cx + 11}) {
            set(bp, s.bounds(), x, fy, -44, Material.SMOOTH_STONE);
            slab(bp, s.bounds(), x, fy + 1, -44, Material.SMOOTH_STONE_SLAB, false);
        }
    }

    private static void sandbags(Blueprint bp, WarehouseGenerator.Site s, int x0, int x1, int z, int y, int seed) {
        Cuboid b = s.bounds();
        for (int x = x0; x <= x1; x++) {
            boolean post = x == x0 || x == x1;
            boolean birch = Math.floorMod(x, 4) == 0 && !post;
            if (birch) {
                set(bp, b, x, y, z, Material.STRIPPED_BIRCH_WOOD, "axis=x");
            } else {
                set(bp, b, x, y, z, Material.SMOOTH_SANDSTONE);
            }
            if (post) {
                set(bp, b, x, y + 1, z, Material.SANDSTONE_WALL);
                set(bp, b, x, y + 2, z, Material.SANDSTONE_WALL);
            } else if (Math.floorMod(x - x0, 5) != 2) {
                slab(bp, b, x, y + 1, z, Material.SMOOTH_SANDSTONE_SLAB, false);
            }
        }
    }

    // ---- supply cache (core) ----

    private static void cache(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        // Canopy pillars.
        for (int x : new int[]{cx - 4, cx + 4}) {
            for (int z : new int[]{cz - 2, cz + 2}) {
                set(bp, b, x, cy, z, Material.CHISELED_POLISHED_BLACKSTONE);
                for (int y = cy + 1; y <= cy + 3; y++) set(bp, b, x, y, z, Material.POLISHED_BLACKSTONE_WALL);
            }
        }
        // Thin copper canopy over the cache, with a beacon light in the middle.
        for (int x = cx - 5; x <= cx + 5; x++) {
            for (int z = cz - 3; z <= cz + 3; z++) {
                if (x == cx && z == cz) {
                    set(bp, b, x, cy + 4, z, Material.SEA_LANTERN);
                } else {
                    place(bp, b, x, cy + 4, z, Material.WAXED_WEATHERED_CUT_COPPER_SLAB, "type=bottom");
                }
            }
        }
        // Hanging lanterns under the canopy.
        for (int[] p : new int[][]{{cx - 2, cz}, {cx + 2, cz}, {cx, cz - 2}}) {
            place(bp, b, p[0], cy + 3, p[1], Material.LANTERN, "hanging=true");
        }
        // Caged core: the marker block itself plus iron bars on three sides (the south face stays open).
        set(bp, b, cx, cy, cz, Material.GLOWSTONE);
        for (int x = cx - 1; x <= cx + 1; x++) set(bp, b, x, cy, cz - 1, Material.IRON_BARS);
        set(bp, b, cx - 1, cy, cz, Material.IRON_BARS);
        set(bp, b, cx + 1, cy, cz, Material.IRON_BARS);
        // Supply crates flanking the cache.
        crate(bp, s, cx - 6, cy, cz - 1);
        crate(bp, s, cx + 6, cy, cz - 1);
        set(bp, b, cx - 6, cy + 1, cz - 1, Material.BARREL, "facing=up");
        set(bp, b, cx + 6, cy + 1, cz - 1, Material.BARREL, "facing=up");
    }

    // ---- command tent (west side of the platform) ----

    private static void commandTent(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        int x0 = cx - 17, x1 = cx - 10, z0 = cz - 3, z1 = cz + 4; // -17..-10, -61..-54
        tentShell(bp, s, x0, x1, z0, z1, cy, Material.BROWN_WOOL, Material.BROWN_CARPET, 0xC01);
        // Map table, radio and lockers inside.
        set(bp, b, cx - 14, cy, cz, Material.CARTOGRAPHY_TABLE);
        set(bp, b, cx - 13, cy, cz, Material.SPRUCE_FENCE);
        place(bp, b, cx - 13, cy + 1, cz, Material.DARK_OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
        set(bp, b, cx - 12, cy, cz, Material.NOTE_BLOCK);
        set(bp, b, cx - 12, cy + 1, cz, Material.IRON_BARS);
        set(bp, b, cx - 16, cy, cz - 2, Material.LECTERN, "facing=east");
        set(bp, b, cx - 16, cy, cz - 1, Material.BARREL, "facing=up");
        crate(bp, s, cx - 16, cy, cz + 2);
        crate(bp, s, cx - 15, cy, cz + 2);
        place(bp, b, cx - 13, cy + 3, cz + 1, Material.LANTERN, "hanging=true");
        place(bp, b, cx - 13, cy + 3, cz - 2, Material.LANTERN, "hanging=true");
    }

    // ---- medical tent (east side of the platform) ----

    private static void medicalTent(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        int x0 = cx + 10, x1 = cx + 17, z0 = cz - 3, z1 = cz + 4; // 10..17, -61..-54
        tentShell(bp, s, x0, x1, z0, z1, cy, Material.WHITE_WOOL, Material.WHITE_CARPET, 0xE0D);
        // Red cross on the roof.
        int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        for (int i = -2; i <= 2; i++) {
            set(bp, b, mx, cy + 4, mz + i, Material.RED_WOOL);
            set(bp, b, mx + i, cy + 4, mz, Material.RED_WOOL);
        }
        // Two cots along the back wall.
        cot(bp, s, x0 + 1, cy, z0 + 1);
        cot(bp, s, x0 + 4, cy, z0 + 1);
        // Medical supplies.
        set(bp, b, x1 - 1, cy, z0 + 1, Material.BARREL, "facing=up");
        set(bp, b, x1 - 2, cy, z0 + 1, Material.CAULDRON);
        set(bp, b, x1 - 1, cy, z1 - 1, Material.BREWING_STAND);
        set(bp, b, x0 + 2, cy, z1 - 1, Material.BARREL, "facing=up");
        place(bp, b, mx, cy + 3, mz, Material.LANTERN, "hanging=true");
        place(bp, b, mx, cy + 3, mz + 2, Material.LANTERN, "hanging=true");
    }

    private static void cot(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z) {
        Cuboid b = s.bounds();
        set(bp, b, x, y, z, Material.WHITE_WOOL);
        set(bp, b, x, y, z + 1, Material.WHITE_WOOL);
        place(bp, b, x, y + 1, z, Material.WHITE_CARPET, "");
        place(bp, b, x, y + 1, z + 1, Material.LIGHT_GRAY_CARPET, "");
    }

    /** Canvas tent: fence posts, a wool roof at y+4 and a carpet valance along the south edge. */
    private static void tentShell(Blueprint bp, WarehouseGenerator.Site s, int x0, int x1, int z0, int z1,
                                  int y, Material roof, Material valance, int seed) {
        Cuboid b = s.bounds();
        for (int x = x0; x <= x1; x++) {
            if ((x - x0) % 3 != 0 && x != x1) continue;
            for (int z : new int[]{z0, z1}) {
                for (int dy = 0; dy <= 3; dy++) set(bp, b, x, y + dy, z, Material.SPRUCE_FENCE);
            }
        }
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                double r = BuildShapes.rand(x, 4, z, seed);
                set(bp, b, x, y + 4, z, r < 0.14 ? Material.LIGHT_GRAY_WOOL : roof);
                if (z == z1 && (x - x0) % 2 == 0) place(bp, b, x, y + 3, z, valance, "");
            }
        }
    }

    // ---- generator station ----

    private static void generator(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        int gx = cx - 17, gz = cz + 6; // -17, -52
        set(bp, b, gx, cy, gz, Material.BLAST_FURNACE, "facing=south");
        set(bp, b, gx + 1, cy, gz, Material.SMOKER, "facing=south");
        set(bp, b, gx + 2, cy, gz, Material.CAULDRON);
        set(bp, b, gx, cy + 1, gz, Material.WAXED_EXPOSED_COPPER);
        place(bp, b, gx + 1, cy + 1, gz, Material.HOPPER, "facing=down");
        set(bp, b, gx + 2, cy + 1, gz, Material.BARREL, "facing=up");
        // Exhaust stack and conduit running along the platform edge toward the bulkhead.
        for (int y = cy + 2; y <= cy + 3; y++) set(bp, b, gx, y, gz, Material.IRON_BARS);
        for (int z = gz - 1; z >= cz - 3; z--) {
            set(bp, b, gx, cy + 2, z, Material.WAXED_EXPOSED_CUT_COPPER);
        }
        // Fuel drums beside the generator.
        set(bp, b, gx + 2, cy, gz - 1, Material.BARREL, "facing=up");
        set(bp, b, gx + 2, cy, gz - 2, Material.WATER_CAULDRON, "level=3");
    }

    // ---- ammo dump ----

    private static void ammoDump(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz, int cy) {
        Cuboid b = s.bounds();
        int ax = cx + 13, az = cz + 5; // 13, -53
        crate(bp, s, ax, cy, az);
        crate(bp, s, ax + 2, cy, az);
        set(bp, b, ax + 1, cy, az, Material.BARREL, "facing=up");
        set(bp, b, ax + 1, cy + 1, az, Material.BARREL, "facing=up");
        set(bp, b, ax + 3, cy, az, Material.NOTE_BLOCK);
        set(bp, b, ax + 4, cy, az + 1, Material.BARREL, "facing=up");
        set(bp, b, ax + 3, cy, az + 2, Material.NOTE_BLOCK);
        place(bp, b, ax + 1, cy + 2, az, Material.OAK_TRAPDOOR, "facing=north,half=bottom,open=true");
        // Ammo box objective sits just east of the cache: keep its cell clear and mark it with a crate lid.
        set(bp, b, cx + 4, cy - 1, cz + 1, Material.POLISHED_BLACKSTONE_BRICKS);
    }

    // ---- lights, towers and walls ----

    private static void floodlight(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z) {
        Cuboid b = s.bounds();
        set(bp, b, x, y, z, Material.SMOOTH_STONE);
        for (int dy = 1; dy <= 3; dy++) set(bp, b, x, y + dy, z, Material.IRON_BARS);
        set(bp, b, x, y + 4, z, Material.SEA_LANTERN);
        place(bp, b, x, y + 5, z, Material.IRON_TRAPDOOR, "facing=south,half=bottom,open=false");
    }

    private static void guardTower(Blueprint bp, WarehouseGenerator.Site s, int tx, int y, int tz) {
        Cuboid b = s.bounds();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = 0; dy <= 6; dy++) {
                    boolean corner = Math.abs(dx) == 1 && Math.abs(dz) == 1;
                    Material m;
                    if (dy == 6) m = Material.SPRUCE_PLANKS;
                    else if (corner) m = dy == 0 ? Material.DEEPSLATE_BRICKS : Material.CHISELED_STONE_BRICKS;
                    else {
                        double r = BuildShapes.rand(tx + dx, dy, tz + dz, 0x70E);
                        m = r < 0.5 ? Material.STONE_BRICKS : r < 0.72 ? Material.MOSSY_STONE_BRICKS
                                : r < 0.86 ? Material.CRACKED_STONE_BRICKS : Material.STONE;
                    }
                    set(bp, b, tx + dx, y + dy, tz + dz, m);
                }
            }
        }
        // Firing slits facing south and sideways.
        set(bp, b, tx, y + 4, tz + 1, Material.IRON_BARS);
        set(bp, b, tx - 1, y + 4, tz, Material.IRON_BARS);
        set(bp, b, tx + 1, y + 4, tz, Material.IRON_BARS);
        // Railing and roof over the platform.
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) == 1 || Math.abs(dz) == 1) {
                    if (dx == 0 && dz == 1) continue; // entry gap on the south side
                    set(bp, b, tx + dx, y + 7, tz + dz, Material.OAK_FENCE);
                }
            }
        }
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) == 1 && Math.abs(dz) == 1) set(bp, b, tx + dx, y + 8, tz + dz, Material.SPRUCE_FENCE);
                slab(bp, b, tx + dx, y + 9, tz + dz, Material.SPRUCE_SLAB, false);
            }
        }
        place(bp, b, tx, y + 8, tz, Material.LANTERN, "hanging=true");
        // Ladder up the north face.
        for (int dy = 0; dy <= 6; dy++) place(bp, b, tx, y + dy, tz - 2, Material.LADDER, "facing=south");
        // Sandbag nest at the tower foot facing the kill zone.
        sandbags(bp, s, tx - 2, tx + 2, tz + 2, y, 0x70F);
    }

    private static void bulkhead(Blueprint bp, WarehouseGenerator.Site s, int cx) {
        Cuboid b = s.bounds();
        int bz = s.wallMinZ() + 1; // -64
        for (int x = cx - 18; x <= cx + 18; x++) {
            for (int y = 100; y <= 108; y++) {
                boolean frame = x == cx - 18 || x == cx - 9 || x == cx || x == cx + 9 || x == cx + 18;
                Material m;
                if (frame) {
                    m = Material.DEEPSLATE_TILES;
                } else if (y == 100) {
                    m = Math.floorMod(x, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE;
                } else if (y == 108) {
                    m = Material.IRON_BLOCK;
                } else if (Math.abs(x - cx) % 9 >= 4 && Math.abs(x - cx) % 9 <= 5 && y >= 104 && y <= 106) {
                    m = Material.WAXED_EXPOSED_COPPER_GRATE;
                } else if (y >= 105 && BuildShapes.rand(x, y, bz, 0xB01D) < 0.2) {
                    m = Material.RAW_IRON_BLOCK;
                } else {
                    m = Material.IRON_BLOCK;
                }
                set(bp, b, x, y, bz, m);
            }
        }
        // Wall-mounted floodlights along the bulkhead top.
        for (int x : new int[]{cx - 13, cx, cx + 13}) {
            set(bp, b, x, 107, bz, Material.SEA_LANTERN);
            place(bp, b, x, 108, bz, Material.IRON_TRAPDOOR, "facing=south,half=bottom,open=false");
        }
    }

    private static void partition(Blueprint bp, WarehouseGenerator.Site s, int cx, int pz) {
        Cuboid b = s.bounds();
        for (int x = s.inMinX(); x <= cx - 19; x++) partitionCell(bp, b, x, pz, 0);
        for (int x = cx + 19; x <= s.inMaxX(); x++) partitionCell(bp, b, x, pz, 1);
    }

    private static void partitionCell(Blueprint bp, Cuboid b, int x, int z, int seed) {
        int y = 100;
        // Gate openings at x = +-25..26.
        if (Math.abs(x) == 25 || Math.abs(x) == 26) return;
        boolean post = Math.floorMod(x + 40, 5) == 0;
        if (post) {
            for (int dy = 0; dy <= 2; dy++) set(bp, b, x, y + dy, z, Material.DEEPSLATE_TILE_WALL);
            if (BuildShapes.rand(x, 1, z, seed + 0xF00) < 0.4) place(bp, b, x, y + 3, z, Material.LANTERN, "hanging=false");
            return;
        }
        for (int dy = 0; dy <= 1; dy++) set(bp, b, x, y + dy, z, Material.IRON_BARS);
        if (BuildShapes.rand(x, 2, z, seed + 0xF01) > 0.14) set(bp, b, x, y + 2, z, Material.IRON_BARS);
        if (BuildShapes.rand(x, 3, z, seed + 0xF02) < 0.55) place(bp, b, x, y + 3, z, Material.IRON_CHAIN, "axis=x");
    }

    // ---- flank staging props on the warehouse floor ----

    private static void flankStaging(Blueprint bp, WarehouseGenerator.Site s, int cx, int cz) {
        int fy = s.floorY() + 1; // 100
        // Sandbag fallback barricades in front of the partition on both flanks.
        sandbags(bp, s, cx - 36, cx - 28, -46, fy, 0x61);
        sandbags(bp, s, cx + 28, cx + 36, -46, fy, 0x62);

        // West flank: crate stacks, drums and a parked forklift.
        crateStack(bp, s, cx - 34, fy, cz - 2, 0xA1);
        crateStack(bp, s, cx - 33, fy, cz + 4, 0xA2);
        drums(bp, s, cx - 37, fy, cz - 8, 0xA3);
        forklift(bp, s, cx - 29, fy, cz + 4, BlockFace.EAST);
        pallets(bp, s, cx - 26, fy, cz - 6, 3);

        // East flank: pallet rows, drums, crates and a forklift.
        pallets(bp, s, cx + 25, fy, cz - 2, 4);
        crateStack(bp, s, cx + 30, fy, cz - 8, 0xB1);
        crateStack(bp, s, cx + 35, fy, cz + 2, 0xB2);
        drums(bp, s, cx + 37, fy, cz - 4, 0xB3);
        forklift(bp, s, cx + 27, fy, cz + 4, BlockFace.WEST);

        // Chain hoist hanging from a roof tie beam over the east flank.
        int hz = -48;
        for (int i = 0; i < 3; i++) place(bp, s.bounds(), cx + 26, 114 - i, hz, Material.IRON_CHAIN, "axis=y");
        place(bp, s.bounds(), cx + 26, 111, hz, Material.TRIPWIRE_HOOK, "facing=north,attached=false");
    }

    private static void crateStack(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z, int seed) {
        Cuboid b = s.bounds();
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                if (BuildShapes.rand(x + dx, 0, z + dz, seed) < 0.2) continue;
                boolean barrel = BuildShapes.rand(x + dx, 1, z + dz, seed) < 0.35;
                if (barrel) set(bp, b, x + dx, y, z + dz, Material.BARREL, "facing=up");
                else set(bp, b, x + dx, y, z + dz, Material.NOTE_BLOCK);
            }
        }
        if (BuildShapes.rand(x, 2, z, seed) < 0.7) {
            set(bp, b, x, y + 1, z, BuildShapes.rand(x, 3, z, seed) < 0.5 ? Material.NOTE_BLOCK : Material.BARREL,
                    BuildShapes.rand(x, 3, z, seed) < 0.5 ? "" : "facing=up");
        }
        if (BuildShapes.rand(x, 4, z, seed) < 0.4) {
            set(bp, b, x + 1, y + 1, z + 1, Material.OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
        }
    }

    private static void drums(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z, int seed) {
        Cuboid b = s.bounds();
        Material[] tops = {Material.BARREL, Material.CAULDRON, Material.WATER_CAULDRON, Material.BARREL};
        for (int i = 0; i < 4; i++) {
            int dx = (i == 0 || i == 3) ? 0 : 1;
            int dz = i < 2 ? 0 : 1;
            if (i == 3 && BuildShapes.rand(x, 0, z, seed) < 0.5) continue;
            Material m = tops[i];
            if (m == Material.BARREL) set(bp, b, x + dx, y, z + dz, m, "facing=up");
            else if (m == Material.WATER_CAULDRON) set(bp, b, x + dx, y, z + dz, m, "level=3");
            else set(bp, b, x + dx, y, z + dz, m);
        }
        if (BuildShapes.rand(x, 1, z, seed) < 0.5) set(bp, b, x, y + 1, z, Material.BARREL, "facing=up");
    }

    private static void pallets(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z, int count) {
        Cuboid b = s.bounds();
        for (int i = 0; i < count; i++) {
            int px = x + (i % 2) * 2;
            int pz = z + (i / 2) * 2;
            place(bp, b, px, y, pz, Material.OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
            if (i % 3 == 1) set(bp, b, px, y + 1, pz, Material.NOTE_BLOCK);
        }
    }

    /** Small forklift silhouette; forks point toward {@code facing}. */
    private static void forklift(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z, BlockFace facing) {
        Cuboid b = s.bounds();
        int dir = facing == BlockFace.EAST ? 1 : -1;
        int rear = x, mid = x + dir, front = x + dir * 2;
        for (int dz = 0; dz <= 1; dz++) {
            set(bp, b, rear, y, z + dz, Material.BLACK_CONCRETE);
            set(bp, b, rear, y + 1, z + dz, Material.BLACK_CONCRETE);
            set(bp, b, mid, y, z + dz, Material.YELLOW_CONCRETE);
            set(bp, b, mid, y + 1, z + dz, Material.YELLOW_CONCRETE);
            for (int dy = 0; dy <= 2; dy++) set(bp, b, front, y + dy, z + dz, Material.IRON_BARS);
            place(bp, b, front + dir, y, z + dz, Material.SMOOTH_STONE_SLAB, "type=top");
        }
        set(bp, b, mid, y + 2, z, Material.BLACK_WOOL);
        set(bp, b, mid, y + 2, z + 1, Material.BLACK_WOOL);
        place(bp, b, rear, y + 2, z, Material.IRON_BARS, "");
        place(bp, b, rear, y + 3, z, Material.SMOOTH_STONE_SLAB, "type=bottom");
    }

    // ---- small shared helpers ----

    private static void crate(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z) {
        set(bp, s.bounds(), x, y, z, Material.NOTE_BLOCK);
    }

    private static void lanternPost(Blueprint bp, WarehouseGenerator.Site s, int x, int y, int z) {
        Cuboid b = s.bounds();
        set(bp, b, x, y, z, Material.SPRUCE_FENCE);
        set(bp, b, x, y + 1, z, Material.SPRUCE_FENCE);
        place(bp, b, x, y + 2, z, Material.LANTERN, "hanging=false");
    }

    private static void set(Blueprint bp, Cuboid b, int x, int y, int z, Material m) {
        WarehouseGenerator.set(bp, b, x, y, z, m);
    }

    private static void set(Blueprint bp, Cuboid b, int x, int y, int z, Material m, String props) {
        WarehouseGenerator.set(bp, b, x, y, z, m, props);
    }

    private static void place(Blueprint bp, Cuboid b, int x, int y, int z, Material m, String props) {
        WarehouseGenerator.place(bp, b, x, y, z, m, props);
    }

    private static void slab(Blueprint bp, Cuboid b, int x, int y, int z, Material m, boolean top) {
        WarehouseGenerator.slab(bp, b, x, y, z, m, top);
    }
}
