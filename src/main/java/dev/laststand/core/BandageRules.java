package dev.laststand.core;

/** Pure gameplay rules for the Final Stand 2-style bandage consumable. No Bukkit. */
public final class BandageRules {
    public static final String ITEM_ID = "bandage";
    public static final double HEAL_PERCENT = 0.10;
    public static final int USE_TICKS = 30; // 1.5s at 20 TPS
    public static final double TEAMMATE_RANGE = 3.5;

    private BandageRules() {}

    /** Computes the HP restored for a given max health, clamped to remaining missing HP. */
    public static double healAmount(double currentHealth, double maxHealth) {
        if (maxHealth <= 0.0 || currentHealth >= maxHealth) return 0.0;
        double raw = Math.max(0.1, maxHealth * HEAL_PERCENT);
        return Math.min(raw, maxHealth - currentHealth);
    }

    public static boolean needsHeal(double currentHealth, double maxHealth) {
        return maxHealth > 0.0 && currentHealth < maxHealth - 1.0e-6;
    }

    /** Formats a compact 6-segment action-bar progress meter for the wrapping channel. */
    public static String progressBar(int elapsedTicks) {
        int clamped = Math.max(0, Math.min(elapsedTicks, USE_TICKS));
        int filled = (int) Math.round((clamped * 6.0) / USE_TICKS);
        return "Bandaging... [" + "#".repeat(filled) + "-".repeat(6 - filled) + "]";
    }
}
