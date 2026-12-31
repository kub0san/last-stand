package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.Criterion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Characterization tests for the revive seam extracted from Game (#150). */
class ReviveServiceTest {
    private final World world = mock(World.class);
    private final Map<UUID, Participant> players = new LinkedHashMap<>();
    private final Hud hud = mock(Hud.class);
    private final Advancements advancements = mock(Advancements.class);
    private final FogVisuals fogVisuals = mock(FogVisuals.class);
    private final ReviveEffects effects = mock(ReviveEffects.class);
    private final Map<UUID, Integer> sessionRevives = new HashMap<>();
    private final List<Player> closedShops = new ArrayList<>();
    private final AtomicInteger refreshes = new AtomicInteger();
    private int reviveSeconds = 3;
    private int bleedSeconds = 30;
    private boolean bleedCounts = true;
    private ReviveService service;

    @BeforeEach
    void setUp() {
        service = new ReviveService(players, hud, advancements, fogVisuals, sessionRevives,
                () -> reviveSeconds, () -> bleedSeconds, () -> bleedCounts,
                closedShops::add, refreshes::incrementAndGet, effects);
    }

    @Test
    void downClosesShopAppliesDownedStateAndAnnounces() {
        Participant downed = add(player("downed"));
        Player other = player("other");
        add(other);

        service.down(downed);

        assertEquals(Participant.State.DOWNED, downed.state);
        assertEquals(bleedSeconds, downed.bleedLeft);
        assertEquals(0, downed.reviveProgress);
        assertEquals(List.of(downed.player), closedShops);
        assertEquals(1, refreshes.get());
        verify(downed.player).sendMessage(any(Component.class));
        verify(other).sendMessage(any(Component.class));
    }

    @Test
    void downedWithoutHelperBleedsOutAndLeavesFog() {
        bleedSeconds = 2;
        Participant downed = add(player("downed"));
        service.down(downed);

        service.tick();
        assertEquals(1, downed.bleedLeft);
        assertEquals(Participant.State.DOWNED, downed.state);

        service.tick();
        assertEquals(0, downed.bleedLeft);
        assertEquals(Participant.State.OUT, downed.state);
        verify(effects).bleedOut(downed.player);
        verify(fogVisuals).remove(downed.player.getUniqueId());
        assertEquals(2, refreshes.get());
    }

    @Test
    void bleedPausesByDay() {
        bleedSeconds = 2;
        bleedCounts = false;
        Participant downed = add(player("downed"));
        service.down(downed);

        service.tick();
        service.tick();

        assertEquals(2, downed.bleedLeft);
        assertEquals(Participant.State.DOWNED, downed.state);
        verify(effects, never()).bleedOut(any(Player.class));
    }

    @Test
    void sneakingHelperRevivesAfterBaseSeconds() {
        reviveSeconds = 3;
        Participant downed = add(player("downed"));
        Participant helper = add(player("helper"));
        when(helper.player.isSneaking()).thenReturn(true);
        service.down(downed);

        service.tick();
        assertEquals(1, downed.reviveProgress);
        assertEquals(Participant.State.DOWNED, downed.state);
        verify(hud, times(2)).notice(any(Player.class), eq(Notices.Priority.HIGH), any(Component.class));

        service.tick();
        assertEquals(2, downed.reviveProgress);
        assertEquals(Participant.State.DOWNED, downed.state);

        service.tick();
        assertEquals(Participant.State.STANDING, downed.state);
        assertEquals(1, sessionRevives.get(helper.player.getUniqueId()));
        verify(advancements).record(helper.player, Criterion.REVIVES, 1);
        verify(effects).revived(downed.player, helper.player);
        verify(downed).stand(any(Location.class), eq(8.0));
    }

    @Test
    void leavingReviveRangeResetsProgress() {
        reviveSeconds = 3;
        Participant downed = add(player("downed"));
        Participant helper = add(player("helper"));
        when(helper.player.isSneaking()).thenReturn(true, false);
        service.down(downed);
        service.tick();
        assertEquals(1, downed.reviveProgress);

        service.tick();

        assertEquals(0, downed.reviveProgress);
        assertEquals(29, downed.bleedLeft);
        assertEquals(Participant.State.DOWNED, downed.state);
        verify(effects).interrupted(any(Location.class));
    }

    @Test
    void medicPerkShortensRevive() {
        reviveSeconds = 4;
        Participant downed = add(player("downed"));
        Participant helper = add(player("helper"));
        when(helper.player.isSneaking()).thenReturn(true);
        when(helper.perk("def_medic")).thenReturn(0.3);
        service.down(downed);

        service.tick();
        service.tick();
        assertEquals(2, downed.reviveProgress);
        assertEquals(Participant.State.DOWNED, downed.state);

        service.tick();
        assertEquals(Participant.State.STANDING, downed.state);
        verify(effects).revived(downed.player, helper.player);
    }

    @Test
    void heartbeatPlaysAtMostOncePerInterval() {
        bleedSeconds = 30;
        Participant downed = add(player("downed"));
        service.down(downed);

        service.tick();
        verify(effects, times(1)).heartbeat(any(Location.class), eq(29), eq(30));

        service.tick();
        verify(effects, times(1)).heartbeat(any(Location.class), anyInt(), eq(30));

        service.tick();
        verify(effects, times(2)).heartbeat(any(Location.class), anyInt(), eq(30));
    }

    private Player player(String name) {
        return player(name, new Location(world, 0, 64, 0));
    }

    private Player player(String name, Location at) {
        Player p = mock(Player.class);
        when(p.getUniqueId()).thenReturn(UUID.randomUUID());
        when(p.getName()).thenReturn(name);
        when(p.getWorld()).thenReturn(world);
        when(p.getLocation()).thenAnswer(invocation -> at.clone());
        return p;
    }

    private Participant add(Player player) {
        Participant p = mock(Participant.class, withSettings().useConstructor(player,
                mock(dev.laststand.store.StateStore.class)));
        doAnswer(invocation -> {
            p.state = Participant.State.DOWNED;
            p.bleedLeft = invocation.getArgument(0);
            p.reviveProgress = 0;
            return null;
        }).when(p).down(anyInt());
        doAnswer(invocation -> {
            p.state = Participant.State.STANDING;
            return null;
        }).when(p).stand(any(Location.class), anyDouble());
        doAnswer(invocation -> {
            p.state = Participant.State.OUT;
            return null;
        }).when(p).out();
        players.put(player.getUniqueId(), p);
        return p;
    }
}
