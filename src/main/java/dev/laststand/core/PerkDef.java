package dev.laststand.core;

/**
 * One perk definition. Strength is linear in level: level 2 is twice level 1, level 3 is three
 * times level 1 (Final Stand 2's "2x effectiveness" upgrades).
 */
public record PerkDef(String id, PerkCategory category, String displayName, String description,
                      double perLevel, Unit unit, int maxLevel) {

    /** How the strength is shown and applied. PERCENT values are fractions (0.15 = 15%). */
    public enum Unit { PERCENT, HEALTH, CASH }

    public PerkDef {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("perk id must not be blank");
        if (category == null || unit == null) throw new IllegalArgumentException("perk " + id + " needs a category and unit");
        if (!(perLevel > 0)) throw new IllegalArgumentException("perk " + id + " perLevel must be > 0");
        if (maxLevel < 1 || maxLevel > 3) throw new IllegalArgumentException("perk " + id + " maxLevel must be 1..3");
    }

    /** Effect strength at a level (0 for level 0). */
    public double strength(int level) {
        return perLevel * Math.clamp(level, 0, maxLevel);
    }

    /** Short human text for menus, e.g. "+15%", "+4 HP", "+$50". */
    public String format(int level) {
        double value = strength(level);
        return switch (unit) {
            case PERCENT -> "+" + Math.round(value * 100) + "%";
            case HEALTH -> "+" + Math.round(value) + " HP";
            case CASH -> "+$" + Math.round(value);
        };
    }
}