package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.List;

/** One named zombie route from a spawn group toward the base. */
public record MapPath(String id, List<BlockPos> waypoints, double advanceRadius) {
    public MapPath {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("path id is required");
        if (waypoints == null || waypoints.isEmpty()) {
            throw new IllegalArgumentException("path " + id + " needs at least one waypoint");
        }
        if (!(advanceRadius > 0) || !Double.isFinite(advanceRadius)) {
            throw new IllegalArgumentException("path " + id + " advance radius must be positive");
        }
        waypoints = List.copyOf(waypoints);
    }
}
