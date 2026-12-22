package dev.laststand.core;

/** All wave balance lives here. */
public record Wave(int walkers, int climbers, double healthMultiplier) {
    public static Wave of(int night, int players) {
        double base = (4 + 2 * night) * (0.5 + 0.25 * Math.max(1, players));
        if (night % 5 == 0) base *= 1.3; // bigger nights until bosses exist
        int total = (int) Math.round(base);
        double share = night < 4 ? 0 : Math.min(0.35, 0.10 + 0.025 * (night - 4));
        int climbers = (int) Math.round(total * share);
        return new Wave(total - climbers, climbers, 1 + 0.08 * (night - 1));
    }

    public int total() { return walkers + climbers; }
}
