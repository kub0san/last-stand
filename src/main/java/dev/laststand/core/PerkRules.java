package dev.laststand.core;

/**
 * Pure calculations for the perk system.
 * Keep Bukkit interactions outside this class so perk effects can be
 * tested independently.
 */
public final class PerkRules {

    public static final double MARKSMAN_DAMAGE_MULTIPLIER = 1.15;
    public static final double DEMOLITIONIST_DAMAGE_MULTIPLIER = 1.25;
    public static final double QUICKDRAW_RELOAD_MULTIPLIER = 0.75;
    public static final int REINFORCED_EXTRA_HEALTH = 4;
    public static final double MEDIC_REVIVE_MULTIPLIER = 0.70;
    public static final double ADRENALINE_DAMAGE_MULTIPLIER = 0.80;
    public static final int ADRENALINE_DURATION_SECONDS = 5;
    public static final int PAYDAY_BONUS = 100;
    public static final double SCAVENGER_REWARD_MULTIPLIER = 1.15;
    public static final double QUARTERMASTER_COST_MULTIPLIER = 0.80;

    private PerkRules() {}

    public static double rangedDamage(double baseDamage, boolean enabled) {
        return enabled ? baseDamage * MARKSMAN_DAMAGE_MULTIPLIER : baseDamage;
    }

    public static double explosiveDamage(double baseDamage, boolean enabled) {
        return enabled ? baseDamage * DEMOLITIONIST_DAMAGE_MULTIPLIER : baseDamage;
    }

    public static int reloadTicks(int baseTicks, boolean enabled) {
        if (baseTicks <= 0) return 1;
        return Math.max(1, (int) Math.ceil(
                baseTicks * (enabled ? QUICKDRAW_RELOAD_MULTIPLIER : 1.0)
        ));
    }

    public static double maximumHealth(double baseHealth, boolean enabled) {
        return baseHealth + (enabled ? REINFORCED_EXTRA_HEALTH : 0);
    }

    public static int reviveSeconds(int baseSeconds, boolean enabled) {
        if (baseSeconds <= 0) return 1;
        return Math.max(1, (int) Math.ceil(
                baseSeconds * (enabled ? MEDIC_REVIVE_MULTIPLIER : 1.0)
        ));
    }

    public static double incomingDamage(double damage, boolean enabled) {
        return enabled ? damage * ADRENALINE_DAMAGE_MULTIPLIER : damage;
    }

    public static int nightReward(int baseReward, boolean enabled) {
        return Math.max(0, baseReward) + (enabled ? PAYDAY_BONUS : 0);
    }

    public static int killReward(int baseReward, boolean enabled) {
        int reward = Math.max(0, baseReward);
        return enabled
                ? (int) Math.ceil(reward * SCAVENGER_REWARD_MULTIPLIER)
                : reward;
    }

    /**
     * Applies the discount to the complete transaction.
     * Rounds upward so a positive transaction never becomes free
     * merely because of integer rounding.
     * Overflow-safe: never multiplies the full input before dividing.
     */
    public static int ammoRestockCost(long baseCost, boolean enabled) {
        long cost = Math.max(0L, baseCost);
        if (!enabled || cost == 0) return (int) Math.min(Integer.MAX_VALUE, cost);
        long discounted = cost - cost / 5; // 80% rounded up, equivalent to ceil(cost * 4 / 5)
        return (int) Math.min(Integer.MAX_VALUE, discounted);
    }
}