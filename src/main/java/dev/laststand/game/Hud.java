package dev.laststand.game;

import dev.laststand.core.HudLines;
import dev.laststand.core.HudLines.HudState;
import dev.laststand.core.Match;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;

/** Owns every HUD surface: boss bar, sidebar, action-bar notices and tab list. Main thread only. */
final class Hud {
    private static final long NOTICE_MILLIS = 2000;

    private final BossBar bar;
    private final Notices notices = new Notices();
    private final boolean barEnabled, sidebarEnabled, tabEnabled, noticesEnabled;
    private final Scoreboard board;
    private final Objective objective;
    private final Map<UUID, Scoreboard> previousBoards = new HashMap<>();
    private final Map<UUID, Component> previousNames = new HashMap<>();
    private final Set<Player> viewers = new LinkedHashSet<>();
    private List<String> shown = List.of();

    Hud(Plugin plugin) {
        var cfg = plugin.getConfig();
        barEnabled = !cfg.getString("hud.boss-bar", "shop").equalsIgnoreCase("off");
        sidebarEnabled = cfg.getBoolean("hud.sidebar", true);
        tabEnabled = cfg.getBoolean("hud.tab", true);
        noticesEnabled = cfg.getBoolean("hud.notices", true);
        bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        board = Bukkit.getScoreboardManager().getNewScoreboard();
        objective = board.registerNewObjective("laststand", Criteria.DUMMY, Component.text("Last Stand"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
    }

    void enter(Player player) {
        UUID id = player.getUniqueId();
        if (!viewers.add(player)) return;
        previousBoards.put(id, player.getScoreboard());
        previousNames.put(id, player.playerListName());
        if (barEnabled) player.showBossBar(bar);
        if (sidebarEnabled) player.setScoreboard(board);
    }

    void leave(Player player) {
        if (!viewers.remove(player)) return;
        UUID id = player.getUniqueId();
        player.hideBossBar(bar);
        if (tabEnabled) player.sendPlayerListHeaderAndFooter(Component.empty(), Component.empty());
        Component name = previousNames.remove(id);
        if (name != null) player.playerListName(name);
        Scoreboard previous = previousBoards.remove(id);
        if (previous != null) player.setScoreboard(previous);
        notices.clear(player);
    }

    void update(HudState state) {
        if (noticesEnabled) notices.tick();
        if (barEnabled) {
            bar.name(Component.text(HudLines.bossBar(state.shop(), state.shopMax())));
            bar.progress(Math.clamp((float) state.shop() / Math.max(1, state.shopMax()), 0f, 1f));
            bar.color(switch (HudLines.shopColorStage(state.shop(), state.shopMax())) {
                case 0 -> BossBar.Color.GREEN;
                case 1 -> BossBar.Color.YELLOW;
                default -> BossBar.Color.RED;
            });
        }
        if (sidebarEnabled) sidebar(HudLines.sidebar(state, barEnabled));
        if (tabEnabled) {
            Component header = Component.text(HudLines.tabHeader(state));
            Component footer = Component.text(HudLines.tabFooter(state));
            viewers.forEach(p -> p.sendPlayerListHeaderAndFooter(header, footer));
        }
        names(state);
    }

    void notice(Player player, Notices.Priority priority, Component message) {
        if (noticesEnabled) notices.show(player, priority, message, NOTICE_MILLIS);
    }

    private void sidebar(List<String> lines) {
        List<String> entries = unique(lines);
        for (String old : shown) {
            if (!entries.contains(old)) board.resetScores(old);
        }
        int score = entries.size();
        for (String entry : entries) objective.getScore(entry).setScore(score--);
        shown = entries;
    }

    /** Scoreboard entries must be unique; an invisible reset code tells equal lines apart. */
    private static List<String> unique(List<String> lines) {
        Set<String> seen = new HashSet<>();
        List<String> unique = new ArrayList<>(lines.size());
        for (String line : lines) {
            String entry = line;
            while (!seen.add(entry)) entry += "\u00a7r";
            unique.add(entry);
        }
        return unique;
    }

    private void names(HudState state) {
        Map<String, NamedTextColor> colors = new HashMap<>();
        state.downed().forEach(d -> colors.put(d.name(),
                d.out() ? NamedTextColor.GRAY : NamedTextColor.RED));
        for (Player player : viewers) {
            NamedTextColor color = colors.get(player.getName());
            player.playerListName(color == null ? Component.text(player.getName())
                    : Component.text(player.getName(), color));
        }
    }
}
