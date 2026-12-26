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
            "Ranged weapons deal slightly more damage"),
        new PerkDef("off_brawler", PerkCategory.OFFENSE, "Brawler",
            "Melee weapons swing faster and hit harder"),
        new PerkDef("off_ammo_conservation", PerkCategory.OFFENSE, "Ammo Conservation",
            "Ranged weapons consume less reserve ammunition"),

        // Defense
        new PerkDef("def_reinforced", PerkCategory.DEFENSE, "Reinforced",
            "Increased maximum health"),
        new PerkDef("def_medic", PerkCategory.DEFENSE, "Medic",
            "Revive teammates faster"),
        new PerkDef("def_sturdy", PerkCategory.DEFENSE, "Sturdy",
            "Reduced chance of being downed"),

        // Economy
        new PerkDef("econ_thrifty", PerkCategory.ECONOMY, "Thrifty",
            "Items cost slightly less"),
        new PerkDef("econ_scavenger", PerkCategory.ECONOMY, "Scavenger",
            "Zombies drop slightly more cash"),
        new PerkDef("econ_investor", PerkCategory.ECONOMY, "Investor",
            "Start the match with extra cash")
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