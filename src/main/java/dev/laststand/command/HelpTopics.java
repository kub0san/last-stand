package dev.laststand.command;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Player-facing informational help topics for /laststand help <topic>. Kept separate from
 * the command tree: these document gameplay, not commands.
 */
public final class HelpTopics {
    public record Topic(String id, String title, boolean admin, List<String> lines) {}

    private static final Topic JOIN = new Topic("join", "Joining", false, List.of(
            "/laststand join - enter the match",
            "/laststand leave - leave it"));

    private static final Topic READY = new Topic("ready", "Ready up", false, List.of(
            "/laststand ready by day toggles ready",
            "When everyone is ready the rest of the day is skipped"));

    private static final Topic SHOP = new Topic("shop", "The shop", false, List.of(
            "Press F by day near the core to open the shop",
            "Kill zombies for money: blocks, arrows, gear and shop repairs"));


    private static final Topic BUILD = new Topic("build", "Building", false, List.of(
            "Build defenses from blocks bought in the shop",
            "Only allowed materials, inside the arena and under its height limit",
            "No building inside the shop zone"));

    private static final Topic DOWNED = new Topic("downed", "Down and revive", false, List.of(
            "At 0 health you are downed, not dead: you bleed out unless revived",
            "Sneak next to a downed teammate to revive them"));

    private static final Topic WEAPONS = new Topic("weapons", "Weapons", false, List.of(
            "Your kit: M9 pistol, bow and arrows, grenade launcher, M203, flamethrower",
            "M1911 and Skorpion are in the shop",
            "Guns share one ammo box; F reloads, the shop restocks the box"));

    private static final Topic GRENADE = new Topic("grenade", "Launchers", false, List.of(
            "Right-click a launcher crossbow to lob an explosive round",
            "Grenade Launcher: 4 + 12 rounds; M203: single-shot, 1 + 12, bigger blast",
            "F reloads; right-click the ammo box to refill your reserve"));

    private static final Topic FLAMETHROWER = new Topic("flamethrower", "Flamethrower", false, List.of(
            "Hold right-click to spray flame; fuel drains while you do",
            "F reloads; right-click the ammo box to refill your reserve"));

    private static final Topic ADMIN = new Topic("admin", "Admin", true, List.of(
            "Dev tools: /laststand match start|stop|skip|status|modifier, zombies spawn|clear,"
                    + " arena reset, maps ..., debug ..., help ..."));

    private static final Topic PERK = new Topic("perk", "Perks", false, List.of(
            "/laststand perk opens the perk menu (lobby only)",
            "Matches earn perk XP; each level gives one perk point",
            "Left-click a perk to buy it (1 point), upgrade it (2 points) or top it to level 3 (3 points)",
            "Right-click a perk to equip it in a slot of its colour; slots unlock at levels 1, 5, 15 and 30",
            "Perks keep between matches, including after a defeat"));

    private static final List<Topic> ALL = List.of(JOIN, READY, SHOP, BUILD, DOWNED, WEAPONS, GRENADE,
            FLAMETHROWER, PERK, ADMIN);

    private HelpTopics() {}

    public static List<Topic> all() { return ALL; }

    /** The topic named {@code name}, case-insensitive, or null. */
    public static Topic byName(String name) {
        if (name == null) return null;
        String key = name.toLowerCase(Locale.ROOT);
        return ALL.stream().filter(t -> t.id().equals(key)).findFirst().orElse(null);
    }

    /** Topics the sender may see: admin topics only with the admin permission. */
    public static List<Topic> visible(boolean admin) {
        return ALL.stream().filter(t -> admin || !t.admin()).toList();
    }
}
