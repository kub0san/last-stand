package dev.laststand.core;

/** How many zombies drip in each second of a night. No Bukkit types. */
public final class SpawnCurve {
    private SpawnCurve() {}

    /**
     * Zombies per second: a base that grows with the night and the team, scaled from x1 at
     * nightfall to x2 at sunrise so the horde tightens toward dawn. The caller caps the
     * total by max-alive.
     *
     * @param secondsLeft seconds until sunrise
     * @param totalSeconds the night's full length
     */
    public static int count(int night, int players, int secondsLeft, int totalSeconds) {
        int base = 1 + night / 3 + players / 2;
        double progress = totalSeconds <= 0 ? 1 : 1 - (double) secondsLeft / totalSeconds;
        double scale = 1 + Math.clamp(progress, 0, 1);
        return Math.max(1, (int) Math.round(base * scale));
    }
}
