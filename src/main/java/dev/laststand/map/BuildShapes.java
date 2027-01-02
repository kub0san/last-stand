package dev.laststand.map;

import org.bukkit.Material;

/**
 * Small pure-Java construction helpers shared by the built-in structure generators: axis-aligned
 * boxes and frames, lines, discs and a deterministic position hash for weathering variation.
 * Every helper clips nothing on its own — generators clip to the map bounds at the call site.
 */
public final class BuildShapes {
    private BuildShapes() {}

    public static void box(Blueprint bp, int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        for (int x = Math.min(x0, x1); x <= Math.max(x0, x1); x++)
            for (int y = Math.min(y0, y1); y <= Math.max(y0, y1); y++)
                for (int z = Math.min(z0, z1); z <= Math.max(z0, z1); z++)
                    bp.set(x, y, z, m);
    }

    /** Box shell: every cell on the six faces, interior untouched. */
    public static void hollowBox(Blueprint bp, int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        int ax = Math.min(x0, x1), bx = Math.max(x0, x1);
        int ay = Math.min(y0, y1), by = Math.max(y0, y1);
        int az = Math.min(z0, z1), bz = Math.max(z0, z1);
        for (int x = ax; x <= bx; x++)
            for (int y = ay; y <= by; y++)
                for (int z = az; z <= bz; z++)
                    if (x == ax || x == bx || y == ay || y == by || z == az || z == bz) bp.set(x, y, z, m);
    }

    /** Axis-aligned line of blocks from one point to another (inclusive). */
    public static void line(Blueprint bp, int x0, int y0, int z0, int x1, int y1, int z1, Material m) {
        int dx = Integer.signum(x1 - x0), dy = Integer.signum(y1 - y0), dz = Integer.signum(z1 - z0);
        int x = x0, y = y0, z = z0;
        bp.set(x, y, z, m);
        while (x != x1 || y != y1 || z != z1) {
            if (x != x1) x += dx;
            if (y != y1) y += dy;
            if (z != z1) z += dz;
            bp.set(x, y, z, m);
        }
    }

    /** Filled horizontal disc centred on (cx, cz) at height y. */
    public static void disc(Blueprint bp, int cx, int y, int cz, int radius, Material m) {
        for (int x = cx - radius; x <= cx + radius; x++)
            for (int z = cz - radius; z <= cz + radius; z++)
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= radius * radius) bp.set(x, y, z, m);
    }

    /** Filled horizontal ring (annulus) centred on (cx, cz) at height y. */
    public static void ring(Blueprint bp, int cx, int y, int cz, int radius, int thickness, Material m) {
        int inner = radius - thickness;
        for (int x = cx - radius; x <= cx + radius; x++)
            for (int z = cz - radius; z <= cz + radius; z++) {
                int d2 = (x - cx) * (x - cx) + (z - cz) * (z - cz);
                if (d2 <= radius * radius && d2 > inner * inner) bp.set(x, y, z, m);
            }
    }

    /** Deterministic non-negative hash of a block position and seed. */
    public static int hash(int x, int y, int z, int seed) {
        int h = seed;
        h = h * 31 + x;
        h ^= h >>> 15;
        h *= 0x2c1b3c6d;
        h ^= h >>> 12;
        h = h * 31 + y;
        h ^= h >>> 13;
        h *= 0x297a2d39;
        h ^= h >>> 15;
        h = h * 31 + z;
        h ^= h >>> 16;
        return h & 0x7fffffff;
    }

    /** Deterministic value in [0, 1) for a position and seed. */
    public static double rand(int x, int y, int z, int seed) {
        return hash(x, y, z, seed) / (double) 0x80000000L;
    }

    /** Deterministic integer in [0, bound) for a position and seed. */
    public static int randInt(int x, int y, int z, int seed, int bound) {
        return bound <= 1 ? 0 : hash(x, y, z, seed) % bound;
    }
}
