package dev.laststand.setup;

import dev.laststand.map.BlockSpec;
import dev.laststand.map.Blueprint;
import dev.laststand.map.BuildShapes;
import dev.laststand.map.MapStarter;
import org.bukkit.Axis;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.BlockFace;

/**
 * Deterministic block layout for the lobby: a fortified survivor compound built around the
 * player spawn. A two-block-thick stone perimeter with corner watchtowers, a south gatehouse and
 * a barbed-wire wall top encloses a paved plaza with a signal-fire brazier, a two-storey command
 * post with a radio mast, a motor pool, a fenced generator/supply yard, a medical tent, barracks
 * tents and a fallback barrier line. Outside the gate lies a scarred wasteland apron with a
 * wrecked truck, jersey barriers and a breached barbed-wire fence.
 *
 * <p>The layout is written into a {@link Blueprint} (pure Java, unit-testable) and flushed into
 * the lobby world by {@link #build(World, double, double, double)}.
 */
public final class LobbyBuilder {
    /** Outer face of the perimeter wall (walls occupy |x|,|z| = 31..32). */
    public static final int WALL_OUTER = 32;
    /** Inner face of the perimeter wall: walkable yard spans |x|,|z| <= 30. */
    public static final int YARD_HALF = 30;
    /** Ground apron around the compound before the void takes over. */
    public static final int APRON = 44;
    /** Perimeter wall height in blocks. */
    public static final int WALL_HEIGHT = 7;

    private LobbyBuilder() {}

    /** Builds the lobby around the spawn block (sx, sy, sz); the floor sits at sy - 1. */
    public static void build(World world, double spawnX, double spawnY, double spawnZ) {
        Blueprint bp = blueprint((int) Math.floor(spawnX), (int) Math.floor(spawnY), (int) Math.floor(spawnZ));
        MapStarter.placeInto(world, bp);
    }

    /** Pure blueprint for the compound centred on the spawn block (sx, sy, sz). */
    public static Blueprint blueprint(int sx, int sy, int sz) {
        Blueprint bp = new Blueprint();
        Lot lot = new Lot(bp, sx, sy - 1, sz);
        ground(lot);
        pathsAndPlaza(lot);
        walls(lot);
        towers(lot);
        gatehouse(lot);
        headquarters(lot);
        motorPool(lot);
        supplyYard(lot);
        medicalBay(lot);
        barracks(lot);
        fallbackLine(lot);
        outsideDefences(lot);
        lamps(lot);
        bp.connectShapes();
        return bp;
    }

    // =====================================================================================
    // Ground, paths and plaza
    // =====================================================================================

    private static void ground(Lot lot) {
        for (int lx = -APRON; lx <= APRON; lx++) {
            for (int lz = -APRON; lz <= APRON; lz++) {
                boolean outside = Math.abs(lx) > WALL_OUTER || Math.abs(lz) > WALL_OUTER;
                if (outside) {
                    lot.set(lx, lot.fy, lz, wasteland(lx, lz));
                } else {
                    lot.set(lx, lot.fy, lz, yardGround(lx, lz));
                }
            }
        }
        // Shell craters in the wasteland.
        int[][] craters = {{-14, 39, 3}, {12, 42, 3}, {-20, 35, 2}, {18, 36, 2}, {0, 44, 2}};
        for (int i = 0; i < craters.length; i++) {
            int[] c = craters[i];
            for (int x = c[0] - c[2]; x <= c[0] + c[2]; x++) {
                for (int z = c[1] - c[2]; z <= c[1] + c[2]; z++) {
                    int dx = x - c[0], dz = z - c[1];
                    if (dx * dx + dz * dz > c[2] * c[2]) continue;
                    lot.set(x, lot.fy, z, BuildShapes.rand(x, 1, z, 0xC4A7 + i) < 0.5
                            ? Material.TUFF : Material.COBBLED_DEEPSLATE);
                }
            }
        }
    }

    private static Material yardGround(int lx, int lz) {
        double r = BuildShapes.rand(lx, 2, lz, 0x4A2D);
        if (r < 0.34) return Material.TUFF;
        if (r < 0.58) return Material.STONE;
        if (r < 0.74) return Material.ANDESITE;
        if (r < 0.86) return Material.COARSE_DIRT;
        return Material.COBBLED_DEEPSLATE;
    }

    private static Material wasteland(int lx, int lz) {
        double r = BuildShapes.rand(lx, 3, lz, 0xAA57);
        if (r < 0.30) return Material.COARSE_DIRT;
        if (r < 0.52) return Material.TUFF;
        if (r < 0.66) return Material.COBBLED_DEEPSLATE;
        if (r < 0.78) return Material.STONE;
        if (r < 0.88) return Material.BASALT;
        return Material.GRAY_CONCRETE;
    }

    private static void pathsAndPlaza(Lot lot) {
        int fy = lot.fy;
        // Central plaza (radius 7) with a polished ring and a brazier at (0, -9).
        BuildShapes.disc(lot.bp, lot.ox, fy, lot.oz, 7, Material.STONE_BRICKS);
        BuildShapes.ring(lot.bp, lot.ox, fy, lot.oz, 7, 1, Material.POLISHED_ANDESITE);
        BuildShapes.disc(lot.bp, lot.ox, fy, lot.oz, 2, Material.POLISHED_ANDESITE);
        lot.set(0, fy, 0, Material.CHISELED_STONE_BRICKS);

        // Paths: spine from the gate to the plaza and on to the command post, plus a cross path.
        path(lot, -2, 7, 2, 29);
        path(lot, -2, -17, 2, -7);
        path(lot, -16, -1, -8, 1);
        path(lot, 8, -1, 16, 1);
        for (int z = 7; z <= 29; z++) {
            lot.set(-3, fy, z, Material.POLISHED_ANDESITE);
            lot.set(3, fy, z, Material.POLISHED_ANDESITE);
        }
        for (int z = -17; z <= -7; z++) {
            lot.set(-3, fy, z, Material.POLISHED_ANDESITE);
            lot.set(3, fy, z, Material.POLISHED_ANDESITE);
        }
        for (int x = 8; x <= 16; x++) {
            lot.set(x, fy, -2, Material.POLISHED_ANDESITE);
            lot.set(x, fy, 2, Material.POLISHED_ANDESITE);
        }
        for (int x = -16; x <= -8; x++) {
            lot.set(x, fy, -2, Material.POLISHED_ANDESITE);
            lot.set(x, fy, 2, Material.POLISHED_ANDESITE);
        }
        // Hazard chevrons at the gate threshold.
        for (int x = -2; x <= 2; x++) {
            lot.set(x, fy, 30, Math.floorMod(x, 2) == 0 ? Material.YELLOW_CONCRETE : Material.BLACK_CONCRETE);
        }

        // Signal-fire brazier on a deepslate pad, with log benches to either side.
        for (int x = -1; x <= 1; x++) {
            for (int z = -10; z <= -8; z++) lot.set(x, fy, z, Material.DEEPSLATE_TILES);
        }
        lot.campfire(0, fy + 1, -9, Material.CAMPFIRE, BlockFace.NORTH, true);
        lot.log(-2, fy + 1, -9, Material.STRIPPED_SPRUCE_LOG, Axis.Z);
        lot.log(2, fy + 1, -9, Material.STRIPPED_SPRUCE_LOG, Axis.Z);
        for (int[] p : new int[][]{{-3, -11}, {3, -11}, {-3, -7}, {3, -7}}) {
            lampPost(lot, p[0], p[1]);
        }
    }

    private static void path(Lot lot, int x0, int z0, int x1, int z1) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++) {
                double r = BuildShapes.rand(x, 7, z, 0x9A7);
                Material m = r < 0.5 ? Material.STONE_BRICKS : r < 0.7 ? Material.ANDESITE
                        : r < 0.85 ? Material.STONE : Material.TUFF;
                lot.set(x, lot.fy, z, m);
            }
        }
    }

    // =====================================================================================
    // Perimeter wall, towers and gatehouse
    // =====================================================================================

    private static boolean isWallCell(int lx, int lz) {
        int ax = Math.abs(lx), az = Math.abs(lz);
        return (ax >= 31 && ax <= 32 && az <= 32) || (az >= 31 && az <= 32 && ax <= 32);
    }

    private static boolean inGateOpening(int lx, int lz, int y, int fy) {
        return Math.abs(lx) <= 2 && (lz == 31 || lz == 32) && y >= fy + 1 && y <= fy + 4;
    }

    private static void walls(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        for (int y = y0; y < y0 + WALL_HEIGHT; y++) {
            for (int lx = -WALL_OUTER; lx <= WALL_OUTER; lx++) {
                for (int lz = -WALL_OUTER; lz <= WALL_OUTER; lz++) {
                    if (!isWallCell(lx, lz)) continue;
                    if (inGateOpening(lx, lz, y, fy)) continue;
                    lot.set(lx, y, lz, wallMaterial(lx, y, lz, fy));
                }
            }
        }
        // Gate frame: iron columns, lintel and a half-raised portcullis.
        for (int y = y0; y <= y0 + 4; y++) {
            for (int lz = 31; lz <= 32; lz++) {
                lot.set(-3, y, lz, Material.IRON_BLOCK);
                lot.set(3, y, lz, Material.IRON_BLOCK);
            }
        }
        for (int lx = -3; lx <= 3; lx++) {
            for (int lz = 31; lz <= 32; lz++) {
                lot.set(lx, y0 + 4, lz, Material.IRON_BLOCK);
                if (Math.abs(lx) <= 2) lot.set(lx, y0 + 3, lz, Material.IRON_BARS);
            }
        }
        // Slits through both wall layers.
        for (int lx : new int[]{-24, -12, 12, 24}) {
            for (int lz : new int[]{-32, -31, 31, 32}) {
                if (isWallCell(lx, lz)) lot.set(lx, y0 + 3, lz, Material.IRON_BARS);
            }
        }
        for (int lz : new int[]{-24, -12, 12, 24}) {
            for (int lx : new int[]{-32, -31, 31, 32}) {
                if (isWallCell(lx, lz)) lot.set(lx, y0 + 3, lz, Material.IRON_BARS);
            }
        }
        // Pilasters on the inner face.
        for (int lx : new int[]{-24, -16, -8, 0, 8, 16, 24}) {
            pilaster(lot, lx, -YARD_HALF);
            if (Math.abs(lx) > 4) pilaster(lot, lx, YARD_HALF);
        }
        for (int lz : new int[]{-24, -16, -8, 0, 8, 16, 24}) {
            pilaster(lot, -YARD_HALF, lz);
            pilaster(lot, YARD_HALF, lz);
        }
        // Exterior buttresses.
        for (int lx : new int[]{-24, -16, -8, 8, 16, 24}) {
            buttress(lot, lx, -33);
            if (Math.abs(lx) > 5) buttress(lot, lx, 33);
        }
        for (int lz : new int[]{-24, -16, -8, 8, 16, 24}) {
            buttress(lot, -33, lz);
            buttress(lot, 33, lz);
        }
        // Barbed wire along the wall top: iron-bar rail, stone posts and a sagging chain strand.
        int rail = y0 + WALL_HEIGHT; // 71
        for (int lx = -WALL_OUTER; lx <= WALL_OUTER; lx++) {
            for (int lz : new int[]{-WALL_OUTER, WALL_OUTER}) {
                if (Math.floorMod(lx, 4) == 0) {
                    lot.set(lx, rail, lz, Material.STONE_BRICK_WALL);
                    lot.set(lx, rail + 1, lz, Material.STONE_BRICK_WALL);
                } else {
                    lot.set(lx, rail, lz, Material.IRON_BARS);
                }
                if (BuildShapes.rand(lx, 1, lz, 0x8A2B) < 0.65) {
                    lot.set(lx, rail + 1, lz, Material.IRON_CHAIN, "axis=x");
                }
            }
        }
        for (int lz = -WALL_OUTER; lz <= WALL_OUTER; lz++) {
            for (int lx : new int[]{-WALL_OUTER, WALL_OUTER}) {
                if (Math.floorMod(lz, 4) == 0) {
                    lot.set(lx, rail, lz, Material.STONE_BRICK_WALL);
                    lot.set(lx, rail + 1, lz, Material.STONE_BRICK_WALL);
                } else {
                    lot.set(lx, rail, lz, Material.IRON_BARS);
                }
                if (BuildShapes.rand(lx, 2, lz, 0x8A2B) < 0.65) {
                    lot.set(lx, rail + 1, lz, Material.IRON_CHAIN, "axis=z");
                }
            }
        }
    }

    private static Material wallMaterial(int lx, int y, int lz, int fy) {
        int rel = y - (fy + 1);
        if (rel <= 1) {
            double r = BuildShapes.rand(lx, y, lz, 0x100);
            return r < 0.22 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_TILES;
        }
        if (rel == 5) return Material.SMOOTH_STONE;
        if (rel == 6) {
            return BuildShapes.rand(lx, y, lz, 0x101) < 0.5 ? Material.CHISELED_STONE_BRICKS : Material.STONE_BRICKS;
        }
        double r = BuildShapes.rand(lx, y, lz, 0x102);
        if (rel == 2 && r < 0.16) return Material.MOSSY_STONE_BRICKS;
        if (r < 0.55) return Material.STONE_BRICKS;
        if (r < 0.70) return Material.STONE;
        if (r < 0.85) return Material.ANDESITE;
        if (r < 0.93) return Material.CRACKED_STONE_BRICKS;
        return Material.MOSSY_STONE_BRICKS;
    }

    private static void pilaster(Lot lot, int lx, int lz) {
        for (int y = lot.fy + 1; y <= lot.fy + 7; y++) {
            lot.set(lx, y, lz, y == lot.fy + 7 ? Material.CHISELED_STONE_BRICKS : Material.SMOOTH_STONE);
        }
    }

    private static void buttress(Lot lot, int lx, int lz) {
        for (int y = lot.fy + 1; y <= lot.fy + 5; y++) {
            lot.set(lx, y, lz, BuildShapes.rand(lx, y, lz, 0xB077) < 0.3 ? Material.MOSSY_STONE_BRICKS : Material.DEEPSLATE_BRICKS);
        }
        lot.slab(lx, lot.fy + 6, lz, Material.STONE_BRICK_SLAB, false);
    }

    private static void towers(Lot lot) {
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) tower(lot, sx * 31, sz * 31, sx, sz);
        }
    }

    private static void tower(Lot lot, int tx, int tz, int sx, int sz) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        int top = y0 + 9; // 73
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
                if (edge) {
                    for (int y = y0; y <= top; y++) {
                        Material m;
                        int rel = y - y0;
                        if (rel <= 1) m = Material.DEEPSLATE_TILES;
                        else if (corner) m = Material.CHISELED_STONE_BRICKS;
                        else if (rel == 6) m = Material.SMOOTH_STONE;
                        else if (rel == 9) m = Material.CHISELED_STONE_BRICKS;
                        else {
                            double r = BuildShapes.rand(tx + dx, y, tz + dz, 0x705);
                            m = r < 0.55 ? Material.STONE_BRICKS : r < 0.72 ? Material.STONE
                                    : r < 0.86 ? Material.ANDESITE : Material.CRACKED_STONE_BRICKS;
                        }
                        lot.set(tx + dx, y, tz + dz, m);
                    }
                }
                lot.set(tx + dx, top + 1, tz + dz, Material.SPRUCE_PLANKS); // deck at 74
            }
        }
        // Firing slits facing out of the compound.
        lot.set(tx, y0 + 6, tz + sz * 2, Material.IRON_BARS);
        lot.set(tx + sx * 2, y0 + 6, tz, Material.IRON_BARS);
        // Railing with an entry gap on the compound-facing side.
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.abs(dx) != 2 && Math.abs(dz) != 2) continue;
                boolean innerEntry = (dx == -sx * 2 && Math.abs(dz) <= 1) || (dz == -sz * 2 && Math.abs(dx) <= 1);
                if (innerEntry) continue;
                lot.set(tx + dx, top + 2, tz + dz, Material.OAK_FENCE);
            }
        }
        // Roof: stepped pyramid on four corner posts.
        for (int dx : new int[]{-2, 2}) {
            for (int dz : new int[]{-2, 2}) {
                lot.set(tx + dx, top + 2, tz + dz, Material.SPRUCE_FENCE);
                lot.set(tx + dx, top + 3, tz + dz, Material.SPRUCE_FENCE);
            }
        }
        pyramidRoof(lot, tx, top + 4, tz, 2, Material.SPRUCE_STAIRS, Material.SPRUCE_PLANKS);
        // Hanging lanterns under the roof.
        for (int dx : new int[]{-1, 1}) {
            for (int dz : new int[]{-1, 1}) lot.lantern(tx + dx, top + 3, tz + dz, true);
        }
        // Ladder up the compound-facing side.
        int lx = tx - sx * 3, lz = tz;
        for (int y = y0; y <= top + 1; y++) {
            lot.ladder(lx, y, lz, Material.LADDER, sx > 0 ? BlockFace.WEST : BlockFace.EAST);
        }
    }

    /** Stepped pyramid roof: stairs face outward on every ring, planks fill the interior. */
    private static void pyramidRoof(Lot lot, int cx, int y, int cz, int half, Material stairs, Material core) {
        for (int layer = 0; layer <= half; layer++) {
            int r = half - layer;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (r == 0) {
                        lot.set(cx, y + layer, cz, core);
                        continue;
                    }
                    boolean edgeX = Math.abs(dx) == r, edgeZ = Math.abs(dz) == r;
                    if (edgeX || edgeZ) {
                        BlockFace f = edgeZ ? (dz > 0 ? BlockFace.SOUTH : BlockFace.NORTH)
                                : (dx > 0 ? BlockFace.EAST : BlockFace.WEST);
                        lot.stairs(cx + dx, y + layer, cz + dz, stairs, f);
                    } else {
                        lot.set(cx + dx, y + layer, cz + dz, core);
                    }
                }
            }
        }
    }

    private static void gatehouse(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 6; // 69
        int top = fy + 10; // 73
        // Over-gate watch post spanning z 29..34.
        for (int y = y0; y <= top; y++) {
            for (int lx = -4; lx <= 4; lx++) {
                for (int lz = 29; lz <= 34; lz++) {
                    boolean edge = lx == -4 || lx == 4 || lz == 29 || lz == 34;
                    if (!edge) continue;
                    Material m;
                    int rel = y - y0;
                    if (rel == 0) m = Material.DEEPSLATE_TILES;
                    else if (rel == 4) m = Material.CHISELED_STONE_BRICKS;
                    else if (lx == -4 || lx == 4) m = BuildShapes.rand(lx, y, lz, 0x6A7E) < 0.5 ? Material.STONE_BRICKS : Material.STONE;
                    else m = BuildShapes.rand(lx, y, lz, 0x6A7E) < 0.6 ? Material.STONE_BRICKS : Material.ANDESITE;
                    lot.set(lx, y, lz, m);
                }
            }
        }
        // Windows looking north and south, and spotlights on the outer corners.
        for (int lx = -2; lx <= 2; lx++) {
            lot.set(lx, y0 + 2, 34, Material.IRON_BARS);
            lot.set(lx, y0 + 2, 29, Material.IRON_BARS);
        }
        for (int lz = 30; lz <= 33; lz++) {
            lot.set(-4, y0 + 2, lz, Material.IRON_BARS);
            lot.set(4, y0 + 2, lz, Material.IRON_BARS);
        }
        lot.set(-3, y0 + 3, 34, Material.SEA_LANTERN);
        lot.set(3, y0 + 3, 34, Material.SEA_LANTERN);
        // Roof deck and crenellated parapet.
        for (int lx = -4; lx <= 4; lx++) {
            for (int lz = 29; lz <= 34; lz++) lot.set(lx, top + 1, lz, Material.SPRUCE_PLANKS);
        }
        for (int lx = -4; lx <= 4; lx++) {
            for (int lz = 29; lz <= 34; lz++) {
                boolean edge = lx == -4 || lx == 4 || lz == 29 || lz == 34;
                if (edge && Math.floorMod(lx + lz, 2) == 0) lot.set(lx, top + 2, lz, Material.CHISELED_STONE_BRICKS);
            }
        }
        lot.lantern(0, top, 31, true);
        // Corbels under the overhang.
        for (int lx = -4; lx <= 4; lx += 2) {
            lot.slab(lx, y0 - 1, 30, Material.STONE_BRICK_SLAB, true);
            lot.slab(lx, y0 - 1, 33, Material.STONE_BRICK_SLAB, true);
        }
    }

    // =====================================================================================
    // Command post (north)
    // =====================================================================================

    private static void headquarters(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        int x0 = -13, x1 = 13, z0 = -30, z1 = -18;

        for (int y = y0; y <= fy + 9; y++) {
            for (int lx = x0; lx <= x1; lx++) {
                for (int lz = z0; lz <= z1; lz++) {
                    boolean edge = lx == x0 || lx == x1 || lz == z0 || lz == z1;
                    if (!edge) continue;
                    boolean corner = (lx == x0 || lx == x1) && (lz == z0 || lz == z1);
                    if (lz == z1 && (lx == -1 || lx == 0) && (y == y0 || y == y0 + 1)) continue; // doorway
                    if (hqWindow(lx, y, lz, fy)) {
                        lot.set(lx, y, lz, y <= fy + 3 ? Material.IRON_BARS : Material.GLASS);
                        continue;
                    }
                    if (corner) lot.set(lx, y, lz, Material.CHISELED_STONE_BRICKS);
                    else lot.set(lx, y, lz, hqWall(lx, y, lz, fy));
                }
            }
        }
        // Double front door (dark oak).
        lot.door(-1, y0, z1, Material.DARK_OAK_DOOR, BlockFace.SOUTH, false, false);
        lot.door(0, y0, z1, Material.DARK_OAK_DOOR, BlockFace.SOUTH, false, true);

        // Second-floor slab / ceiling and the roof deck.
        for (int lx = x0 + 1; lx <= x1 - 1; lx++) {
            for (int lz = z0 + 1; lz <= z1 - 1; lz++) {
                lot.set(lx, fy + 5, lz, Material.SPRUCE_PLANKS); // y 68
            }
        }
        for (int lx = x0; lx <= x1; lx++) {
            for (int lz = z0; lz <= z1; lz++) {
                double r = BuildShapes.rand(lx, 9, lz, 0x40F);
                lot.set(lx, fy + 9, lz, r < 0.55 ? Material.SMOOTH_STONE : r < 0.85 ? Material.STONE_BRICKS : Material.ANDESITE);
                boolean edge = lx == x0 || lx == x1 || lz == z0 || lz == z1;
                if (edge && Math.floorMod(lx + lz, 2) == 0) lot.set(lx, fy + 10, lz, Material.CHISELED_STONE_BRICKS);
            }
        }

        // Porch: two columns, a slab canopy and hanging lanterns.
        for (int[] p : new int[][]{{-3, -16}, {3, -16}}) {
            lot.set(p[0], y0, p[1], Material.CHISELED_STONE_BRICKS);
            for (int y = y0 + 1; y <= y0 + 3; y++) lot.set(p[0], y, p[1], Material.STONE_BRICKS);
        }
        for (int lx = -3; lx <= 3; lx++) {
            for (int lz = -17; lz <= -15; lz++) lot.slab(lx, fy + 5, lz, Material.STONE_BRICK_SLAB, true);
        }
        lot.lantern(-2, fy + 4, -16, true);
        lot.lantern(2, fy + 4, -16, true);

        // Ground-floor command centre: map table, radio, bookshelves and crates.
        lot.set(0, y0, -25, Material.SPRUCE_FENCE);
        lot.place(0, y0 + 1, -25, Material.DARK_OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
        lot.set(-2, y0, -25, Material.CARTOGRAPHY_TABLE);
        lot.set(2, y0, -25, Material.NOTE_BLOCK);
        lot.set(2, y0 + 1, -25, Material.IRON_BARS);
        for (int lx = -8; lx <= -4; lx++) {
            lot.set(lx, y0, -29, Material.BOOKSHELF);
            lot.set(lx, y0 + 1, -29, Material.BOOKSHELF);
        }
        for (int lx = 4; lx <= 8; lx++) {
            lot.set(lx, y0, -29, Material.BOOKSHELF);
            lot.set(lx, y0 + 1, -29, Material.BOOKSHELF);
        }
        lot.set(-11, y0, -29, Material.BARREL, "facing=up");
        lot.set(-11, y0, -28, Material.NOTE_BLOCK);
        lot.set(11, y0, -29, Material.BARREL, "facing=up");
        lot.set(11, y0 + 1, -29, Material.NOTE_BLOCK);
        lot.lantern(-6, fy + 4, -24, true);
        lot.lantern(6, fy + 4, -24, true);
        // Second-floor stores visible through the upper windows.
        for (int lx = -6; lx <= -4; lx++) lot.set(lx, y0 + 5, -29, Material.NOTE_BLOCK);
        lot.set(5, y0 + 5, -29, Material.BARREL, "facing=up");
        lot.set(6, y0 + 5, -29, Material.NOTE_BLOCK);
        lot.lantern(0, fy + 8, -24, true);
        lot.lantern(-8, fy + 8, -24, true);
        lot.lantern(8, fy + 8, -24, true);

        // Radio mast on the roof.
        for (int y = fy + 10; y <= fy + 19; y++) lot.set(9, y, -26, Material.IRON_BARS);
        for (int lx = 7; lx <= 11; lx++) {
            lot.set(lx, fy + 15, -26, Material.IRON_CHAIN, "axis=x");
            lot.set(lx, fy + 18, -26, Material.IRON_CHAIN, "axis=x");
        }
        lot.set(9, fy + 20, -26, Material.SEA_LANTERN);
        lot.set(9, fy + 21, -26, Material.LIGHTNING_ROD);
    }

    private static boolean hqWindow(int lx, int y, int lz, int fy) {
        int g0 = fy + 2, g1 = fy + 3;   // 65, 66
        int u0 = fy + 6, u1 = fy + 7;   // 69, 70
        if (lz == -18) {
            int a = Math.abs(lx);
            if ((y == g0 || y == g1) && (a == 5 || a == 6 || a == 9 || a == 10)) return true;
            if ((y == u0 || y == u1) && (a == 3 || a == 4 || a == 6 || a == 7 || a == 9 || a == 10)) return true;
        }
        if (Math.abs(lx) == 13) {
            boolean zOk = lz == -27 || lz == -26 || lz == -23 || lz == -22;
            if (zOk && ((y == g0 || y == g1) || (y == u0 || y == u1))) return true;
        }
        return false;
    }

    private static Material hqWall(int lx, int y, int lz, int fy) {
        int rel = y - (fy + 1);
        if (rel <= 1) return BuildShapes.rand(lx, y, lz, 0x40) < 0.3 ? Material.COBBLED_DEEPSLATE : Material.DEEPSLATE_TILES;
        if (rel == 7) return Material.SMOOTH_STONE;
        if (rel == 8) return Material.CHISELED_STONE_BRICKS;
        double r = BuildShapes.rand(lx, y, lz, 0x41);
        if (rel == 2 && r < 0.18) return Material.MOSSY_STONE_BRICKS;
        if (r < 0.55) return Material.STONE_BRICKS;
        if (r < 0.70) return Material.STONE;
        if (r < 0.85) return Material.ANDESITE;
        if (r < 0.93) return Material.CRACKED_STONE_BRICKS;
        return Material.MOSSY_STONE_BRICKS;
    }

    // =====================================================================================
    // Motor pool (south-west)
    // =====================================================================================

    private static void motorPool(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        // Open shed roof on log posts.
        for (int px : new int[]{-26, -20, -14}) {
            for (int pz : new int[]{10, 26}) {
                for (int y = y0; y <= y0 + 4; y++) lot.log(px, y, pz, Material.SPRUCE_LOG, Axis.Y);
            }
        }
        for (int lx = -27; lx <= -13; lx++) {
            for (int lz = 9; lz <= 27; lz++) {
                double r = BuildShapes.rand(lx, 5, lz, 0x5ED);
                Material m;
                if (r < 0.45) m = Material.WAXED_WEATHERED_CUT_COPPER;
                else if (r < 0.72) m = Material.WAXED_EXPOSED_CUT_COPPER;
                else if (r < 0.86) m = Material.WAXED_OXIDIZED_CUT_COPPER;
                else m = Material.WAXED_EXPOSED_COPPER_GRATE;
                lot.set(lx, y0 + 5, lz, m);
            }
        }
        // Armoured truck parked inside.
        truck(lot, -23, 14, true);
        // Workbench, tools and stock.
        lot.set(-25, y0, 11, Material.SMITHING_TABLE);
        lot.set(-24, y0, 11, Material.ANVIL);
        lot.set(-25, y0, 22, Material.BARREL, "facing=up");
        lot.set(-25, y0, 23, Material.BARREL, "facing=up");
        lot.set(-24, y0, 22, Material.CAULDRON);
        lot.set(-24, y0, 23, Material.WATER_CAULDRON, "level=3");
        lot.set(-25, y0 + 1, 22, Material.BARREL, "facing=up");
        crateStack(lot, -16, y0, 11, 0x611);
        crateStack(lot, -16, y0, 22, 0x612);
        lot.lantern(-20, y0 + 4, 18, true);
        lot.lantern(-20, y0 + 4, 12, true);
        // Sandbag line across the open front.
        sandbags(lot, -25, -15, 27, y0, 0x613);
    }

    /** Armoured truck, 5 long (x0..x0+4) by 2 wide (z0..z0+1). */
    private static void truck(Lot lot, int x0, int z0, boolean armoured) {
        int y0 = lot.fy + 1;
        for (int dx = 0; dx <= 4; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                boolean wheel = (dx == 0 || dx == 4);
                lot.set(x0 + dx, y0, z0 + dz, wheel ? Material.BLACK_CONCRETE : Material.GRAY_CONCRETE);
                if (dx == 0 && armoured) {
                    lot.set(x0 + dx, y0 + 1, z0 + dz, Material.LIGHT_GRAY_STAINED_GLASS);
                } else if (armoured) {
                    lot.set(x0 + dx, y0 + 1, z0 + dz, Material.IRON_BLOCK);
                } else {
                    lot.set(x0 + dx, y0 + 1, z0 + dz, dx <= 1 ? Material.GRAY_CONCRETE : Material.WAXED_EXPOSED_CUT_COPPER);
                }
                lot.set(x0 + dx, y0 + 2, z0 + dz, dx <= 1 ? Material.GRAY_CONCRETE : Material.IRON_BLOCK);
            }
        }
        lot.set(x0 + 3, y0 + 3, z0, Material.IRON_BARS);
        lot.set(x0 + 3, y0 + 3, z0 + 1, Material.IRON_BARS);
        if (!armoured) {
            // Wrecked: hood flipped open and a smashed windshield.
            lot.place(x0, y0 + 2, z0, Material.IRON_TRAPDOOR, "facing=north,half=top,open=true");
            lot.set(x0, y0 + 1, z0 + 1, Material.WAXED_EXPOSED_COPPER);
        }
    }

    // =====================================================================================
    // Supply and generator yard (north-west)
    // =====================================================================================

    private static void supplyYard(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        int x0 = -28, x1 = -14, z0 = -28, z1 = -12;
        // Chain-link fence with a gate gap on the east side (z -21..-20).
        fenceLine(lot, x0, z0, x1, z0, 0xF00);
        fenceLine(lot, x0, z1, x1, z1, 0xF01);
        fenceLine(lot, x0, z0, x0, z1, 0xF02);
        for (int lz = z0; lz <= z1; lz++) {
            if (lz == -21 || lz == -20) continue;
            fencePost(lot, x1, lz, 0xF03);
        }
        // Generator station.
        lot.set(-20, y0, -27, Material.BLAST_FURNACE, "facing=south");
        lot.set(-19, y0, -27, Material.SMOKER, "facing=south");
        lot.set(-18, y0, -27, Material.CAULDRON);
        lot.set(-20, y0 + 1, -27, Material.WAXED_EXPOSED_COPPER);
        lot.place(-19, y0 + 1, -27, Material.HOPPER, "facing=down");
        lot.set(-18, y0 + 1, -27, Material.BARREL, "facing=up");
        for (int y = y0 + 2; y <= y0 + 4; y++) lot.set(-20, y, -27, Material.IRON_BARS);
        // Fuel drums, crates and pallets.
        lot.set(-16, y0, -26, Material.BARREL, "facing=up");
        lot.set(-16, y0, -25, Material.BARREL, "facing=up");
        lot.set(-16, y0, -24, Material.WATER_CAULDRON, "level=3");
        crateStack(lot, -26, y0, -26, 0x701);
        crateStack(lot, -26, y0, -22, 0x702);
        crateStack(lot, -24, y0, -16, 0x703);
        for (int i = 0; i < 3; i++) {
            lot.place(-22 + i * 2, y0, -14, Material.OAK_TRAPDOOR, "facing=north,half=bottom,open=false");
        }
        lampPost(lot, -21, -20);
    }

    private static void fenceLine(Lot lot, int x0, int z0, int x1, int z1, int seed) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0));
        for (int i = 0; i <= steps; i++) {
            int x = x0 + Integer.signum(x1 - x0) * i;
            int z = z0 + Integer.signum(z1 - z0) * i;
            if (Math.floorMod(i, 4) == 0) {
                fencePost(lot, x, z, seed);
            } else {
                int y0 = lot.fy + 1;
                if (BuildShapes.rand(x, 1, z, seed) > 0.08) {
                    lot.set(x, y0, z, Material.IRON_BARS);
                    lot.set(x, y0 + 1, z, Material.IRON_BARS);
                }
                if (BuildShapes.rand(x, 2, z, seed) < 0.6) {
                    lot.set(x, y0 + 2, z, Material.IRON_CHAIN, "axis=" + (x0 == x1 ? "z" : "x"));
                }
            }
        }
    }

    private static void fencePost(Lot lot, int x, int z, int seed) {
        int y0 = lot.fy + 1;
        for (int y = y0; y <= y0 + 2; y++) lot.set(x, y, z, Material.ANDESITE_WALL);
        if (BuildShapes.rand(x, 0, z, seed) < 0.3) lot.lantern(x, y0 + 3, z, false);
    }

    // =====================================================================================
    // Medical bay (north-east)
    // =====================================================================================

    private static void medicalBay(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        int x0 = 15, x1 = 25, z0 = -27, z1 = -15;
        // Canvas canopy on fence posts, roof at y0+5 (69).
        for (int px = x0; px <= x1; px += 5) {
            for (int pz = z0; pz <= z1; pz += 6) {
                for (int y = y0; y <= y0 + 4; y++) lot.set(px, y, pz, Material.SPRUCE_FENCE);
            }
        }
        for (int px = x0; px <= x1; px += 5) {
            for (int pz = z0; pz <= z1; pz++) {
                if (pz != z0 && pz != z1 && pz != z0 + 6) continue;
                for (int y = y0; y <= y0 + 4; y++) lot.set(px, y, pz, Material.SPRUCE_FENCE);
            }
        }
        for (int lx = x0 - 1; lx <= x1 + 1; lx++) {
            for (int lz = z0 - 1; lz <= z1 + 1; lz++) {
                double r = BuildShapes.rand(lx, 5, lz, 0xE0D);
                lot.set(lx, y0 + 5, lz, r < 0.78 ? Material.WHITE_WOOL : Material.LIGHT_GRAY_WOOL);
            }
        }
        // Red cross on the roof.
        int mx = (x0 + x1) / 2, mz = (z0 + z1) / 2;
        for (int i = -2; i <= 2; i++) {
            lot.set(mx, y0 + 5, mz + i, Material.RED_WOOL);
            lot.set(mx + i, y0 + 5, mz, Material.RED_WOOL);
        }
        // Cots, medical supplies and work light.
        cot(lot, 17, y0, -25);
        cot(lot, 23, y0, -25);
        cot(lot, 17, y0, -19);
        lot.set(24, y0, -17, Material.BARREL, "facing=up");
        lot.set(24, y0, -18, Material.CAULDRON);
        lot.set(23, y0, -17, Material.BREWING_STAND);
        lot.set(22, y0, -17, Material.BARREL, "facing=up");
        lot.lantern(mx, y0 + 4, mz, true);
        lot.lantern(18, y0 + 4, -21, true);
        lot.lantern(22, y0 + 4, -21, true);

        // Water tower in the corner behind the med bay.
        int wx = 27, wz = -28;
        for (int dx : new int[]{0, 2}) {
            for (int dz : new int[]{0, 2}) {
                for (int y = y0; y <= y0 + 6; y++) lot.set(wx + dx, y, wz + dz, Material.IRON_BARS);
            }
        }
        for (int y = y0; y <= y0 + 6; y++) lot.set(wx + 1, y, wz + 1, Material.IRON_BARS);
        for (int y = y0 + 6; y <= y0 + 8; y++) {
            for (int dx = 0; dx <= 2; dx++) {
                for (int dz = 0; dz <= 2; dz++) lot.set(wx + dx, y, wz + dz, Material.WAXED_WEATHERED_CUT_COPPER);
            }
        }
        for (int dx = 0; dx <= 2; dx++) {
            for (int dz = 0; dz <= 2; dz++) lot.slab(wx + dx, y0 + 9, wz + dz, Material.SMOOTH_STONE_SLAB, false);
        }
        for (int y = y0; y <= y0 + 6; y++) lot.ladder(wx - 1, y, wz + 1, Material.LADDER, BlockFace.WEST);
    }

    private static void cot(Lot lot, int x, int y, int z) {
        lot.set(x, y, z, Material.WHITE_WOOL);
        lot.set(x, y, z + 1, Material.WHITE_WOOL);
        lot.place(x, y + 1, z, Material.WHITE_CARPET, "");
        lot.place(x, y + 1, z + 1, Material.LIGHT_GRAY_CARPET, "");
    }

    // =====================================================================================
    // Barracks (south-east)
    // =====================================================================================

    private static void barracks(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        tent(lot, 18, 15, Material.GREEN_WOOL, 0xB01);
        tent(lot, 25, 15, Material.BROWN_WOOL, 0xB02);
        tent(lot, 18, 23, Material.GREEN_WOOL, 0xB03);
        tent(lot, 25, 23, Material.BROWN_WOOL, 0xB04);
        // Campfire mess between the tents.
        lot.set(21, fy, 19, Material.CAMPFIRE, "facing=north,lit=true,signal_fire=false");
        for (int[] p : new int[][]{{-1, 0}, {1, 0}}) {
            lot.log(21 + p[0], fy, 19 + p[1], Material.STRIPPED_SPRUCE_LOG, Axis.Z);
        }
        lot.log(21, fy, 18, Material.STRIPPED_SPRUCE_LOG, Axis.X);
        // Supply stacks by the wall.
        crateStack(lot, 26, y0, 26, 0xB05);
        crateStack(lot, 27, y0, 13, 0xB06);
        lot.set(26, y0, 12, Material.BARREL, "facing=up");
    }

    /** 5x5 canvas tent with a 3x3 interior: cot and a crate. */
    private static void tent(Lot lot, int cx, int cz, Material wool, int seed) {
        int y0 = lot.fy + 1;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (!edge) continue;
                boolean post = (Math.abs(dx) == 2 && Math.abs(dz) == 2) || (dx == 0 && Math.abs(dz) == 2) || (dz == 0 && Math.abs(dx) == 2);
                boolean entry = dx == 0 && dz == 2;
                if (post && !entry) {
                    for (int y = y0; y <= y0 + 2; y++) lot.set(cx + dx, y, cz + dz, Material.SPRUCE_FENCE);
                }
            }
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                double r = BuildShapes.rand(cx + dx, 3, cz + dz, seed);
                lot.set(cx + dx, y0 + 3, cz + dz, r < 0.78 ? wool : Material.LIGHT_GRAY_WOOL);
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (edge && (dx + dz) % 2 == 0 && dz == 2) lot.place(cx + dx, y0 + 2, cz + dz, Material.BROWN_CARPET, "");
            }
        }
        // Interior: cot along the back and a crate in the corner.
        lot.set(cx - 1, y0, cz - 1, Material.WHITE_WOOL);
        lot.set(cx, y0, cz - 1, Material.WHITE_WOOL);
        lot.place(cx - 1, y0 + 1, cz - 1, Material.WHITE_CARPET, "");
        lot.set(cx + 1, y0, cz - 1, Material.NOTE_BLOCK);
        lot.lantern(cx, y0 + 2, cz, true);
    }

    // =====================================================================================
    // Fallback line and outside defences
    // =====================================================================================

    private static void fallbackLine(Lot lot) {
        int y0 = lot.fy + 1; // 64
        // Jersey barriers in front of the command post, leaving the central path open.
        jersey(lot, -12, -7, -14);
        jersey(lot, 7, 12, -14);
        sandbags(lot, -5, -4, -15, y0, 0xFB1);
        sandbags(lot, 4, 5, -15, y0, 0xFB2);
        // Sandbag nests against the perimeter walls.
        sandbags(lot, -29, -25, 0, y0, 0xFB3);
        sandbags(lot, 25, 29, 0, y0, 0xFB4);
        sandbags(lot, -4, 0, -29, y0, 0xFB5);
        sandbags(lot, 0, 4, 29, y0, 0xFB6);
    }

    private static void jersey(Lot lot, int x0, int x1, int z) {
        int y0 = lot.fy + 1;
        for (int x = x0; x <= x1; x++) {
            Material base = Math.floorMod(x, 3) == 0 ? Material.YELLOW_CONCRETE : Material.SMOOTH_STONE;
            lot.set(x, y0, z, base);
            lot.slab(x, y0 + 1, z, Material.SMOOTH_STONE_SLAB, false);
        }
    }

    private static void sandbags(Lot lot, int x0, int x1, int z, int y, int seed) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++) {
            boolean post = x == Math.min(x0, x1) || x == Math.max(x0, x1);
            if (!post && Math.floorMod(x, 4) == 0) {
                lot.set(x, y, z, Material.STRIPPED_BIRCH_WOOD, "axis=x");
            } else {
                lot.set(x, y, z, Material.SMOOTH_SANDSTONE);
            }
            if (post) {
                lot.set(x, y + 1, z, Material.SANDSTONE_WALL);
                lot.set(x, y + 2, z, Material.SANDSTONE_WALL);
            } else if (Math.floorMod(x, 5) != 2) {
                lot.slab(x, y + 1, z, Material.SMOOTH_SANDSTONE_SLAB, false);
            }
        }
    }

    private static void outsideDefences(Lot lot) {
        int fy = lot.fy;
        int y0 = fy + 1; // 64
        // Scarred road leading away from the gate.
        for (int z = 33; z <= 43; z++) {
            for (int x = -2; x <= 2; x++) {
                double r = BuildShapes.rand(x, 8, z, 0x0AD);
                lot.set(x, fy, z, r < 0.4 ? Material.TUFF : r < 0.7 ? Material.STONE : Material.COBBLED_DEEPSLATE);
            }
        }
        // Wrecked truck beside the road.
        truck(lot, 5, 37, false);
        lot.set(8, y0, 37, Material.COBWEB);
        // Jersey barriers funnelling toward the gate.
        jersey(lot, -9, -5, 39);
        jersey(lot, 5, 9, 39);
        // Czech hedgehogs.
        for (int[] p : new int[][]{{-11, 36}, {11, 36}, {-7, 43}, {7, 43}}) {
            lot.set(p[0], y0, p[1], Material.POLISHED_BLACKSTONE_WALL);
            lot.set(p[0], y0 + 1, p[1], Material.POLISHED_BLACKSTONE_WALL);
            lot.set(p[0] - 1, y0, p[1], Material.IRON_BARS);
            lot.set(p[0] + 1, y0, p[1], Material.IRON_BARS);
            lot.set(p[0], y0, p[1] - 1, Material.IRON_BARS);
            lot.set(p[0], y0, p[1] + 1, Material.IRON_BARS);
        }
        // Breached barbed-wire fence line across the apron.
        for (int x = -16; x <= 16; x++) {
            if (Math.abs(x) <= 3) continue; // road gap
            if (Math.abs(x) == 8 || Math.abs(x) == 14) continue; // breaches
            if (Math.floorMod(x, 4) == 0) {
                lot.set(x, y0, 44, Material.SPRUCE_FENCE);
                lot.set(x, y0 + 1, 44, Material.SPRUCE_FENCE);
                lot.set(x, y0 + 2, 44, Material.COBWEB);
            } else {
                lot.set(x, y0 + 1, 44, Material.IRON_BARS);
                if (BuildShapes.rand(x, 1, 44, 0x8A2C) < 0.7) lot.set(x, y0 + 2, 44, Material.IRON_CHAIN, "axis=x");
            }
        }
        // Dead bushes and scattered cobwebs.
        for (int i = 0; i < 18; i++) {
            int x = -22 + BuildShapes.randInt(i, 0, 1, 0xB05, 45);
            int z = 34 + BuildShapes.randInt(i, 1, 0, 0xB05, 10);
            if (Math.abs(x) <= 3) continue;
            if (lot.bp.isEmpty(lot.ox + x, y0, lot.oz + z)) lot.set(x, y0, z, Material.DEAD_BUSH);
        }
    }

    private static void lamps(Lot lot) {
        int[][] posts = {{-3, 10}, {3, 10}, {-3, 20}, {3, 20}, {-3, 26}, {3, 26},
                {-3, -4}, {3, -4}, {-3, -12}, {3, -12}, {-10, -3}, {10, -3}, {-10, 3}, {10, 3}};
        for (int[] p : posts) lampPost(lot, p[0], p[1]);
    }

    private static void lampPost(Lot lot, int x, int z) {
        int y0 = lot.fy + 1;
        lot.set(x, y0, z, Material.SPRUCE_FENCE);
        lot.set(x, y0 + 1, z, Material.SPRUCE_FENCE);
        lot.lantern(x, y0 + 2, z, false);
    }

    private static void crateStack(Lot lot, int x, int y, int z, int seed) {
        for (int dx = 0; dx <= 1; dx++) {
            for (int dz = 0; dz <= 1; dz++) {
                if (BuildShapes.rand(x + dx, 0, z + dz, seed) < 0.2) continue;
                boolean barrel = BuildShapes.rand(x + dx, 1, z + dz, seed) < 0.35;
                if (barrel) lot.set(x + dx, y, z + dz, Material.BARREL, "facing=up");
                else lot.set(x + dx, y, z + dz, Material.NOTE_BLOCK);
            }
        }
        if (BuildShapes.rand(x, 2, z, seed) < 0.7 && !lot.bp.isEmpty(lot.ox + x, y, lot.oz + z)) {
            if (BuildShapes.rand(x, 3, z, seed) < 0.5) lot.set(x, y + 1, z, Material.NOTE_BLOCK);
            else lot.set(x, y + 1, z, Material.BARREL, "facing=up");
        }
    }

    // =====================================================================================
    // Lot: local-coordinate view of the blueprint
    // =====================================================================================

    private static final class Lot {
        final Blueprint bp;
        final int ox, oz, fy;

        Lot(Blueprint bp, int ox, int fy, int oz) {
            this.bp = bp;
            this.ox = ox;
            this.fy = fy;
            this.oz = oz;
        }

        void set(int lx, int y, int lz, Material m) {
            bp.set(ox + lx, y, oz + lz, m);
        }

        void set(int lx, int y, int lz, Material m, String props) {
            bp.set(ox + lx, y, oz + lz, m, props);
        }

        void place(int lx, int y, int lz, Material m, String props) {
            bp.place(ox + lx, y, oz + lz, BlockSpec.of(m, props));
        }

        void slab(int lx, int y, int lz, Material m, boolean top) {
            bp.slab(ox + lx, y, oz + lz, m, top);
        }

        void stairs(int lx, int y, int lz, Material m, BlockFace facing) {
            bp.stairs(ox + lx, y, oz + lz, m, facing);
        }

        void log(int lx, int y, int lz, Material m, Axis axis) {
            bp.log(ox + lx, y, oz + lz, m, axis);
        }

        void door(int lx, int y, int lz, Material m, BlockFace facing, boolean open, boolean hingeRight) {
            bp.door(ox + lx, y, oz + lz, m, facing, open, hingeRight);
        }

        void ladder(int lx, int y, int lz, Material m, BlockFace facing) {
            bp.ladder(ox + lx, y, oz + lz, m, facing);
        }

        void campfire(int lx, int y, int lz, Material m, BlockFace facing, boolean lit) {
            bp.campfire(ox + lx, y, oz + lz, m, facing, lit);
        }

        void lantern(int lx, int y, int lz, boolean hanging) {
            bp.lantern(ox + lx, y, oz + lz, Material.LANTERN, hanging);
        }
    }
}
