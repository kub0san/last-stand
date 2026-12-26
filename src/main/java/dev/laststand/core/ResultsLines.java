package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/** Pure chat summary lines shown during the RESULTS phase. No Bukkit types. */
public final class ResultsLines {
    public record PlayerStat(String name, int kills, int revives) {}

    public record Summary(boolean victory, int round, int nights, int shop, int shopMax,
                          int kills, int revives, List<PlayerStat> players) {}

    private ResultsLines() {}

    public static List<String> lines(Summary s) {
        List<String> out = new ArrayList<>();
        out.add(s.victory() ? "Last Stand - VICTORY" : "Last Stand - DEFEAT");
        out.add("Round " + s.round() + "/" + s.nights() + " | Base " + s.shop() + "/" + s.shopMax());
        out.add("Kills " + s.kills() + " | Revives " + s.revives());
        for (PlayerStat p : s.players()) {
            out.add(p.name() + ": " + p.kills() + " kills, " + p.revives() + " revives");
        }
        return out;
    }
}
