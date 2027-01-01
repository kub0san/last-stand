package dev.laststand.setup;

import org.bukkit.Material;
import org.bukkit.World;

/** Deterministic block layout for the lobby: platform, perimeter wall, corner pillars and lit floor accents. */
public final class LobbyBuilder {
    public static final int HALF_SIZE = 16;
    public static final int WALL_HEIGHT = 4;
    private static final int[] ACCENT_OFFSETS = {-8, 8};

    @FunctionalInterface
    public interface BlockWriter {
        void set(int x, int y, int z, Material material);
    }

    private LobbyBuilder() {}

    public static void build(World world, double spawnX, double spawnY, double spawnZ) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        build((int) Math.floor(spawnX), (int) Math.floor(spawnY), (int) Math.floor(spawnZ), (x, y, z, material) -> {
            if (y >= minY && y <= maxY) world.getBlockAt(x, y, z).setType(material, false);
        });
    }

    /** Enumerates the lobby layout around the spawn block (sx, sy, sz); the platform sits at sy - 1. */
    public static void build(int sx, int sy, int sz, BlockWriter writer) {
        int floorY = sy - 1;
        for (int dx = -HALF_SIZE; dx <= HALF_SIZE; dx++) {
            for (int dz = -HALF_SIZE; dz <= HALF_SIZE; dz++) {
                boolean edge = Math.abs(dx) == HALF_SIZE || Math.abs(dz) == HALF_SIZE;
                boolean corner = Math.abs(dx) == HALF_SIZE && Math.abs(dz) == HALF_SIZE;
                writer.set(sx + dx, floorY, sz + dz, Material.STONE_BRICKS);
                if (corner) {
                    for (int dy = 1; dy <= WALL_HEIGHT + 2; dy++) {
                        writer.set(sx + dx, floorY + dy, sz + dz, Material.SEA_LANTERN);
                    }
                } else if (edge) {
                    for (int dy = 1; dy <= WALL_HEIGHT; dy++) {
                        writer.set(sx + dx, floorY + dy, sz + dz, Material.SMOOTH_QUARTZ);
                    }
                }
            }
        }
        for (int dx : ACCENT_OFFSETS) {
            for (int dz : ACCENT_OFFSETS) {
                writer.set(sx + dx, floorY, sz + dz, Material.SEA_LANTERN);
            }
        }
    }
}
