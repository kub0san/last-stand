package dev.laststand.core;

/** All wave balance lives here. */
public record Wave(int walkers, int climbers, int runners, int bombers, int bosses, double healthMultiplier) {
    public static Wave of(int night, int players) {
        double base = (4 + 2 * night) * (0.5 + 0.25 * Math.max(1, players));
        int horde = (int) Math.round(base);
        double climbShare = night < 4 ? 0 : Math.min(0.30, 0.10 + 0.02 * (night - 4));
        int climbers = (int) Math.round(horde * climbShare);
        int runners = night < 3 ? 0 : (int) Math.round(horde * 0.15);
        int bombers = night < 7 ? 0 : Math.max(1, (int) Math.round(horde * 0.08));
        int bosses = night % 5 == 0 ? 1 : 0;
        return new Wave(horde - climbers - runners - bombers, climbers, runners, bombers, bosses,
                1 + 0.08 * (night - 1));
    }

    public int total() { return walkers + climbers + runners + bombers + bosses; }
}
