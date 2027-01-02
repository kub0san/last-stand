package dev.laststand.core;

/**
 * Plain integer-backed {@link ObjectiveHealth} for non-shop objectives (issue #51).
 * Purely numeric and phase-free; phase gating (night-only damage) lives in the
 * match objective registry, mirroring the shop-backed core health.
 */public final class SimpleObjectiveHealth implements ObjectiveHealth {
    private int max;
    private int current;

    public SimpleObjectiveHealth(int max) {
        if (max <= 0) throw new IllegalArgumentException("objective health must be positive");
        this.max = max;
        this.current = max;
    }

    @Override public int max() { return max; }
    @Override public int current() { return current; }
    @Override public boolean isAlive() { return current > 0; }

    @Override public void damage(int amount) {
        if (amount <= 0) return; // clamp both ways: negatives must not heal
        current = Math.max(0, current - amount);
    }

    @Override public boolean repair(int amount) {
        if (amount <= 0 || current >= max) return false;
        current = Math.min(max, current + amount);
        return true;
    }

    @Override public void reset() { current = max; }

    @Override public void setMax(int newMax) {
        if (newMax <= 0) throw new IllegalArgumentException("objective health must be positive");
        max = newMax;
        if (current > max) current = max;
    }
}
