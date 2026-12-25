package dev.laststand.core;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Player-facing help topics for /laststand help. No Bukkit types. */
public enum HelpTopic {
    JOIN("join", "Joining", false,
            "/laststand join - enter the match",
            "/laststand leave - leave it"),
    READY("ready", "Ready up", false,
            "/laststand ready by day toggles ready",
            "When everyone is ready the rest of the day is skipped"),
    SHOP("shop", "The shop", false,
            "Right-click your emerald (or press F holding it) by day near the core",
            "Kill zombies for money: blocks, arrows, gear and shop repairs"),
    BUILD("build", "Building", false,
            "Build defenses from blocks bought in the shop",
            "Only allowed materials, inside the arena and under its height limit",
            "No building inside the shop zone"),
    DOWNED("downed", "Down and revive", false,
            "At 0 health you are downed, not dead: you bleed out unless revived",
            "Sneak next to a downed teammate to revive them"),
    WEAPONS("weapons", "Weapons", false,
            "Your kit: M9 pistol, bow and arrows, grenade launcher, M203, flamethrower",
            "M1911 and Skorpion are in the shop",
            "Guns share one ammo box; F reloads, the shop restocks the box"),
    GRENADE("grenade", "Launchers", false,
            "Right-click a launcher crossbow to lob an explosive round",
            "Grenade Launcher: 4 + 12 rounds; M203: single-shot, 1 + 12, bigger blast",
            "F reloads; right-click the ammo box to refill your reserve"),
    FLAMETHROWER("flamethrower", "Flamethrower", false,
            "Hold right-click to spray flame; fuel drains while you do",
            "F reloads; right-click the ammo box to refill your reserve"),
    ADMIN("admin", "Admin", true,
            "Dev tools: /laststand start|stop|skip|spawn|modifier|status|ammobox|clear|reset|regenerate|map|help ...");

    private final String id;
    private final String title;
    private final boolean admin;
    private final List<String> lines;

    HelpTopic(String id, String title, boolean admin, String... lines) {
        this.id = id;
        this.title = title;
        this.admin = admin;
        this.lines = List.of(lines);
    }

    public String id() { return id; }

    public String title() { return title; }

    public boolean admin() { return admin; }

    public List<String> lines() { return lines; }

    /** The topic named {@code name}, case-insensitive, or null. */
    public static HelpTopic byName(String name) {
        if (name == null) return null;
        String key = name.toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(t -> t.id.equals(key)).findFirst().orElse(null);
    }

    /** Topics the sender may see: admin topics only with the admin permission. */
    public static List<HelpTopic> visible(boolean admin) {
        return Arrays.stream(values()).filter(t -> admin || !t.admin).toList();
    }
}
