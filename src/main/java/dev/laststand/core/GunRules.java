package dev.laststand.core;

/** Pure hitscan gun maths: timing, ammo, falloff and bloom. No server state. */
public final class GunRules {
    private GunRules() {}

    public static boolean ready(long lastShotTick, long now, int intervalTicks) {
        return now - lastShotTick >= intervalTicks;
    }

    public static int ammoAfterShot(int ammo) {
        return Math.max(0, ammo - 1);
    }

    /** Linear falloff from full damage at the muzzle to {@code minMultiplier} at range; zero past it. */
    public static double damageAt(double base, double distance, double range, double minMultiplier) {
        if (base <= 0 || distance < 0 || range <= 0 || distance > range) return 0;
        double t = Math.clamp(distance / range, 0, 1);
        double floor = Math.clamp(minMultiplier, 0, 1);
        return base * (1 + (floor - 1) * t);
    }

    /** Spread bloom after one shot, capped. */
    public static double bloomAfterShot(double bloom, double perShot, double max) {
        return Math.min(Math.max(0, max), Math.max(0, bloom) + Math.max(0, perShot));
    }

    /** Bloom is gone once the gun has been quiet for {@code resetTicks}. */
    public static double bloomAt(double bloom, long sinceLastShot, int resetTicks) {
        return sinceLastShot >= resetTicks ? 0 : Math.max(0, bloom);
    }

    public static double spread(double base, double bloom) {
        return Math.max(0, base) + Math.max(0, bloom);
    }
}
