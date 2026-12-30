package dev.laststand.core;

/**
 * Pure perk progression: player XP curve, perk points, perk level costs, equip slots and match XP.
 * No Bukkit types, so it is unit-tested directly.
 */
public final class PerkProgression {
    public static final int MAX_LEVEL = 30;
    /** Four colour-locked slots: slot i accepts PerkCategory.values()[i]. */
    public static final int SLOT_COUNT = 4;
    private static final int[] SLOT_UNLOCK_LEVEL = {1, 5, 15, 30};

    /** Match XP rates, read from config.yml under perks.xp. */
    public record XpRates(int participation, int perNight, int perKill, int perRevive, int win) {}

    private PerkProgression() {}

    /** XP needed to climb from {@code level} to {@code level + 1}: 120 for level 1, 140 for level 2, ... */
    public static long xpToNext(int level) {
        return 100L + 20L * Math.max(1, level);
    }

    /** Total XP needed to reach {@code level}. Level 1 needs 0 XP. */
    public static long xpForLevel(int level) {
        int target = Math.clamp(level, 1, MAX_LEVEL);
        long total = 0;
        for (int k = 1; k < target; k++) total += xpToNext(k);
        return total;
    }

    /** Player level for a total XP amount, capped at MAX_LEVEL. */
    public static int levelFor(long xp) {
        int level = 1;
        while (level < MAX_LEVEL && xp >= xpForLevel(level + 1)) level++;
        return level;
    }

    /** One perk point per player level gained above level 1. */
    public static int pointsEarned(int playerLevel) {
        return Math.clamp(playerLevel, 1, MAX_LEVEL) - 1;
    }

    /** Marginal cost of raising a perk to {@code targetPerkLevel}: level 1 costs 1, level 2 costs 2, level 3 costs 3. */
    public static int pointsCost(int targetPerkLevel) {
        return Math.max(0, targetPerkLevel);
    }

    /** Total points a perk at {@code perkLevel} has cost so far: 1, 3, 6 for levels 1, 2, 3. */
    public static int pointsSpentOn(int perkLevel) {
        int level = Math.max(0, perkLevel);
        return level * (level + 1) / 2;
    }

    /** The colour a slot accepts. */
    public static PerkCategory slotCategory(int index) {
        requireSlotIndex(index);
        return PerkCategory.values()[index];
    }

    /** Player level at which a slot unlocks. */
    public static int slotUnlockLevel(int index) {
        requireSlotIndex(index);
        return SLOT_UNLOCK_LEVEL[index];
    }

    private static void requireSlotIndex(int index) {
        if (index < 0 || index >= SLOT_COUNT) {
            throw new IllegalArgumentException("slot index out of range: " + index + " (slots: 0.." + (SLOT_COUNT - 1) + ")");
        }
    }

    /** XP for one finished match. Kills must already be capped by the caller. */
    public static long matchXp(XpRates rates, boolean victory, int nightsSurvived, int kills, int revives) {
        long xp = (long) rates.participation()
                + (long) rates.perNight() * Math.max(0, nightsSurvived)
                + (long) rates.perKill() * Math.max(0, kills)
                + (long) rates.perRevive() * Math.max(0, revives)
                + (victory ? rates.win() : 0);
        return Math.max(0, xp);
    }
}