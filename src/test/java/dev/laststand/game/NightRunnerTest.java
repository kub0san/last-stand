package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.AssaultGroup;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.core.WaveDirector;
import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.entity.Zombie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Characterization tests for the night director seam extracted from Game (#150). */
class NightRunnerTest {
    private ZombieSpawner zombies;
    private final List<Zombie> alive = new ArrayList<>();
    private int maxAlive = 30;
    private int interBreak = 0;
    private int glowSeconds = 45;
    private int removeSeconds = 90;
    private int standing = 1;

    @BeforeEach
    void setUp() {
        zombies = mock(ZombieSpawner.class);
        when(zombies.alive()).thenReturn(alive);
        when(zombies.spawn(any(), anyDouble(), anyBoolean(), anyInt())).thenReturn(true);
    }

    @Test
    void defaultFactoryBuildsNightPlanAndCapsSpawns() {
        maxAlive = 1;
        Match match = nightMatch(1);
        NightRunner night = runner(match, null);
        night.stop(); // no-op before begin
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        assertEquals(2, night.totalAssaults());
        assertEquals(1, night.currentAssault());
        assertEquals(Match.Event.NONE, night.tick());
        verify(zombies, times(1)).spawn(eq(ZombieType.WALKER), eq(1.0), eq(true), eq(1));
    }

    @Test
    void failedSpawnRetriesInsteadOfSkippingThenDropsLoudly() {
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        when(zombies.spawn(any(), anyDouble(), anyBoolean(), anyInt())).thenReturn(false);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        // Every failed attempt is retried on the next tick; the night must NOT complete
        // while a slot is still pending (#153). The drop happens on the SPAWN_RETRY_LIMIT-th tick.
        for (int i = 0; i < NightRunner.SPAWN_RETRY_LIMIT - 1; i++) {
            assertEquals(Match.Event.NONE, night.tick(), "pending slot retries, night not complete");
            verify(zombies, times(i + 1)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
        }
        // The final attempt also fails, the slot is dropped loudly and the group/night resolves.
        assertEquals(Match.Event.WON, night.tick());
        verify(zombies, times(NightRunner.SPAWN_RETRY_LIMIT)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
        assertEquals(Match.Phase.RESULTS, match.phase());
        assertEquals(Match.Outcome.VICTORY, match.outcome());
    }

    @Test
    void failedSpawnRecoversWhenSpawnerStartsSucceeding() {
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(2, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        when(zombies.spawn(any(), anyDouble(), anyBoolean(), anyInt())).thenReturn(false, false, true, true);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        assertEquals(Match.Event.NONE, night.tick()); // fail 1 -> retry
        assertEquals(Match.Event.NONE, night.tick()); // fail 2 -> retry
        assertEquals(Match.Event.NONE, night.tick()); // both spawn now
        night.onZombieDeath();
        night.onZombieDeath(); // both group members resolved
        assertEquals(Match.Event.WON, night.tick());
        verify(zombies, times(4)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void spawnFailureCounterResetsPerNight() {
        Match match = nightMatch(2);
        NightRunner night = new NightRunner(match, zombies, new Random(1), () -> standing, () -> maxAlive,
                () -> interBreak, () -> glowSeconds, () -> removeSeconds,
                (n, players, modifier) -> new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0))));
        when(zombies.spawn(any(), anyDouble(), anyBoolean(), anyInt())).thenReturn(false);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        // Night 1: exhaust the retry limit; the slot is dropped and the night resolves.
        for (int i = 0; i < NightRunner.SPAWN_RETRY_LIMIT - 1; i++) {
            assertEquals(Match.Event.NONE, night.tick());
        }
        assertEquals(Match.Event.DAY_STARTED, night.tick(), "limit reached: slot dropped, night 1 ends");

        // Night 2 begins with a fresh counter: the first failure retries instead of dropping.
        match.forceNight(2);
        night.beginNight(2, 1, Modifier.NONE, Set.of());
        assertEquals(Match.Event.NONE, night.tick(), "fresh night retries from zero");
        verify(zombies, times(NightRunner.SPAWN_RETRY_LIMIT + 1)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void bossSpawnAppliesHealthMultiplierAndStandingCount() {
        Match match = nightMatch(1);
        standing = 3;
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(0, 0, 0, 0, 1, 2.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        night.tick();

        // hm * (0.5 + 0.25 * standing) with standing >= 1
        verify(zombies).spawn(ZombieType.BOSS, 2.5, true, 3);
    }

    @Test
    void specialWalkerQueueReplacesWalkerSlots() {
        Match match = nightMatch(2);
        match.forceNight(2);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(2, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(2, 1, Modifier.NONE, Set.of());

        night.tick();

        verify(zombies, times(2)).spawn(eq(ZombieType.CRAWLER), anyDouble(), eq(true), eq(1));
        verify(zombies, never()).spawn(eq(ZombieType.WALKER), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void positiveInterAssaultBreakCountsDownThenAdvances() {
        interBreak = 2;
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(
                new AssaultGroup(1, 0, 0, 0, 0, 1.0),
                new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        night.tick(); // spawn assault 1
        night.onZombieDeath(); // group 1 complete
        assertEquals(1, night.currentAssault());

        night.tick(); // start break (2)
        assertEquals(1, night.currentAssault());
        verify(zombies, times(1)).spawn(any(), anyDouble(), anyBoolean(), anyInt());

        night.tick(); // break 2 -> 1
        assertEquals(1, night.currentAssault());
        verify(zombies, times(1)).spawn(any(), anyDouble(), anyBoolean(), anyInt());

        night.tick(); // break 1 -> 0, advance and spawn assault 2
        assertEquals(2, night.currentAssault());
        verify(zombies, times(2)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void zeroInterAssaultBreakAdvancesImmediately() {
        interBreak = 0;
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(
                new AssaultGroup(1, 0, 0, 0, 0, 1.0),
                new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        night.tick();
        night.onZombieDeath();

        night.tick();
        assertEquals(2, night.currentAssault());
        verify(zombies, times(2)).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void breakRestartsWhileWorldZombiesRemain() {
        interBreak = 1;
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(
                new AssaultGroup(1, 0, 0, 0, 0, 1.0),
                new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        night.tick();
        night.onZombieDeath();
        night.tick(); // starts break = 1
        assertEquals(1, night.currentAssault());

        alive.add(mock(Zombie.class));
        night.tick(); // break expires but a zombie is still alive: no advance, then restarts break
        assertEquals(1, night.currentAssault());
        verify(zombies, times(1)).spawn(any(), anyDouble(), anyBoolean(), anyInt());

        night.tick(); // still alive, another tick in the restarted break
        assertEquals(1, night.currentAssault());

        alive.clear();
        night.tick(); // break expires with empty world: advance
        assertEquals(2, night.currentAssault());
    }

    @Test
    void dayStartedReturnedAfterFinalGroupOnEarlierNight() {
        Match match = nightMatch(2);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        night.tick();
        night.onZombieDeath();

        assertEquals(Match.Event.DAY_STARTED, night.tick());
        assertEquals(Match.Phase.DAY, match.phase());
        assertEquals(2, match.night());
    }

    @Test
    void destroyedCorePreventsDirectorProcessing() {
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());
        match.damageShop(1000);

        assertEquals(Match.Event.NONE, night.tick());

        verify(zombies, never()).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    @Test
    void cullRemovesStragglersRelocatesBossesAndGlowsOthers() {
        glowSeconds = 45;
        removeSeconds = 90;
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());

        Zombie overdueWalker = mock(Zombie.class);
        Zombie overdueBoss = mock(Zombie.class);
        Zombie glowing = mock(Zombie.class);
        Zombie fresh = mock(Zombie.class);
        alive.addAll(List.of(overdueWalker, overdueBoss, glowing, fresh));
        when(zombies.idleTicks(overdueWalker)).thenReturn(1800L);
        when(zombies.type(overdueWalker)).thenReturn(ZombieType.WALKER);
        when(zombies.idleTicks(overdueBoss)).thenReturn(2000L);
        when(zombies.type(overdueBoss)).thenReturn(ZombieType.BOSS);
        when(zombies.idleTicks(glowing)).thenReturn(900L);
        when(zombies.idleTicks(fresh)).thenReturn(899L);

        night.tick();

        verify(zombies).forget(overdueWalker);
        verify(overdueWalker).remove();
        verify(zombies).relocate(overdueBoss);
        verify(overdueBoss, never()).remove();
        verify(glowing).setGlowing(true);
        verify(fresh).setGlowing(false);
    }

    @Test
    void stopClearsDirector() {
        Match match = nightMatch(1);
        WaveDirector director = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        NightRunner night = runner(match, director);
        night.beginNight(1, 1, Modifier.NONE, Set.of());
        night.stop();

        assertEquals(Match.Event.NONE, night.tick());
        verify(zombies, never()).spawn(any(), anyDouble(), anyBoolean(), anyInt());
    }

    private static Match nightMatch(int nights) {
        Match match = new Match(nights, 300, 1000, 60, 24, 400);
        match.start();
        match.forceNight(1);
        return match;
    }

    private NightRunner runner(Match match, WaveDirector preset) {
        return new NightRunner(match, zombies, new Random(1), () -> standing, () -> maxAlive,
                () -> interBreak, () -> glowSeconds, () -> removeSeconds,
                (night, players, modifier) -> preset == null
                        ? WaveDirector.forNight(night, players, modifier) : preset);
    }
}
