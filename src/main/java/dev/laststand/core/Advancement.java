package dev.laststand.core;

/**
 * One custom advancement. {@code icon} is a material name so core stays Bukkit-free.
 */
public record Advancement(String id, String title, String description, String icon,
                          Criterion criterion, int goal) {
    public Advancement {
        if (goal <= 0) throw new IllegalArgumentException("goal must be positive: " + id);
    }
}
