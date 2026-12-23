package dev.laststand.core;

/** When a zombie should re-issue its path: only after a change, and never more than once per interval. */
public final class PathPolicy {
    /** Longest a perfectly good path is left alone before it is re-issued anyway. */
    public static final long FALLBACK_TICKS = 40;

    private PathPolicy() {}

    /**
     * @param targetChanged  the chosen target differs from the one the last path was for
     * @param goalMoved      the goal is more than two blocks from the last path's goal
     * @param hasPath        the pathfinder still has a path
     * @param ticksSinceRepath ticks since the last path was issued
     */
    public static boolean shouldRepath(boolean targetChanged, boolean goalMoved, boolean hasPath,
                                       long ticksSinceRepath) {
        return ticksSinceRepath >= FALLBACK_TICKS && (targetChanged || goalMoved || !hasPath);
    }
}
