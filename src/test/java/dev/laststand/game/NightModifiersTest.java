package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.Modifier;
import dev.laststand.store.StateStore;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Unit tests for the modifier state/roll/announce seam extracted from Game (#150). */
class NightModifiersTest {

    private Plugin plugin;
    private YamlConfiguration cfg;
    private final Map<UUID, Participant> players = new HashMap<>();
    private Player player;
    private NightModifiers modifiers;

    @BeforeEach
    void setUp() {
        cfg = new YamlConfiguration();
        plugin = mock(Plugin.class);
        when(plugin.getConfig()).thenReturn(cfg);
        player = mock(Player.class);
        Participant p = new Participant(player, mock(StateStore.class));
        players.put(UUID.randomUUID(), p);
        modifiers = new NightModifiers(plugin, players);
    }

    @Test
    void defaultsToNoModifier() {
        assertSame(Modifier.NONE, modifiers.current());
        assertFalse(modifiers.isFog());
        assertEquals("", modifiers.titleOrEmpty());
    }

    @Test
    void setAndResetDriveFogAndTitle() {
        modifiers.set(Modifier.FOG);
        assertSame(Modifier.FOG, modifiers.current());
        assertTrue(modifiers.isFog());
        assertEquals(Modifier.FOG.title, modifiers.titleOrEmpty());

        modifiers.reset();
        assertSame(Modifier.NONE, modifiers.current());
        assertFalse(modifiers.isFog());
    }

    @Test
    void nullSetNormalisesToNone() {
        modifiers.set(Modifier.SWARM);
        modifiers.set(null);
        assertSame(Modifier.NONE, modifiers.current());
    }

    @Test
    void disabledConfigReportsDisabledAndDawnRollClearsModifier() {
        cfg.set("modifiers.enabled", false);
        assertFalse(modifiers.enabled());
        modifiers.set(Modifier.FOG);

        modifiers.rollAtDawn(10); // would be a guaranteed boss-night roll if enabled

        assertSame(Modifier.NONE, modifiers.current());
    }

    @Test
    void dawnBeforeFromNightIsAlwaysNone() {
        modifiers.set(Modifier.FOG);
        modifiers.rollAtDawn(1); // default modifiers.from-night = 3
        assertSame(Modifier.NONE, modifiers.current());
    }

    @Test
    void debugRollOnBossNightAlwaysProducesAModifierAndUpdatesState() {
        Modifier rolled = modifiers.rollForDebug(5, new Random(1234)); // night 5 guaranteed

        assertNotSame(Modifier.NONE, rolled);
        assertSame(rolled, modifiers.current());
        // Same seed + same starting state is deterministic.
        NightModifiers second = new NightModifiers(plugin, new HashMap<>());
        assertEquals(rolled, second.rollForDebug(5, new Random(1234)));
    }

    @Test
    void warnSendsToPlayersOnlyWhenActive() {
        modifiers.warn(); // NONE: nothing sent
        verify(player, never()).sendMessage(any(Component.class));

        modifiers.set(Modifier.SWARM);
        modifiers.warn();
        verify(player).sendMessage(any(Component.class));
    }
}
