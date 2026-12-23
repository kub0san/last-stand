package dev.laststand.core;

import java.util.List;

/** The built-in advancement definitions: code, not config, so there is no bad config to validate. */
public final class AdvancementCatalog {
    private static final List<Advancement> ALL = List.of(
            new Advancement("first_kill", "First Blood", "Kill your first zombie",
                    "IRON_SWORD", Criterion.FIRST_KILL, 1),
            new Advancement("kills_25", "Horde Breaker", "Kill 25 zombies",
                    "DIAMOND_SWORD", Criterion.KILLS, 25),
            new Advancement("nights_3", "Night Watch", "Survive 3 nights",
                    "SHIELD", Criterion.NIGHTS_SURVIVED, 3),
            new Advancement("nights_15", "Veteran", "Survive 15 nights",
                    "NETHERITE_CHESTPLATE", Criterion.NIGHTS_SURVIVED, 15),
            new Advancement("first_revive", "Medic", "Revive a downed teammate",
                    "GOLDEN_APPLE", Criterion.REVIVES, 1),
            new Advancement("boss_kill", "Brute Force", "Bring down a Brute",
                    "IRON_BLOCK", Criterion.BOSS_KILLS, 1),
            new Advancement("win", "Last Stand", "Win a match",
                    "NETHER_STAR", Criterion.WINS, 1));

    private AdvancementCatalog() {}

    public static List<Advancement> all() { return ALL; }
}
