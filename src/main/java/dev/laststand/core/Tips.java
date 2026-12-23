package dev.laststand.core;

import java.util.List;

/** Rotating dawn hints, one per night so the same line does not repeat every day. No Bukkit types. */
public final class Tips {
    private static final List<String> HINTS = List.of(
            "Shop is open - right-click your emerald near the core",
            "Sneak next to a downed teammate to revive",
            "Ready up to skip the day",
            "Refuel: hold the Flamethrower and press F with a canister");

    private Tips() {}

    public static String hint(int night) {
        return HINTS.get(Math.floorMod(night, HINTS.size()));
    }
}
