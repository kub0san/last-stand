package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Build-piece shapes, facing and material choice. Pure: no Bukkit, so it is unit-tested. */
public final class PieceRules {
    private PieceRules() {}

    /** The piece the Build Tool places, cycled in this order. */
    public enum Piece {
        WALL("Wall"), RAMP("Ramp"), FLOOR("Floor"), CORNER("Corner");

        private final String label;
        Piece(String label) { this.label = label; }
        public String label() { return label; }
        public Piece next() { return values()[(ordinal() + 1) % values().length]; }
    }

    /** Horizontal facing from the player's yaw: the direction the piece grows. */
    public enum Facing {
        SOUTH(0, 1), WEST(-1, 0), NORTH(0, -1), EAST(1, 0);

        private final int dx, dz;
        Facing(int dx, int dz) { this.dx = dx; this.dz = dz; }
        public int dx() { return dx; }
        public int dz() { return dz; }

        /** Minecraft yaw: 0 = south, 90 = west, 180 = north, 270 = east. */
        public static Facing of(float yaw) {
            int quarter = Math.floorMod(Math.round(yaw / 90f), 4);
            return switch (quarter) {
                case 0 -> SOUTH;
                case 1 -> WEST;
                case 2 -> NORTH;
                default -> EAST;
            };
        }
    }

    /**
     * The blocks of a piece, ordered bottom to top, relative to {@code anchor}.
     * A wall is 2 wide x 3 high, perpendicular to the facing; a ramp is 2 wide and
     * 2 deep, one block higher per step away from the player; a floor is 2x2 flat;
     * a corner is the two diagonal blocks of that 2x2 square (no y offset).
     */
    public static List<BlockPos> offsets(Piece piece, Facing facing, BlockPos anchor) {
        int rx = facing.dz(), rz = -facing.dx(); // right of the facing direction
        List<BlockPos> out = new ArrayList<>();
        switch (piece) {
            case WALL -> {
                for (int y = 0; y < 3; y++) {
                    for (int w = 0; w < 2; w++) out.add(at(anchor, rx * w, y, rz * w));
                }
            }
            case RAMP -> {
                for (int step = 0; step < 2; step++) {
                    for (int w = 0; w < 2; w++) {
                        out.add(at(anchor, facing.dx() * step + rx * w, step, facing.dz() * step + rz * w));
                    }
                }
            }
            case FLOOR -> {
                for (int x = 0; x < 2; x++) {
                    for (int z = 0; z < 2; z++) out.add(at(anchor, x, 0, z));
                }
            }
            case CORNER -> {
                // The two diagonal blocks of the 2x2 floor square: (0,0) and (1,1).
                out.add(at(anchor, 0, 0, 0));
                out.add(at(anchor, 1, 0, 1));
            }
        }
        return List.copyOf(out);
    }

    private static BlockPos at(BlockPos anchor, int x, int y, int z) {
        return new BlockPos(anchor.x() + x, anchor.y() + y, anchor.z() + z);
    }

    /**
     * The most plentiful whitelisted material, or null when none is held.
     * {@code order} decides ties (the first name wins).
     */
    public static String material(Map<String, Integer> counts, List<String> order) {
        String best = null;
        int bestCount = 0;
        for (String name : order) {
            int count = counts.getOrDefault(name, 0);
            if (count > bestCount) {
                best = name;
                bestCount = count;
            }
        }
        return best;
    }
}
