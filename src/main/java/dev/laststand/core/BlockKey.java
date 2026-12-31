package dev.laststand.core;

/**
 * Packed block coordinate key (26 bits X, 26 bits Z, 12 bits Y biased by 2048).
 *
 * <p>Valid domain: x and z in [-33554432, 33554431], y in [-2048, 2047] — a
 * superset of Minecraft's world bounds. Out-of-range coordinates are rejected
 * rather than silently wrapping to a colliding key.
 */
public final class BlockKey {
    private BlockKey() {}

    public static long pack(int x, int y, int z) {
        if (x < -0x2000000 || x > 0x1FFFFFF
                || z < -0x2000000 || z > 0x1FFFFFF
                || y < -2048 || y > 2047) {
            throw new IllegalArgumentException(
                    "Block coordinate out of BlockKey domain: x=" + x + ", y=" + y + ", z=" + z);
        }
        return (((long) x & 0x3FFFFFFL) << 38)
                | (((long) z & 0x3FFFFFFL) << 12)
                | ((y + 2048L) & 0xFFFL);
    }

    public static int unpackX(long key) {
        return (int) (((key >>> 38) << 38) >> 38);
    }

    public static int unpackZ(long key) {
        return (int) ((((key >>> 12) & 0x3FFFFFFL) << 38) >> 38);
    }

    public static int unpackY(long key) {
        return (int) ((key & 0xFFFL) - 2048L);
    }
}
