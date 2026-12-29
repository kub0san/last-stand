package dev.laststand.core;

/**
 * The health of one objective. The core objective is implemented by the shop-backed
 * health (see {@link Match}); later objectives plug in through
 * {@link Match#addObjectiveHealth(String, ObjectiveHealth)}.
 */
public interface ObjectiveHealth {
    /** The maximum health of this objective. */
    int max();

    /** The current health of this objective. */
    int current();

    /** False once this objective's health has reached 0 (destroyed). */
    boolean isAlive();

    /** Applies damage; no-op outside the phase where damage applies. */
    void damage(int amount);

    /** Applies a repair; false when the objective is already at full health. */
    boolean repair(int amount);

    /** Resets the objective to full health at the start of a new match. */
    default void reset() {}

    /** Changes the maximum health; defaults to a no-op for objectives with a fixed pool. */
    default void setMax(int newMax) {}
}
