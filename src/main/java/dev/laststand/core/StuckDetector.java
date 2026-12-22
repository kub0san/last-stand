package dev.laststand.core;

/** Horizontal movement only, so a zombie jumping against a wall still counts as stuck. */
public final class StuckDetector {
    private final double radius;
    private final long patience;
    private double x, z;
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

    public void reset() { since = -1; }
}
