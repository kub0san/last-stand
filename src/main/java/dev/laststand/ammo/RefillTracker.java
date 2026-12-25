package dev.laststand.ammo;

/**
 * Cumulative elapsed-time refill progress.
 *
 * <p>A full reserve takes exactly {@code refillTicks} ticks and a partial reserve fills
 * proportionally, without rounding each step upward (which used to make small reserves refill
 * faster than configured). The fractional remainder carries to the next call.
 */
final class RefillTracker {
    private final int fullReserve;
    private final int refillTicks;
    private long elapsedTicks;
    private int delivered;

    RefillTracker(int fullReserve, int refillTicks) {
        if (fullReserve <= 0) throw new IllegalArgumentException("fullReserve must be positive");
        if (refillTicks <= 0) throw new IllegalArgumentException("refillTicks must be positive");
        this.fullReserve = fullReserve;
        this.refillTicks = refillTicks;
    }

    /**
     * Advances the clock by {@code stepTicks} and returns whole rounds due, capped by
     * {@code missing}. Call with one tick for an exact per-tick timeline.
     */
    int take(int stepTicks, int missing) {
        if (stepTicks <= 0) throw new IllegalArgumentException("stepTicks must be positive");
        if (missing <= 0 || delivered >= fullReserve) return 0;
        elapsedTicks += stepTicks;
        long target = Math.min((long) fullReserve, (long) fullReserve * elapsedTicks / refillTicks);
        int due = (int) Math.min(target - delivered, missing);
        delivered += due;
        return due;
    }
}
