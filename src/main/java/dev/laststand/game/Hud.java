package dev.laststand.game;

import dev.laststand.core.HudLines;
import dev.laststand.core.HudLines.HudState;
import java.util.HashMap;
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
    private boolean barEnabled, sidebarEnabled, tabEnabled, noticesEnabled;
    private final Scoreboard board;
    private final Objective objective;
    private final Map<UUID, Scoreboard> previousBoards = new HashMap<>();
    private final Map<UUID, Component> previousNames = new HashMap<>();
    private final Map<UUID, Tab> previousTabs = new HashMap<>();
    private final Set<Player> viewers = new LinkedHashSet<>();
    private List<String> shown = List.of();

    private record Tab(Component header, Component footer) {}

    Hud(Plugin plugin) {
        this(plugin.getConfig());
    }

    Hud(org.bukkit.configuration.Configuration cfg) {
        barEnabled = !cfg.getString("hud.boss-bar", "shop").equalsIgnoreCase("off");
        sidebarEnabled = cfg.getBoolean("hud.sidebar", true);
        tabEnabled = cfg.getBoolean("hud.tab", true);
        noticesEnabled = cfg.getBoolean("hud.notices", true);
        bar = BossBar.bossBar(Component.empty(), 1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        board = Bukkit.getScoreboardManager().getNewScoreboard();
        objective = board.registerNewObjective("laststand", Criteria.DUMMY, Component.text("Last Stand"));
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);
    }

    /** Re-reads the hud.* toggles after a config reload (#118). */
    void reload(org.bukkit.configuration.Configuration cfg) {
        barEnabled = !cfg.getString("hud.boss-bar", "shop").equalsIgnoreCase("off");
        sidebarEnabled = cfg.getBoolean("hud.sidebar", true);
        tabEnabled = cfg.getBoolean("hud.tab", true);
        noticesEnabled = cfg.getBoolean("hud.notices", true);
    }

    void enter(Player player) {
        UUID id = player.getUniqueId();
        if (!viewers.add(player)) return;
        previousBoards.put(id, player.getScoreboard());
        // Always capture the tab surfaces so a toggle of hud.tab between enter and leave
        // cannot leak these maps or leave the match-styled tab list applied (#200).
        previousNames.put(id, player.playerListName());
        previousTabs.put(id, new Tab(player.playerListHeader(), player.playerListFooter()));
        if (barEnabled) player.showBossBar(bar);
        if (sidebarEnabled) player.setScoreboard(board);
    }

    void leave(Player player) {
        if (!viewers.remove(player)) return;
        UUID id = player.getUniqueId();
        player.hideBossBar(bar);
        // Restore whatever was captured on enter, regardless of the current tabEnabled flag (#200).
        Tab tab = previousTabs.remove(id);
        if (tab != null || previousNames.containsKey(id)) {
            player.sendPlayerListHeaderAndFooter(tab == null ? Component.empty() : tab.header(),
                    tab == null ? Component.empty() : tab.footer());
            // Always call the setter: a null captured name is the common case and passing null
            // is what resets the tab entry to the player's vanilla name (#125).
            player.playerListName(previousNames.remove(id));
        }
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
            names(state);
        }
    }

    void notice(Player player, Notices.Priority priority, Component message) {
        if (noticesEnabled) notices.show(player, priority, message, NOTICE_MILLIS);
    }

    private void sidebar(List<String> lines) {
        List<String> entries = HudLines.unique(lines);
        for (String old : shown) {
            if (!entries.contains(old)) board.resetScores(old);
        }
        int score = entries.size();
        for (String entry : entries) objective.getScore(entry).setScore(score--);
        shown = entries;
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
