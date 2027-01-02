package dev.laststand.core;

import java.util.List;

/**
 * Ordered waypoint route followed by zombies whose spawn group is bound to a map path.
 * Pure logic: holds the current waypoint index and advances when the zombie comes within the
 * advance radius. Once finished the zombie resumes its normal core behaviour.
 */
public final class PathRoute {
    private final List<BlockPos> waypoints;
    private final double advanceRadius;
    private int index;

    public PathRoute(List<BlockPos> waypoints, double advanceRadius) {
        if (waypoints == null || waypoints.isEmpty()) {
            throw new IllegalArgumentException("path needs at least one waypoint");
        }
        if (!(advanceRadius > 0) || !Double.isFinite(advanceRadius)) {
            throw new IllegalArgumentException("advance radius must be positive");
        }
        this.waypoints = List.copyOf(waypoints);
        this.advanceRadius = advanceRadius;
    }

    /** The waypoint the zombie is currently heading for (the last one once finished). */
    public BlockPos current() {
        return waypoints.get(Math.min(index, waypoints.size() - 1));
    }

    /** True once every waypoint has been reached. */
    public boolean finished() { return index >= waypoints.size(); }

    /** Index of the current waypoint; equals {@link #size()} when finished. */
    public int index() { return Math.min(index, waypoints.size()); }

    public int size() { return waypoints.size(); }

    public double advanceRadius() { return advanceRadius; }

    /**
     * Advances past every waypoint the given position is within the advance radius of.
     *
     * @return true when the current waypoint changed
     */
    public boolean update(double x, double y, double z) {
        boolean moved = false;
        while (!finished()) {
            BlockPos wp = current();
            double dx = wp.x() + 0.5 - x;
            double dy = wp.y() - y;
            double dz = wp.z() + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz > advanceRadius * advanceRadius) break;
            index++;
            moved = true;
        }
        return moved;
    }
}
