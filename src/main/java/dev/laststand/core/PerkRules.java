package dev.laststand.core;

/**
 * Pure perk maths. Inputs are strengths already produced by PerkDef.strength(level). Reductions
 * are capped so stacking can never make a timer or cost zero.
 */
public final class PerkRules {
    /** No perk may remove more than this share of a duration or cost. */
    public static final double MAX_REDUCTION = 0.9;
    public static final int ADRENALINE_DURATION_SECONDS = 5;
    public static final double BASE_WALK_SPEED = 0.2;

    private PerkRules() {}

    private static double capped(double cut) {
        return Math.clamp(cut, 0, MAX_REDUCTION);
    }

    /** Damage multiplier for a bonus fraction: 0.15 -> 1.15. */
    public static double multiplier(double bonus) {
        return 1 + Math.max(0, bonus);
    }

    /** A duration reduced by a fraction, never below 1. */
    public static int reducedTicks(int base, double cut) {
        if (base <= 0) return 1;
        return Math.max(1, (int) Math.ceil(base * (1 - capped(cut))));
    }

    /** Revive time in seconds reduced by the Medic perk. */
    public static int reviveSeconds(int base, double cut) {
        return reducedTicks(base, cut);
    }

    /** Ammo box refill time in ticks, shortened by a speed bonus. Caller rounds. */
    public static double refillTicks(int base, double speedUp) {
        return base / multiplier(speedUp);
    }

    public static double maximumHealth(double base, double bonusHealth) {
        return base + Math.max(0, bonusHealth);
    }

    public static double walkSpeed(double base, double bonus) {
        return base * multiplier(bonus);
    }

    /** Incoming damage after a reduction fraction. */
    public static double incomingDamage(double damage, double cut) {
        return damage * (1 - capped(cut));
    }

    /** Night reward with a flat cash bonus added. */
    public static int nightReward(int base, double bonusCash) {
        return Math.max(0, base) + (int) Math.max(0, bonusCash);
    }

    /** Kill reward with a percent bonus, rounded up. */
    public static int killReward(int base, double bonus) {
        return (int) Math.ceil(Math.max(0, base) * multiplier(bonus));
    }

    /** Bandage heal scaled by a bonus, clamped to the missing health. */
    public static double bandageHeal(double heal, double bonus, double missing) {
        return Math.clamp(heal * multiplier(bonus), 0, Math.max(0, missing));
    }

    /**
     * Ammo restock price after a discount. The discount rounds down, so the price rounds up and a
     * positive purchase is never free.
     */
    public static int ammoRestockCost(long baseCost, double discount) {
        long cost = Math.max(0, baseCost);
        long off = (long) Math.floor(cost * capped(discount));
        return (int) Math.min(Integer.MAX_VALUE, cost - off);
    }
}