package dev.laststand.core;

/** Vertical progress for climbing steps: only a grounded net gain counts, never the up phase of a jump. */
public final class StepProgress {
    private StepProgress() {}

    /**
     * @param lastGroundY the Y the zombie was last standing at (NaN before the first sample)
     * @param nowY        the zombie's current Y
     * @param onGround    whether the zombie is standing on something right now
     */
    public static boolean advanced(double lastGroundY, double nowY, boolean onGround) {
        return onGround && !Double.isNaN(lastGroundY) && nowY >= lastGroundY + 0.5;
    }
}
