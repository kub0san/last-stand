package dev.laststand.core;

/** Pure burn-indicator math: how strongly a burn still reads, from 1 at the hit to 0 at expiry. */
public final class BurnCurve {
    private BurnCurve() {}

    /** Linear fade: full at (or before) the start, empty once expired, clamped outside the window. */
    public static double fade(long remainingTicks, int durationTicks) {
        if (durationTicks <= 0 || remainingTicks <= 0) return 0;
        if (remainingTicks >= durationTicks) return 1;
        return (double) remainingTicks / durationTicks;
    }
}
