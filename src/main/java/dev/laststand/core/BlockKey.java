package dev.laststand.core;

/** Packed block coordinate key (26 bits X, 26 bits Z, 12 bits Y biased by 2048). */
public final class BlockKey {
    private BlockKey() {}

    public static long pack(int x, int y, int z) {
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
