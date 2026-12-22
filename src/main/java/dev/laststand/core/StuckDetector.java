package dev.laststand.core;

/** Horizontal movement only, so a zombie jumping against a wall still counts as stuck. */
public final class StuckDetector {
    private final double radius;
    private final long patience;
    private double x, z, best = Double.MAX_VALUE;
    private long since = -1;

    public StuckDetector(double radius, long patience) {
        this.radius = radius;
        this.patience = patience;
    }

    public boolean sample(double nx, double nz, long tick) {
        if (since < 0 || Math.hypot(nx - x, nz - z) > radius) {
            x = nx;
            z = nz;
            since = tick;
        }
        return tick - since >= patience;
    }

    /** For a zombie blocked by a wall: stuck while the distance to the goal stops improving. */
    public boolean progress(double distanceToGoal, long tick) {
        if (since < 0 || distanceToGoal < best - radius) {
            since = tick;
            best = distanceToGoal;
        }
        return tick - since >= patience;
    }

    public void reset() {
        since = -1;
        best = Double.MAX_VALUE;
    }
}
