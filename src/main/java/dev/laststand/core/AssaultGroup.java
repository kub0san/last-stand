package dev.laststand.core;

/** A single assault group within a night. Immutable composition record. */
public record AssaultGroup(
        int walkers,
        int climbers,
        int runners,
        int bombers,
        int bosses,
        double healthMultiplier
) {
    public int total() {
        return walkers + climbers + runners + bombers + bosses;
    }
}