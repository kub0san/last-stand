package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * Deterministic layout for the bundled {@code warehouse} structure: a rundown, rust-streaked
 * industrial hall with three zombie approach lanes (south gate, west loading dock, east service
 * dock) that converge on a single main corridor leading to a fortified survivor base at the
 * north end. Geometry is derived from the map definition (bounds, core, first spawn group);
 * every write is clipped to the map bounds.
 *
 * <p>Hall interior: 81 wide (x -40..40) by 129 long (z -64..64), 16-block walls and a pitched
 * truss roof with skylights. The defended base itself lives in {@link WarehouseBase}.
 */
public final class WarehouseGenerator {
    public static final int WALL_HEIGHT = 16;
    public static final int RIDGE_RISE = 10;
    public static final int GATE_HALF_WIDTH = 3;
    public static final int GATE_CLEAR_HEIGHT = 4;
    public static final int BREACH_HALF_WIDTH = 3;
    public static final int BREACH_CLEAR_HEIGHT = 4;
    public static final int WEST_DOCK_Z = 31;
    public static final int EAST_DOCK_Z = 11;
    public static final int RACK_HEIGHT = 4;

    private static final int FLOOR_SEED = 0x51A7;
    private static final int WALL_SEED = 0x9E37;
    private static final int ROOF_SEED = 0xC0DE;
    private static final int SKY_SEED = 0x5C1;
    private static final int RUST_SEED = 0x4F57;

    /** Shared geometry derived from the map definition, passed to the shell and base builders. */
    record Site(Cuboid bounds, int floorY, int wallY0, int wallTop, int roofBase,
                int wallMinX, int wallMaxX, int wallMinZ, int wallMaxZ,
                int inMinX, int inMaxX, int inMinZ, int inMaxZ, int gateX, BlockPos core) {
        int wallHeight() { return wallTop - wallY0 + 1; }
    }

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

    public static void build(MapDefinition def, Blueprint bp) {
        Cuboid b = def.bounds();
        int floorY = floorY(def);
        int wallY0 = floorY + 1;
        int wallTop = wallY0 + WALL_HEIGHT - 1;
        int roofBase = wallTop + 1;
        int wallMinX = b.min().x() + 1, wallMaxX = b.max().x() - 1;
        int wallMinZ = b.min().z() + 1, wallMaxZ = b.max().z() - 1;
        Site s = new Site(b, floorY, wallY0, wallTop, roofBase, wallMinX, wallMaxX, wallMinZ, wallMaxZ,
                wallMinX + 1, wallMaxX - 1, wallMinZ + 1, wallMaxZ - 1, firstSpawn(def).x(), def.core());
        floor(bp, s);
        floorDetails(bp, s);
        walls(bp, s);
        roof(bp, s);
        trusses(bp, s);
        racks(bp, s);
        docks(bp, s);
        WarehouseBase.build(bp, s, def);
    }

    // =====================================================================================
    // Floor
    // =====================================================================================

    private static void floor(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        for (int x = b.min().x(); x <= b.max().x(); x++) {
            for (int z = b.min().z(); z <= b.max().z(); z++) {
                Material m = insideHall(s, x, z) ? interiorFloor(x, z) : exteriorFloor(x, z);
                set(bp, b, x, s.floorY, z, m);
            }
        }
    }

    private static boolean insideHall(Site s, int x, int z) {
        return x >= s.inMinX && x <= s.inMaxX && z >= s.inMinZ && z <= s.inMaxZ;
    }

    static Material interiorFloor(int x, int z) {
        double r = BuildShapes.rand(x, 0, z, FLOOR_SEED);
        boolean seam = Math.floorMod(x + 3, 8) == 0 || Math.floorMod(z + 3, 8) == 0;
        if (seam) {
            if (r < 0.35) return Material.ANDESITE;
            if (r < 0.5) return Material.COBBLESTONE;
            return Material.GRAY_CONCRETE;
        }
        if (r < 0.46) return Material.LIGHT_GRAY_CONCRETE;
        if (r < 0.68) return Material.GRAY_CONCRETE;
        if (r < 0.80) return Material.STONE;
        if (r < 0.89) return Material.ANDESITE;
        if (r < 0.94) return Material.COBBLESTONE;
        if (r < 0.97) return Material.TUFF;
        return Material.ORANGE_TERRACOTTA;
    }

    private static Material exteriorFloor(int x, int z) {
        double r = BuildShapes.rand(x, 1, z, FLOOR_SEED + 5);
        if (r < 0.5) return Material.COBBLED_DEEPSLATE;
        if (r < 0.8) return Material.STONE;
        return Material.TUFF;
    }

    private static void floorDetails(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        int y = s.floorY;
        int gx = s.gateX;

        // Worn yellow safety lines flanking the central aisle.
        for (int z = -44; z <= 62; z++) {
            if (Math.floorMod(z, 4) >= 2) continue;
            set(bp, b, gx - 5, y, z, Material.YELLOW_CONCRETE);
            set(bp, b, gx + 5, y, z, Material.YELLOW_CONCRETE);
        }

        // Hazard chevrons at the kill-zone line in front of the base stairs.
        for (int x = gx - 5; x <= gx + 5; x++) {
            set(bp, b, x, y, -45, Math.floorMod(x, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE);
        }
        // Threshold stripes at the three entrances.
        for (int x = gx - GATE_HALF_WIDTH; x <= gx + GATE_HALF_WIDTH; x++) {
            set(bp, b, x, y, s.wallMaxZ - 2, Math.floorMod(x, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE);
        }
        for (int z = WEST_DOCK_Z - BREACH_HALF_WIDTH; z <= WEST_DOCK_Z + BREACH_HALF_WIDTH; z++) {
            set(bp, b, s.wallMinX + 2, y, z, Math.floorMod(z, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE);
        }
        for (int z = EAST_DOCK_Z - BREACH_HALF_WIDTH; z <= EAST_DOCK_Z + BREACH_HALF_WIDTH; z++) {
            set(bp, b, s.wallMaxX - 2, y, z, Math.floorMod(z, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE);
        }

        // Rust stains pooled around the racks and breaches.
        int[][] rust = {{-34, 24, 4}, {-22, -4, 4}, {26, 26, 4}, {22, -8, 4}, {-30, 50, 5}, {30, 50, 4},
                {-9, 46, 3}, {9, -10, 3}, {-36, 39, 3}, {34, 18, 3}, {-26, -34, 4}, {28, -34, 4}};
        for (int i = 0; i < rust.length; i++) {
            stain(bp, s, rust[i][0], rust[i][1], rust[i][2], 0x900 + i);
        }

        // Shallow puddles (waterlogged slabs set into the concrete).
        int[][] puddles = {{-33, 22, 3}, {-21, -6, 2}, {28, 28, 3}, {21, -9, 2}, {-28, 49, 3}, {29, 52, 3},
                {-7, 52, 2}, {8, -12, 2}, {-35, 42, 2}, {35, 20, 2}, {0, 36, 2}, {0, -8, 2}};
        for (int[] p : puddles) {
            for (int x = p[0] - p[2]; x <= p[0] + p[2]; x++) {
                for (int z = p[1] - p[2]; z <= p[1] + p[2]; z++) {
                    if (!insideHall(s, x, z)) continue;
                    if (Math.abs(x - gx) <= 5) continue; // keep the central lane readable
                    int dx = x - p[0], dz = z - p[1];
                    if (dx * dx + dz * dz > p[2] * p[2]) continue;
                    if (BuildShapes.rand(x, 2, z, FLOOR_SEED + 9) < 0.3) continue;
                    bp.place(x, y, z, BlockSpec.of(Material.STONE_SLAB, "type=bottom,waterlogged=true"));
                }
            }
        }

        // Floor drain grates along the aisle edges.
        int[][] drains = {{-5, -8}, {5, 8}, {-5, 32}, {5, 48}};
        for (int[] d : drains) {
            bp.place(gx + d[0], y, d[1], BlockSpec.of(Material.IRON_TRAPDOOR, "facing=north,half=bottom,open=false"));
        }
    }

    private static void stain(Blueprint bp, Site s, int cx, int cz, int radius, int seed) {
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                if (!insideHall(s, x, z)) continue;
                int dx = x - cx, dz = z - cz;
                if (dx * dx + dz * dz > radius * radius) continue;
                double r = BuildShapes.rand(x, 4, z, seed);
                if (r < 0.42) {
                    bp.set(x, s.floorY, z, Material.ORANGE_TERRACOTTA);
                } else if (r < 0.66) {
                    bp.set(x, s.floorY, z, Material.BROWN_TERRACOTTA);
                } else if (r < 0.78) {
                    bp.set(x, s.floorY, z, Material.GRANITE);
                }
            }
        }
    }

    // =====================================================================================
    // Walls
    // =====================================================================================

    private static void walls(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        int y0 = s.wallY0, y1 = s.wallTop;
        int gx = s.gateX;

        for (int y = y0; y <= y1; y++) {
            for (int x = s.wallMinX; x <= s.wallMaxX; x++) {
                // North wall (z = wallMinZ).
                set(bp, b, x, y, s.wallMinZ, wallMaterial(x, y, s.wallMinZ, 0));
                // South wall (z = wallMaxZ) with the main gate opening.
                if (!inGate(s, x, y)) set(bp, b, x, y, s.wallMaxZ, wallMaterial(x, y, s.wallMaxZ, 1));
            }
            for (int z = s.wallMinZ; z <= s.wallMaxZ; z++) {
                if (!inBreach(z, y, WEST_DOCK_Z, y0)) set(bp, b, s.wallMinX, y, z, wallMaterial(s.wallMinX, y, z, 2));
                if (!inBreach(z, y, EAST_DOCK_Z, y0)) set(bp, b, s.wallMaxX, y, z, wallMaterial(s.wallMaxX, y, z, 3));
            }
        }

        // Gate frame: iron columns, lintel and a half-lowered shutter.
        for (int y = y0; y <= y0 + GATE_CLEAR_HEIGHT; y++) {
            set(bp, b, gx - GATE_HALF_WIDTH - 1, y, s.wallMaxZ, Material.IRON_BLOCK);
            set(bp, b, gx + GATE_HALF_WIDTH + 1, y, s.wallMaxZ, Material.IRON_BLOCK);
        }
        for (int x = gx - GATE_HALF_WIDTH - 1; x <= gx + GATE_HALF_WIDTH + 1; x++) {
            set(bp, b, x, y0 + GATE_CLEAR_HEIGHT + 1, s.wallMaxZ, Material.IRON_BLOCK);
        }
        for (int x = gx - GATE_HALF_WIDTH; x <= gx + GATE_HALF_WIDTH; x++) {
            set(bp, b, x, y0 + GATE_CLEAR_HEIGHT, s.wallMaxZ, Material.IRON_BARS);
        }

        // Breach frames on the side walls (iron columns + lintel + rolled shutter stub).
        breachFrame(bp, s, s.wallMinX, WEST_DOCK_Z);
        breachFrame(bp, s, s.wallMaxX, EAST_DOCK_Z);

        // Structural pilasters on the inside face of every wall.
        for (int z : new int[]{-56, -40, -24, -8, 8, 24, 40, 56}) {
            if (Math.abs(z - WEST_DOCK_Z) > 4) pilaster(bp, s, s.wallMinX + 1, z);
            if (Math.abs(z - EAST_DOCK_Z) > 4) pilaster(bp, s, s.wallMaxX - 1, z);
        }
        for (int x : new int[]{-32, -16, 0, 16, 32}) {
            pilasterZ(bp, s, x, s.wallMinZ + 1);
            if (Math.abs(x - gx) > 5) pilasterZ(bp, s, x, s.wallMaxZ - 1);
        }

        // Exterior buttresses along the long walls.
        for (int z = -56; z <= 56; z += 16) {
            if (Math.abs(z - WEST_DOCK_Z) > 5) buttress(bp, s, s.wallMinX - 1, z);
            if (Math.abs(z - EAST_DOCK_Z) > 5) buttress(bp, s, s.wallMaxX + 1, z);
        }

        // High windows between pilasters, some boarded or smashed.
        for (int zc : new int[]{-48, -32, -16, 0, 16, 32, 48}) {
            windowZ(bp, s, s.wallMinX, zc, WEST_DOCK_Z, 0x21);
            windowZ(bp, s, s.wallMaxX, zc, EAST_DOCK_Z, 0x22);
        }
        for (int xc : new int[]{-32, -16, 0, 16, 32}) {
            windowX(bp, s, s.wallMinZ, xc, 0x23);
            if (Math.abs(xc - gx) > 5) windowX(bp, s, s.wallMaxZ, xc, 0x24);
        }

        // Rust streaks weeping down from the gutter band.
        rustStreaks(bp, s, true);
        rustStreaks(bp, s, false);
    }

    private static boolean inGate(Site s, int x, int y) {
        return Math.abs(x - s.gateX) <= GATE_HALF_WIDTH && y >= s.wallY0 && y < s.wallY0 + GATE_CLEAR_HEIGHT;
    }

    private static boolean inBreach(int z, int y, int dockZ, int y0) {
        return Math.abs(z - dockZ) <= BREACH_HALF_WIDTH && y >= y0 && y < y0 + BREACH_CLEAR_HEIGHT;
    }

    private static void breachFrame(Blueprint bp, Site s, int x, int dockZ) {
        int y0 = s.wallY0;
        for (int y = y0; y <= y0 + BREACH_CLEAR_HEIGHT + 1; y++) {
            set(bp, s.bounds(), x, y, dockZ - BREACH_HALF_WIDTH - 1, Material.IRON_BLOCK);
            set(bp, s.bounds(), x, y, dockZ + BREACH_HALF_WIDTH + 1, Material.IRON_BLOCK);
        }
        for (int z = dockZ - BREACH_HALF_WIDTH - 1; z <= dockZ + BREACH_HALF_WIDTH + 1; z++) {
            set(bp, s.bounds(), x, y0 + BREACH_CLEAR_HEIGHT + 1, z, Material.IRON_BLOCK);
            set(bp, s.bounds(), x, y0 + BREACH_CLEAR_HEIGHT, z, Material.IRON_BARS);
        }
    }

    private static void pilaster(Blueprint bp, Site s, int x, int z) {
        for (int y = s.wallY0; y <= s.wallTop; y++) {
            Material m = (y == s.wallY0 || y == s.wallTop) ? Material.IRON_BLOCK : Material.SMOOTH_STONE;
            set(bp, s.bounds(), x, y, z, m);
        }
    }

    private static void pilasterZ(Blueprint bp, Site s, int x, int z) {
        for (int y = s.wallY0; y <= s.wallTop; y++) {
            Material m = (y == s.wallY0 || y == s.wallTop) ? Material.IRON_BLOCK : Material.SMOOTH_STONE;
            set(bp, s.bounds(), x, y, z, m);
        }
    }

    private static void buttress(Blueprint bp, Site s, int x, int z) {
        int top = s.wallY0 + 7;
        for (int y = s.wallY0; y < top; y++) {
            set(bp, s.bounds(), x, y, z, Material.GRAY_CONCRETE);
        }
        slab(bp, s.bounds(), x, top, z, Material.SMOOTH_STONE_SLAB, false);
        set(bp, s.bounds(), x, s.floorY, z, Material.COBBLED_DEEPSLATE);
    }

    private static void windowZ(Blueprint bp, Site s, int x, int zc, int dockZ, int seed) {
        for (int z = zc - 2; z <= zc + 2; z++) {
            if (Math.abs(z - dockZ) <= BREACH_HALF_WIDTH + 1) return;
            if (isPilasterZ(z)) return;
        }
        boolean boarded = BuildShapes.rand(x, 0, zc, seed) < 0.3;
        boolean smashed = !boarded && BuildShapes.rand(x, 1, zc, seed) < 0.25;
        for (int y = s.wallY0 + 7; y <= s.wallY0 + 10; y++) {
            for (int z = zc - 2; z <= zc + 2; z++) {
                if (boarded) {
                    set(bp, s.bounds(), x, y, z, (z == zc - 2 || z == zc + 2 || y == s.wallY0 + 7) ? Material.SPRUCE_PLANKS : Material.SPRUCE_TRAPDOOR);
                    continue;
                }
                boolean frame = z == zc - 2 || z == zc + 2 || z == zc || y == s.wallY0 + 7;
                if (smashed && BuildShapes.rand(x, y, z, seed + 3) < 0.45) continue;
                set(bp, s.bounds(), x, y, z, frame ? Material.IRON_BARS
                        : (BuildShapes.rand(x, y, z, seed + 2) < 0.5 ? Material.GLASS : Material.LIGHT_GRAY_STAINED_GLASS));
            }
        }
    }

    private static boolean isPilasterZ(int z) {
        for (int p : new int[]{-56, -40, -24, -8, 8, 24, 40, 56}) if (Math.abs(z - p) <= 1) return true;
        return false;
    }

    private static void windowX(Blueprint bp, Site s, int z, int xc, int seed) {
        for (int x = xc - 2; x <= xc + 2; x++) {
            if (Math.abs(x - s.gateX) <= 5 && z == s.wallMaxZ) return;
            for (int p : new int[]{-32, -16, 0, 16, 32}) if (Math.abs(x - p) <= 1) return;
        }
        boolean boarded = BuildShapes.rand(xc, 0, z, seed) < 0.3;
        boolean smashed = !boarded && BuildShapes.rand(xc, 1, z, seed) < 0.25;
        for (int y = s.wallY0 + 7; y <= s.wallY0 + 10; y++) {
            for (int x = xc - 2; x <= xc + 2; x++) {
                if (boarded) {
                    set(bp, s.bounds(), x, y, z, (x == xc - 2 || x == xc + 2 || y == s.wallY0 + 7) ? Material.SPRUCE_PLANKS : Material.SPRUCE_TRAPDOOR);
                    continue;
                }
                boolean frame = x == xc - 2 || x == xc + 2 || x == xc || y == s.wallY0 + 7;
                if (smashed && BuildShapes.rand(x, y, z, seed + 3) < 0.45) continue;
                set(bp, s.bounds(), x, y, z, frame ? Material.IRON_BARS
                        : (BuildShapes.rand(x, y, z, seed + 2) < 0.5 ? Material.GLASS : Material.LIGHT_GRAY_STAINED_GLASS));
            }
        }
    }

    static Material wallMaterial(int x, int y, int z, int salt) {
        int seed = WALL_SEED + salt;
        if (y <= 100) return Material.POLISHED_DEEPSLATE;
        if (y <= 102) {
            double r = BuildShapes.rand(x, y, z, seed);
            if (r < 0.10) return Material.CRACKED_DEEPSLATE_BRICKS;
            if (r < 0.18) return Material.COBBLED_DEEPSLATE;
            return Material.DEEPSLATE_BRICKS;
        }
        if (y == 111) return Material.WAXED_OXIDIZED_COPPER; // gutter band
        if (y == 115) return Material.IRON_BLOCK; // eave beam
        if (y >= 112) {
            double r = BuildShapes.rand(x, y, z, seed + 7);
            if (r < 0.42) return Material.WAXED_WEATHERED_COPPER;
            if (r < 0.78) return Material.WAXED_OXIDIZED_COPPER;
            return Material.WAXED_EXPOSED_COPPER;
        }
        double r = BuildShapes.rand(x, y, z, seed + 3);
        if (r < 0.52) return Material.GRAY_CONCRETE;
        if (r < 0.78) return Material.LIGHT_GRAY_CONCRETE;
        if (r < 0.9) return Material.STONE;
        return Material.ANDESITE;
    }

    private static void rustStreaks(Blueprint bp, Site s, boolean alongZ) {
        Cuboid b = s.bounds();
        if (alongZ) {
            for (int x : new int[]{s.wallMinX, s.wallMaxX}) {
                for (int z = s.inMinZ; z <= s.inMaxZ; z++) {
                    if (BuildShapes.rand(x, 0, z, RUST_SEED + x) > 0.24) continue;
                    int len = 2 + BuildShapes.randInt(x, 1, z, RUST_SEED, 4);
                    for (int i = 0; i < len; i++) {
                        int y = 110 - i;
                        if (y < 103) break;
                        if (!isWallField(bp.materialAt(x, y, z))) continue;
                        double c = BuildShapes.rand(x, y, z, RUST_SEED + 5);
                        set(bp, b, x, y, z, c < 0.35 ? Material.WAXED_EXPOSED_COPPER
                                : c < 0.6 ? Material.WAXED_WEATHERED_COPPER : Material.RAW_IRON_BLOCK);
                    }
                }
            }
        } else {
            for (int z : new int[]{s.wallMinZ, s.wallMaxZ}) {
                for (int x = s.inMinX; x <= s.inMaxX; x++) {
                    if (BuildShapes.rand(x, 0, z, RUST_SEED + z) > 0.24) continue;
                    int len = 2 + BuildShapes.randInt(x, 1, z, RUST_SEED + 1, 4);
                    for (int i = 0; i < len; i++) {
                        int y = 110 - i;
                        if (y < 103) break;
                        if (!isWallField(bp.materialAt(x, y, z))) continue;
                        double c = BuildShapes.rand(x, y, z, RUST_SEED + 5);
                        set(bp, b, x, y, z, c < 0.35 ? Material.WAXED_EXPOSED_COPPER
                                : c < 0.6 ? Material.WAXED_WEATHERED_COPPER : Material.RAW_IRON_BLOCK);
                    }
                }
            }
        }
    }

    private static boolean isWallField(Material m) {
        return m == Material.GRAY_CONCRETE || m == Material.LIGHT_GRAY_CONCRETE || m == Material.STONE
                || m == Material.ANDESITE || m == Material.WAXED_OXIDIZED_COPPER || m == Material.WAXED_WEATHERED_COPPER;
    }

    // =====================================================================================
    // Roof, gables, trusses and lamps
    // =====================================================================================

    static int roofY(Site s, int x) {
        int half = (s.wallMaxX - s.wallMinX) / 2;
        int d = Math.abs(x - s.gateX);
        return s.roofBase + (int) Math.round((half - d) * (double) RIDGE_RISE / half);
    }

    private static void roof(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        int gx = s.gateX;
        // Roof plane.
        for (int x = s.wallMinX; x <= s.wallMaxX; x++) {
            int y = roofY(s, x);
            for (int z = s.wallMinZ; z <= s.wallMaxZ; z++) {
                if (skylight(s, x, z)) {
                    if (BuildShapes.rand(x, y, z, SKY_SEED) < 0.22) continue; // broken pane
                    set(bp, b, x, y, z, BuildShapes.rand(x, y, z, SKY_SEED + 1) < 0.5
                            ? Material.GLASS : Material.LIGHT_BLUE_STAINED_GLASS);
                } else {
                    set(bp, b, x, y, z, roofMaterial(x, y, z));
                }
            }
        }
        // Gable ends fill the triangle between wall top and roof line.
        for (int z : new int[]{s.wallMinZ, s.wallMaxZ}) {
            for (int x = s.wallMinX; x <= s.wallMaxX; x++) {
                int top = roofY(s, x) - 1;
                for (int y = s.roofBase; y <= top; y++) {
                    set(bp, b, x, y, z, gableMaterial(x, y, z));
                }
            }
        }
        // South gable window (iron-framed, partly smashed).
        for (int x = gx - 8; x <= gx + 8; x++) {
            for (int y = s.roofBase + 2; y <= s.roofBase + 5; y++) {
                if (y >= roofY(s, x) - 1) continue;
                boolean frame = Math.abs(x - gx) == 8 || y == s.roofBase + 2 || y == s.roofBase + 5 || x == gx || Math.abs(x - gx) == 4;
                if (!frame && BuildShapes.rand(x, y, s.wallMaxZ, 0x77) < 0.35) continue; // smashed pane
                set(bp, b, x, y, s.wallMaxZ, frame ? Material.IRON_BARS : Material.GRAY_STAINED_GLASS);
            }
        }
        // North gable vent, boarded over with closed trapdoors and planks.
        for (int x = gx - 6; x <= gx + 6; x++) {
            for (int y = s.roofBase + 2; y <= s.roofBase + 4; y++) {
                if (y >= roofY(s, x) - 1) continue;
                if ((x + y) % 2 == 0) place(bp, b, x, y, s.wallMinZ, Material.SPRUCE_TRAPDOOR, "facing=south,half=top,open=false");
                else set(bp, b, x, y, s.wallMinZ, Material.SPRUCE_PLANKS);
            }
        }
    }

    private static boolean skylight(Site s, int x, int z) {
        int dx = Math.abs(x - s.gateX);
        if (dx < 7 || dx > 12) return false;
        return (z >= -56 && z <= -44) || (z >= -30 && z <= -18) || (z >= 4 && z <= 18) || (z >= 34 && z <= 46);
    }

    private static Material roofMaterial(int x, int y, int z) {
        double r = BuildShapes.rand(x, y, z, ROOF_SEED);
        if (r < 0.52) return Material.WAXED_WEATHERED_COPPER;
        if (r < 0.78) return Material.WAXED_OXIDIZED_COPPER;
        if (r < 0.93) return Material.WAXED_EXPOSED_COPPER;
        return Material.RAW_IRON_BLOCK;
    }

    private static Material gableMaterial(int x, int y, int z) {
        double r = BuildShapes.rand(x, y, z, ROOF_SEED + 3);
        if (r < 0.45) return Material.GRAY_CONCRETE;
        if (r < 0.75) return Material.LIGHT_GRAY_CONCRETE;
        if (r < 0.9) return Material.WAXED_WEATHERED_COPPER;
        return Material.WAXED_OXIDIZED_COPPER;
    }

    private static void trusses(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        for (int z = s.inMinZ + 4; z <= s.inMaxZ - 4; z += 12) {
            // Tie beam across the hall at wall-top height.
            for (int x = s.inMinX; x <= s.inMaxX; x++) {
                set(bp, b, x, s.wallTop, z, Material.SPRUCE_PLANKS);
            }
            // Gusset plates on the beam.
            for (int x : new int[]{s.inMinX, s.gateX - 20, s.gateX, s.gateX + 20, s.inMaxX}) {
                set(bp, b, x, s.wallTop, z, Material.RAW_IRON_BLOCK);
            }
            // King post and rafters following the roof underside.
            for (int y = s.roofBase; y < roofY(s, s.gateX); y++) {
                set(bp, b, s.gateX, y, z, Material.SPRUCE_LOG, "axis=y");
            }
            for (int x = s.inMinX; x <= s.inMaxX; x++) {
                int y = roofY(s, x) - 1;
                if (y <= s.wallTop) continue;
                place(bp, b, x, y, z, Material.SPRUCE_SLAB, "type=top");
            }
            // Hanging lamps from the tie beam (some broken, leaving just the chain).
            int[] lampX = {s.gateX - 28, s.gateX - 14, s.gateX, s.gateX + 14, s.gateX + 28};
            for (int i = 0; i < lampX.length; i++) {
                int x = lampX[i];
                if (x < s.inMinX + 1 || x > s.inMaxX - 1) continue;
                double r = BuildShapes.rand(x, 5, z, 0x1A11);
                if (r < 0.2) continue; // lamp and chain gone
                place(bp, b, x, s.wallTop - 1, z, Material.IRON_CHAIN, "axis=y");
                if (r > 0.32) place(bp, b, x, s.wallTop - 2, z, Material.LANTERN, "hanging=true");
            }
        }
    }

    // =====================================================================================
    // Pallet racks
    // =====================================================================================

    private static void racks(Blueprint bp, Site s) {
        int gx = s.gateX;
        // Narrow strips flanking the central aisle.
        rackRow(bp, s, gx - 8, -16, 26, 11);
        rackRow(bp, s, gx - 8, 36, 62, 12);
        rackRow(bp, s, gx + 7, -16, 4, 13);
        rackRow(bp, s, gx + 7, 16, 62, 14);
        // West and east rack fields.
        for (int x0 : new int[]{-36, -32, -28, -24, -20}) {
            rackRow(bp, s, gx + x0, -16, 26, 20 + x0);
            rackRow(bp, s, gx + x0, 36, 62, 40 + x0);
        }
        for (int x0 : new int[]{20, 24, 28, 32, 36}) {
            rackRow(bp, s, gx + x0, -16, 4, 60 + x0);
            rackRow(bp, s, gx + x0, 16, 62, 80 + x0);
        }
    }

    private static void rackRow(Blueprint bp, Site s, int x0, int zFrom, int zTo, int seed) {
        int z = zFrom;
        while (z + 3 <= zTo) {
            int len = 5 + BuildShapes.randInt(x0, 0, z, seed, 3); // 5..7
            if (z + len - 1 > zTo) len = zTo - z + 1;
            if (len >= 4) rack(bp, s, x0, z, z + len - 1, seed + z * 7);
            z += len + 2 + BuildShapes.randInt(x0, 1, z, seed, 2); // 2..3 gap
        }
    }

    private static void rack(Blueprint bp, Site s, int x0, int z0, int z1, int seed) {
        Cuboid b = s.bounds();
        int y = s.floorY + 1;
        boolean ransacked = BuildShapes.rand(x0, 0, z0, seed) < 0.26;
        boolean collapsed = !ransacked && BuildShapes.rand(x0, 1, z0, seed) < 0.12;
        int mid = (z0 + z1) / 2;

        // Steel uprights at both ends and the middle.
        for (int z : new int[]{z0, mid, z1}) {
            for (int dx = 0; dx <= 1; dx++) {
                for (int dy = 0; dy <= RACK_HEIGHT; dy++) set(bp, b, x0 + dx, y + dy, z, Material.ANDESITE_WALL);
            }
        }
        // Shelf decks: thin timber plates at the top half of y+1 and y+3.
        for (int z = z0; z <= z1; z++) {
            for (int dx = 0; dx <= 1; dx++) {
                place(bp, b, x0 + dx, y + 1, z, Material.SPRUCE_TRAPDOOR, "facing=north,half=top,open=false");
                if (!collapsed) place(bp, b, x0 + dx, y + 3, z, Material.SPRUCE_TRAPDOOR, "facing=north,half=top,open=false");
            }
        }
        // Goods on the decks: crates, drums and hay bales, sparser in ransacked racks.
        for (int z = z0 + 1; z < z1; z++) {
            for (int dx = 0; dx <= 1; dx++) {
                double chance = ransacked ? 0.10 : 0.46;
                if (BuildShapes.rand(x0 + dx, 2, z, seed) < chance) {
                    set(bp, b, x0 + dx, y + 4, z, goods(x0 + dx, 4, z, seed));
                }
                if (!collapsed && BuildShapes.rand(x0 + dx, 3, z, seed) < (ransacked ? 0.08 : 0.42)) {
                    set(bp, b, x0 + dx, y + 2, z, goods(x0 + dx, 2, z, seed + 1));
                }
            }
        }
        // Ransacked racks spill a little stock onto the floor beside them.
        if ((ransacked || collapsed) && BuildShapes.rand(x0, 6, z0, seed) < 0.6) {
            int side = BuildShapes.rand(x0, 7, z0, seed) < 0.5 ? -1 : 2;
            int fx = x0 + side, fz = z0 + 1 + BuildShapes.randInt(x0, 8, z0, seed, Math.max(1, z1 - z0 - 1));
            if (insideHall(s, fx, fz) && bp.isEmpty(fx, y, fz)) {
                bp.set(fx, y, fz, BuildShapes.rand(x0, 9, z0, seed) < 0.5 ? Material.BARREL : Material.NOTE_BLOCK);
            }
        }
    }

    private static Material goods(int x, int y, int z, int seed) {
        double r = BuildShapes.rand(x, y, z, seed + 0x600D);
        if (r < 0.42) return Material.BARREL;
        if (r < 0.74) return Material.NOTE_BLOCK;
        if (r < 0.9) return Material.OAK_PLANKS;
        return Material.HAY_BLOCK;
    }

    // =====================================================================================
    // Loading docks, breach rubble and gate debris
    // =====================================================================================

    private static void docks(Blueprint bp, Site s) {
        Cuboid b = s.bounds();
        int y0 = s.wallY0;
        int gx = s.gateX;

        // West dock platforms beside the breach lane (z 20..26 and 36..42).
        dockPlatform(bp, s, s.inMinX, s.inMinX + 2, 20, 26, BlockFace.EAST);
        dockPlatform(bp, s, s.inMinX, s.inMinX + 2, 36, 42, BlockFace.EAST);
        // East dock platforms beside the service lane (z 0..6 and 16..22).
        dockPlatform(bp, s, s.inMaxX - 2, s.inMaxX, 0, 6, BlockFace.WEST);
        dockPlatform(bp, s, s.inMaxX - 2, s.inMaxX, 16, 22, BlockFace.WEST);

        // Rubble spilling in from the breaches (kept clear of the lanes).
        rubble(bp, s, s.wallMinX + 1, WEST_DOCK_Z - 5, 0x31);
        rubble(bp, s, s.wallMinX + 1, WEST_DOCK_Z + 5, 0x32);
        rubble(bp, s, s.wallMaxX - 1, EAST_DOCK_Z - 5, 0x33);
        rubble(bp, s, s.wallMaxX - 1, EAST_DOCK_Z + 5, 0x34);
        rubble(bp, s, gx - 5, s.wallMaxZ - 2, 0x35);
        rubble(bp, s, gx + 5, s.wallMaxZ - 2, 0x36);

        // A fallen copper girder leaning against the south-west wall.
        for (int z = s.inMaxZ - 10; z <= s.inMaxZ - 4; z++) {
            set(bp, b, s.inMinX, s.floorY + 1, z, Material.WAXED_EXPOSED_CUT_COPPER);
        }
        for (int z = s.inMaxZ - 10; z <= s.inMaxZ - 8; z++) {
            set(bp, b, s.inMinX, s.floorY + 2, z, Material.WAXED_EXPOSED_CUT_COPPER);
        }
    }

    private static void dockPlatform(Blueprint bp, Site s, int x0, int x1, int z0, int z1, BlockFace edge) {
        Cuboid b = s.bounds();
        int y = s.floorY + 1; // dock blocks sit one above the floor; top surface is y + 1
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                set(bp, b, x, y, z, (x + z) % 5 == 0 ? Material.STONE_BRICKS : Material.SMOOTH_STONE);
            }
        }
        // Dock bumpers on the lane-facing edge.
        int bx = edge == BlockFace.EAST ? x1 : x0;
        for (int z = z0; z <= z1; z += 3) {
            set(bp, b, bx, y, z, Material.BLACK_CONCRETE);
        }
        // Pallets and a crate or two on the dock.
        int px = x0 + 1, pz = z0 + 2;
        place(bp, b, px, y + 1, pz, Material.OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
        if (BuildShapes.rand(x0, 3, z0, 0xD0C) < 0.7) set(bp, b, px, y + 1, z0 + 4, Material.BARREL, "facing=up");
    }

    private static void rubble(Blueprint bp, Site s, int x, int z, int seed) {
        Cuboid b = s.bounds();
        int y = s.floorY + 1;
        Material[] mats = {Material.COBBLESTONE, Material.CRACKED_STONE_BRICKS, Material.TUFF, Material.COBBLED_DEEPSLATE};
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                double r = BuildShapes.rand(x + dx, 0, z + dz, seed);
                if (r < 0.45) continue;
                if (bp.isEmpty(x + dx, y, z + dz)) set(bp, b, x + dx, y, z + dz, mats[BuildShapes.randInt(x + dx, 1, z + dz, seed, mats.length)]);
                if (r > 0.8 && bp.isEmpty(x + dx, y + 1, z + dz)) set(bp, b, x + dx, y + 1, z + dz, mats[BuildShapes.randInt(x + dx, 2, z + dz, seed, 2)]);
            }
        }
    }

    // =====================================================================================
    // Shared helpers
    // =====================================================================================

    static void set(Blueprint bp, Cuboid b, int x, int y, int z, Material m) {
        if (b.contains(new BlockPos(x, y, z))) bp.set(x, y, z, m);
    }

    static void set(Blueprint bp, Cuboid b, int x, int y, int z, Material m, String props) {
        if (b.contains(new BlockPos(x, y, z))) bp.set(x, y, z, m, props);
    }

    static void place(Blueprint bp, Cuboid b, int x, int y, int z, Material m, String props) {
        if (b.contains(new BlockPos(x, y, z))) bp.place(x, y, z, BlockSpec.of(m, props));
    }

    static void stairs(Blueprint bp, Cuboid b, int x, int y, int z, Material m, BlockFace facing) {
        if (b.contains(new BlockPos(x, y, z))) bp.stairs(x, y, z, m, facing);
    }

    static void slab(Blueprint bp, Cuboid b, int x, int y, int z, Material m, boolean top) {
        if (b.contains(new BlockPos(x, y, z))) bp.slab(x, y, z, m, top);
    }

    static BlockPos firstSpawn(MapDefinition def) {
        for (SpawnGroup g : def.spawnGroups()) {
            if (!g.locations().isEmpty()) return g.locations().get(0);
        }
        return def.core();
    }
}
