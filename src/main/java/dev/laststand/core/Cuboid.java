package dev.laststand.core;

/** Inclusive block box. Corners may be given in any order. */
public record Cuboid(BlockPos min, BlockPos max) {
    public Cuboid {
        BlockPos a = min, b = max;
        min = new BlockPos(Math.min(a.x(), b.x()), Math.min(a.y(), b.y()), Math.min(a.z(), b.z()));
        max = new BlockPos(Math.max(a.x(), b.x()), Math.max(a.y(), b.y()), Math.max(a.z(), b.z()));
    }

    public static Cuboid around(BlockPos c, int radius, int top) {
        return around(c, radius, c.y(), top);
    }

    public static Cuboid around(BlockPos c, int radius, int bottom, int top) {
        return new Cuboid(new BlockPos(c.x() - radius, Math.min(bottom, top), c.z() - radius),
                new BlockPos(c.x() + radius, Math.max(bottom, top), c.z() + radius));
    }

    public boolean contains(BlockPos p) {
        return p.x() >= min.x() && p.x() <= max.x()
                && p.y() >= min.y() && p.y() <= max.y()
                && p.z() >= min.z() && p.z() <= max.z();
    }

    public boolean intersects(Cuboid other) {
        return min.x() <= other.max().x() && max.x() >= other.min.x()
                && min.y() <= other.max().y() && max.y() >= other.min.y()
                && min.z() <= other.max().z() && max.z() >= other.min.z();
    }
}
