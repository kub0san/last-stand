package dev.laststand.game;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Tab-list name restore must also cover players who had no custom name before the match (#125). */
class HudTest {
    private MockedStatic<Bukkit> bukkit;
    private Plugin plugin;
    private Player player;

    @BeforeEach
    void setUp() {
        bukkit = org.mockito.Mockito.mockStatic(Bukkit.class);
        ScoreboardManager manager = mock(ScoreboardManager.class);
        Scoreboard board = mock(Scoreboard.class);
        Objective objective = mock(Objective.class);
        bukkit.when(Bukkit::getScoreboardManager).thenReturn(manager);
        when(manager.getNewScoreboard()).thenReturn(board);
        // Criteria.DUMMY resolves to null with Bukkit statically mocked; nullable matches that.
        when(board.registerNewObjective(anyString(), nullable(Criteria.class), any(Component.class)))
                .thenReturn(objective);
        when(objective.getScore(anyString())).thenReturn(mock(org.bukkit.scoreboard.Score.class));

        plugin = mock(Plugin.class);
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());

        player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(java.util.UUID.randomUUID());
        when(player.getScoreboard()).thenReturn(mock(Scoreboard.class));
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    @Test
    void leaveResetsTabNameToVanillaWhenNoPreviousNameExisted() {
        when(player.playerListName()).thenReturn(null); // common case: no custom tab name
        Hud hud = new Hud(plugin);

        hud.enter(player);
        hud.leave(player);

        // Passing null is the reset; the old null-guard skipped this and left the match name.
        verify(player).playerListName((Component) isNull());
    }

    @Test
    void leaveRestoresAPreviousCustomName() {
        Component original = Component.text("Steve");
        when(player.playerListName()).thenReturn(original);
        Hud hud = new Hud(plugin);

        hud.enter(player);
        hud.leave(player);

        verify(player).playerListName(original);
    }

    @Test
    void leaveWithoutEnterTouchesNothing() {
        Hud hud = new Hud(plugin);
        hud.leave(player);
        verify(player, never()).playerListName(any(Component.class));
    }

    @Test
    void reloadAppliesTabToggleWithoutRestart() {
        Hud hud = new Hud(new YamlConfiguration()); // hud.tab defaults to true
        YamlConfiguration reloaded = new YamlConfiguration();
        reloaded.set("hud.tab", false);
        hud.reload(reloaded);

        hud.enter(player);
        hud.update(new dev.laststand.core.HudLines.HudState(
                dev.laststand.core.Match.Phase.NIGHT, 1, 15, 0, 1, 1, "", 3, 100, 100, 1, 1,
                java.util.List.of()));

        // With tab disabled after reload, update must not paint the tab list.
        // (leave still restores whatever was captured on enter — see #200.)
        verify(player, never()).sendPlayerListHeaderAndFooter(any(), any());
        hud.leave(player);
    }

    @Test
    void tabToggleBetweenEnterAndLeaveStillRestoresCapturedState() {
        Component originalName = Component.text("Original");
        Component originalHeader = Component.text("Old header");
        Component originalFooter = Component.text("Old footer");
        when(player.playerListName()).thenReturn(originalName);
        when(player.playerListHeader()).thenReturn(originalHeader);
        when(player.playerListFooter()).thenReturn(originalFooter);

        Hud hud = new Hud(new YamlConfiguration()); // hud.tab = true on enter
        hud.enter(player);
        YamlConfiguration reloaded = new YamlConfiguration();
        reloaded.set("hud.tab", false);
        hud.reload(reloaded); // admin toggles tab off while a match is running
        hud.leave(player);

        verify(player).playerListName(originalName);
        verify(player).sendPlayerListHeaderAndFooter(originalHeader, originalFooter);
    }
}
