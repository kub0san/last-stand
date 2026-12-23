package dev.laststand.core;

/** Grenade launcher timing, ammo and knockback maths, kept free of Bukkit so they can be unit-tested. */
public final class GrenadeRules {
    private GrenadeRules() {}

    public static boolean ready(long lastShotTick, long now, int cooldownTicks) {
        return now - lastShotTick >= cooldownTicks;
    }

    public static int ammoAfterShot(int ammo) {
        return Math.max(0, ammo - 1);
    }

    /** Knockback falls off linearly with distance; zero past the radius (or when the radius is empty). */
    public static double knockback(double base, double distance, double radius) {
        if (radius <= 0) return 0;
        return base * Math.max(0, 1 - distance / radius);
    }
}
