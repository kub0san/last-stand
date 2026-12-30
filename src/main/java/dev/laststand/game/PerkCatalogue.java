package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import java.util.List;
import java.util.Optional;

import static dev.laststand.core.PerkCategory.*;
import static dev.laststand.core.PerkDef.Unit.*;

/** Authoritative perk catalogue: 12 perks, 3 per colour, each with 3 levels. Changing a number here changes the game. */
public final class PerkCatalogue {
    private static final List<PerkDef> PERKS = List.of(
            // Offense (red)
            new PerkDef("off_marksman", OFFENSE, "Marksman", "Firearm damage", 0.05, PERCENT, 3),
            new PerkDef("off_demolitionist", OFFENSE, "Demolitionist", "Grenade and launcher damage", 0.08, PERCENT, 3),
            new PerkDef("off_quickdraw", OFFENSE, "Quickdraw", "Faster firearm reloads", 0.08, PERCENT, 3),
            // Defense (blue)
            new PerkDef("def_reinforced", DEFENSE, "Reinforced", "Maximum health", 2, HEALTH, 3),
            new PerkDef("def_medic", DEFENSE, "Medic", "Faster revives", 0.10, PERCENT, 3),
            new PerkDef("def_adrenaline", DEFENSE, "Adrenaline", "Less damage for 5 seconds after a revive", 0.07, PERCENT, 3),
            // Utility (green)
            new PerkDef("util_resupply", UTILITY, "Resupply", "Faster ammo box refills", 0.10, PERCENT, 3),
            new PerkDef("util_field_dressing", UTILITY, "Field Dressing", "Bandages heal more", 0.15, PERCENT, 3),
            new PerkDef("util_quickstep", UTILITY, "Quickstep", "Movement speed", 0.03, PERCENT, 3),
            // Monetary (yellow)
            new PerkDef("econ_payday", MONETARY, "Payday", "Bonus cash for each night survived", 50, CASH, 3),
            new PerkDef("econ_scavenger", MONETARY, "Scavenger", "Bonus cash from kills", 0.10, PERCENT, 3),
            new PerkDef("econ_quartermaster", MONETARY, "Quartermaster", "Cheaper ammo box restocks", 0.07, PERCENT, 3));

    static {
        for (PerkCategory category : PerkCategory.values()) {
            long count = PERKS.stream().filter(p -> p.category() == category).count();
            if (count != 3) throw new IllegalStateException(category + " must have exactly 3 perks, has " + count);
        }
        if (PERKS.stream().map(PerkDef::id).distinct().count() != PERKS.size()) {
            throw new IllegalStateException("duplicate perk id in PerkCatalogue");
        }
    }

    private PerkCatalogue() {}

    public static List<PerkDef> all() {
        return PERKS;
    }

    /** The three perks of a colour, in menu order. */
    public static List<PerkDef> byCategory(PerkCategory category) {
        return PERKS.stream().filter(p -> p.category() == category).toList();
    }

    public static Optional<PerkDef> byId(String id) {
        return PERKS.stream().filter(p -> p.id().equals(id)).findFirst();
    }
}