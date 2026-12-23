package dev.laststand.core;

/** Pure flamethrower math: fuel, cone and burn timing. No server state. */
public final class FlameRules {
    private FlameRules() {}

    public static double damagePerInterval(double damagePerSecond, int intervalTicks) {
        return damagePerSecond * intervalTicks / 20.0;
    }

    /** Fuel left after one interval of firing. */
    public static int fuelSpent(int fuel, double perSecond, int intervalTicks) {
        return Math.max(0, fuel - (int) Math.round(perSecond * intervalTicks / 20.0));
    }

    public static int refuel(int fuel, int amount, int capacity) {
        return Math.min(capacity, fuel + amount);
    }

    /** A refresh, never additive: burning again extends from now. */
    public static long burnExpiry(long now, int durationTicks) {
        return now + durationTicks;
    }

    public static boolean burnTickDue(long nextTick, long now) {
        return now >= nextTick;
    }

    /** A point inside the cone: ahead of the player, within range, off-axis under spread * distance. */
    public static boolean coneHit(double along, double offAxis, double range, double spread) {
        return along > 0 && along <= range && offAxis <= spread * along;
    }
}
