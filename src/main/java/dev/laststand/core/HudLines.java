package dev.laststand.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Pure text layout for each HUD surface. No Bukkit types. */
public final class HudLines {
    private HudLines() {}

    /** One non-standing player: downed with seconds left, or out (spectator). */
    public record Downed(String name, int seconds, boolean out) {
        public Downed(String name, int seconds) { this(name, seconds, false); }
    }

    /** One objective's health row for the sidebar (issue #51). */
    public record ObjectiveLine(String id, int current, int max) {
        public ObjectiveLine {
            if (id == null || id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        }
        /** {@code gen 120/500} — short id, current/max health. */
        public String text() {
            String name = id.equals("core") ? "Shop" : id;
            return name + " " + current + "/" + max;
        }
    }

    public record HudState(Match.Phase phase, int night, int nights, int dayLeft,
                           int ready, int standing, String modifier,
                           int zombiesLeft, int shop, int shopMax,
                           int currentAssault, int totalAssaults,
                           List<Downed> downed, List<ObjectiveLine> objectives) {
        public HudState {
            downed = downed == null ? List.of() : List.copyOf(downed);
            objectives = objectives == null ? List.of() : List.copyOf(objectives);
        }

        /** Pre-#51 form: no additional objectives on the HUD. */
        public HudState(Match.Phase phase, int night, int nights, int dayLeft,
                        int ready, int standing, String modifier,
                        int zombiesLeft, int shop, int shopMax,
                        int currentAssault, int totalAssaults, List<Downed> downed) {
            this(phase, night, nights, dayLeft, ready, standing, modifier,
                    zombiesLeft, shop, shopMax, currentAssault, totalAssaults, downed, List.of());
        }
    }

    public static String bossBar(int shop, int shopMax) {
        return "Shop " + shop + "/" + shopMax;
    }

    /** 0 green (&gt;= 2/3), 1 yellow (&gt;= 1/3), 2 red. */
    public static int shopColorStage(int shop, int shopMax) {
        if (shopMax <= 0) return 0;
        if (shop * 3 >= shopMax * 2) return 0;
        if (shop * 3 >= shopMax) return 1;
        return 2;
    }

    public static List<String> sidebar(HudState s) { return sidebar(s, true); }

    /** @param shopOnBar true when the boss bar already shows the shop, so the sidebar leaves it out */
    public static List<String> sidebar(HudState s, boolean shopOnBar) {
        List<String> lines = new ArrayList<>();
        lines.add("Night " + s.night() + "/" + s.nights());
        switch (s.phase()) {
            case NIGHT -> {
                if (s.totalAssaults() > 1) {
                    lines.add("Assault " + s.currentAssault() + "/" + s.totalAssaults());
                }
                lines.add("Zombies: " + s.zombiesLeft());
            }
            case DAY -> lines.add("Night in " + s.dayLeft() + "s");
            case RESULTS -> lines.add("Results");
            default -> lines.add("Match over");
        }
        lines.add("Ready " + s.ready() + "/" + s.standing());
        if (s.modifier() != null && !s.modifier().isBlank()) lines.add("Tonight: " + s.modifier());
        s.downed().stream().filter(d -> !d.out())
                .sorted(Comparator.comparingInt(Downed::seconds))
                .forEach(d -> lines.add("Down: " + d.name() + " " + d.seconds() + "s"));
        // Objectives (#51): the shop lives on the boss bar; sidebar shows the extras only.
        if (!shopOnBar) lines.add(s.objectives().isEmpty() ? "Shop " + s.shop()
                : s.objectives().get(0).text());
        int shown = 0;
        for (HudLines.ObjectiveLine line : s.objectives()) {
            if (shown >= MAX_OBJECTIVE_ROWS) break;
            if (line.id().equals("core")) continue; // shop already on the boss bar
            lines.add(line.text());
            shown++;
        }
        return lines;
    }

    /** Sidebar rows available for extra objectives; keeps the board bounded on objective-heavy maps. */
    static final int MAX_OBJECTIVE_ROWS = 4;

    public static String tabHeader(HudState s) {
        return "Last Stand - Night " + s.night() + "/" + s.nights();
    }

    public static String tabFooter(HudState s) {
        return "Shop " + s.shop() + " | Ready " + s.ready() + "/" + s.standing();
    }

    /** Scoreboard entries must be unique; an invisible reset code tells equal lines apart. */
    public static List<String> unique(List<String> lines) {
        Set<String> seen = new HashSet<>();
        List<String> unique = new ArrayList<>(lines.size());
        for (String line : lines) {
            String entry = line;
            while (!seen.add(entry)) entry += "\u00a7r";
            unique.add(entry);
        }
        return unique;
    }
}
