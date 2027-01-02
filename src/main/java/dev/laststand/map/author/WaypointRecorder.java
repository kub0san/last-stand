package dev.laststand.map.author;

import dev.laststand.core.BlockPos;

/**
 * Pure sampling rule for walk-to-record routes (design §6.3). The Bukkit scheduler/player access
 * lives in {@link MapStudio}; this type only decides whether a newly observed block position
 * deserves a sample so the rule stays unit-testable and server-free.
 */
public final class WaypointRecorder {

    /** Hard cap on raw samples per recording session. */
    public static final int SAMPLE_CAP = 4096;
    /** Minimum horizontal displacement (blocks) from the last sample before another is taken. */
    public static final int MIN_HORIZONTAL_BLOCKS = 2;

    private WaypointRecorder() {}

    /**
     * The first sample of a recording (null {@code last}) is always taken. Afterwards a new block
     * position is sampled only when it actually changed <em>and</em> either:
     * <ul>
     *   <li>the player moved at least {@value #MIN_HORIZONTAL_BLOCKS} blocks horizontally from the
     *       last sampled position, or</li>
     *   <li>the block Y changed (stairs/ramps), so vertical progress is captured step by step.</li>
     * </ul>
     */
    public static boolean shouldSample(BlockPos last, BlockPos current) {
        if (current == null) return false;
        if (last == null) return true;
        if (current.equals(last)) return false;
        int dx = current.x() - last.x();
        int dz = current.z() - last.z();
        if (dx * dx + dz * dz >= MIN_HORIZONTAL_BLOCKS * MIN_HORIZONTAL_BLOCKS) return true;
        return current.y() != last.y();
    }
}
