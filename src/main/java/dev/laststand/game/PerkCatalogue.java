package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import java.util.List;
import java.util.Optional;

/** Authoritative perk catalogue. Nine perks: three per category. */
public final class PerkCatalogue {
    private static final List<PerkDef> PERKS = List.of(
        // Offense
        new PerkDef("off_marksman", PerkCategory.OFFENSE, "Marksman",
            "Ranged firearm damage increased by 15%"),
        new PerkDef("off_demolitionist", PerkCategory.OFFENSE, "Demolitionist",
            "Explosive weapon damage increased by 25%"),
        new PerkDef("off_quickdraw", PerkCategory.OFFENSE, "Quickdraw",
            "Firearm reload duration reduced by 25%"),

        // Defense
        new PerkDef("def_reinforced", PerkCategory.DEFENSE, "Reinforced",
            "Increase maximum health by 4 points"),
        new PerkDef("def_medic", PerkCategory.DEFENSE, "Medic",
            "Revive teammates 30% faster"),
        new PerkDef("def_adrenaline", PerkCategory.DEFENSE, "Adrenaline",
            "After being revived, receive 20% damage reduction for 5 seconds"),

        // Economy
        new PerkDef("econ_payday", PerkCategory.ECONOMY, "Payday",
            "Receive an additional $100 whenever the team completes a night"),
        new PerkDef("econ_scavenger", PerkCategory.ECONOMY, "Scavenger",
            "Receive 15% additional cash from zombie kills"),
        new PerkDef("econ_quartermaster", PerkCategory.ECONOMY, "Quartermaster",
            "Ammo-box restocking costs 20% less")
    );

    private PerkCatalogue() {}

    public static List<PerkDef> all() { return PERKS; }

    public static List<PerkDef> byCategory(PerkCategory cat) {
        return PERKS.stream().filter(p -> p.category() == cat).toList();
    }

    public static Optional<PerkDef> byId(String id) {
        return PERKS.stream().filter(p -> p.id().equals(id)).findFirst();
    }

    /** Every perk ID, for validation. */
    public static java.util.Set<String> allIds() {
        return PERKS.stream().map(PerkDef::id).collect(java.util.stream.Collectors.toSet());
    }
}