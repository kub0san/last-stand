package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.Criterion;
import dev.laststand.core.Match;
import dev.laststand.core.Wallet;
import dev.laststand.store.ProfileStore;
import dev.laststand.store.StateStore;
import dev.laststand.zombie.ZombieType;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

/** Characterization tests for the kill-reward and progression seam extracted from Game (#150). */
class MatchRewardsTest {

    private final Plugin plugin = mock(Plugin.class);
    private final Match match = mock(Match.class);
    private final Wallet wallet = new Wallet();
    private final ProfileStore profiles = mock(ProfileStore.class);
    private final Hud hud = mock(Hud.class);
    private final Advancements advancements = mock(Advancements.class);
    private final Map<UUID, Participant> players = new HashMap<>();
    private final Map<UUID, Integer> kills = new HashMap<>();
    private final Map<UUID, Integer> revives = new HashMap<>();

    private MatchRewards rewards(Set<UUID> departed) {
        when(plugin.getConfig()).thenReturn(new YamlConfiguration());
        return new MatchRewards(plugin, match, wallet, profiles, players, kills, revives,
                () -> departed, hud, advancements);
    }

    private Participant addPlayer(UUID id) {
        Player player = mock(Player.class);
        when(player.getUniqueId()).thenReturn(id);
        Participant p = new Participant(player, mock(StateStore.class));
        players.put(id, p);
        return p;
    }

    @Test
    void participantKillCountsStatAdvancementsAndPaysReward() {
        UUID id = UUID.randomUUID();
        addPlayer(id);
        when(match.running()).thenReturn(true);
        MatchRewards r = rewards(Set.of());

        r.onKill(players.get(id).player, ZombieType.WALKER);

        assertEquals(1, kills.get(id));
        verify(advancements).record(players.get(id).player, Criterion.FIRST_KILL, 1);
        verify(advancements).record(players.get(id).player, Criterion.KILLS, 1);
        verify(advancements, never()).record(any(), eq(Criterion.BOSS_KILLS), anyInt());
        assertEquals(10, wallet.balance(id)); // WALKER default reward
        verify(hud).notice(eq(players.get(id).player), any(), any());
    }

    @Test
    void bossKillAlsoRecordsBossAdvancementAndPaysMore() {
        UUID id = UUID.randomUUID();
        addPlayer(id);
        when(match.running()).thenReturn(true);
        MatchRewards r = rewards(Set.of());

        r.onKill(players.get(id).player, ZombieType.BOSS);

        verify(advancements).record(players.get(id).player, Criterion.BOSS_KILLS, 1);
        assertEquals(200, wallet.balance(id)); // BOSS default reward
    }

    @Test
    void nonParticipantKillPaysNothingAndRecordsNothing() {
        UUID id = UUID.randomUUID();
        Player stranger = mock(Player.class);
        when(stranger.getUniqueId()).thenReturn(id);
        when(match.running()).thenReturn(true);
        MatchRewards r = rewards(Set.of());

        r.onKill(stranger, ZombieType.WALKER);

        assertEquals(0, wallet.balance(id));
        verify(advancements, never()).record(any(), any(), anyInt());
        assertTrue(kills.isEmpty());
    }

    @Test
    void progressionCoversPresentAndDepartedPlayersAndPersistsXp() {
        UUID present = UUID.randomUUID();
        UUID departed = UUID.randomUUID();
        addPlayer(present);
        when(match.nights()).thenReturn(15);
        when(match.night()).thenReturn(15);
        when(profiles.loadPerks(any())).thenAnswer(inv -> new PerkProfile());
        when(profiles.savePerks(any(), any())).thenReturn(true);

        MatchRewards r = rewards(Set.of(departed));
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            r.grantProgression(true);
        }

        verify(profiles).savePerks(eq(present), argThat(p -> p.xp() > 0));
        verify(profiles).savePerks(eq(departed), any(PerkProfile.class));
    }
}
