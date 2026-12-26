package dev.laststand.core;

/** A single perk definition. Stable ID, category, display name, and description. */
public record PerkDef(
        String id,
        PerkCategory category,
        String displayName,
        String description
) {
}