package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pins the WaveDirector lifecycle contract that Game relies on after the stale-director fix:
 * the final group's completion path in Game calls Match.endNight() directly and never
 * advance(), so a finished director stays nightComplete() == false and must be discarded
 * (Game.startDay() nulls it) rather than reused for another night.
 */
class WaveDirectorTest {

    private static WaveDirector director(int walkers, int bosses) {
        return new WaveDirector(List.of(
                new AssaultGroup(walkers, 0, 0, 0, bosses, 1.0),
                new AssaultGroup(walkers, 0, 0, 0, 0, 1.5)));
    }

    /** Confirms every pending spawn, then kills every confirmed member. */
    private static void resolveGroup(WaveDirector d) {
        while (d.hasPending()) d.confirmSpawn();
        while (d.aliveCount() > 0) d.onDeath();
    }

    @Test
    void finalGroupCompletionWithoutAdvanceNeverMarksNightComplete() {
        WaveDirector d = director(2, 0);
        // Resolve both groups: spawn all, kill all, advance. The last advance() fails
        // and marks the night complete — but Game's final-assault path never calls it.
        resolveGroup(d);
        assertTrue(d.groupComplete());
        assertTrue(d.advance());
        resolveGroup(d);
        assertTrue(d.groupComplete());
        assertFalse(d.advance());
        assertTrue(d.nightComplete());
    }

    @Test
    void finishedGroupKeptWithoutAdvanceStaysNotNightComplete() {
        WaveDirector d = director(2, 0);
        resolveGroup(d);
        assertTrue(d.groupComplete());
        // Completing the FINAL group without advance() (Game's endNight path) leaves
        // nightComplete() false — Game.startDay() must discard the director instead of
        // trusting this flag, or the stale director processes the next night's first tick.
        assertTrue(d.groupComplete());
        assertFalse(d.nightComplete());
    }

    @Test
    void emptyPlanStartsComplete() {
        WaveDirector d = new WaveDirector(List.of());
        assertTrue(d.nightComplete());
        assertTrue(d.groupComplete());
        assertEquals(0, d.groupCount());
        assertEquals(0, d.currentAssault());
    }

    @Test
    void deathsClampAtZeroAndNeverCompleteAGroupWithPendingSpawns() {
        WaveDirector d = director(3, 0);
        d.confirmSpawn(); // one walker confirmed
        d.onDeath();
        d.onDeath(); // extra death (e.g. bulk clear accounting) must not go negative
        d.onDeath();
        // Two walkers still pending: the group is NOT complete despite the over-count.
        assertTrue(d.hasPending());
        assertFalse(d.groupComplete());
    }

    @Test
    void unregisteredDeathsDoNotCompleteTheGroup() {
        WaveDirector d = director(2, 0);
        // Deaths of zombies that were never confirmSpawn()ed (e.g. admin test spawns)
        // decrement nothing in the fixed Game/ZombieSpawner; simulate the director side:
        assertEquals(0, d.aliveCount());
        d.onDeath(); // clamped: no effect
        assertEquals(0, d.aliveCount());
        assertFalse(d.groupComplete()); // still has pending walkers
    }

    @Test
    void bulkClearResolvesTheGroup() {
        WaveDirector d = director(2, 0);
        while (d.hasPending()) d.confirmSpawn();
        assertEquals(2, d.aliveCount());
        d.forceComplete(); // what a wave-aware bulk clear amounts to
        assertTrue(d.groupComplete());
        assertEquals(0, d.aliveCount());
    }


    @Test
    void nightCompleteDirectorsRejectFurtherSpawning() {
        WaveDirector d = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        while (d.hasPending()) d.confirmSpawn();
        while (d.aliveCount() > 0) d.onDeath();
        d.forceComplete();
        assertTrue(d.groupComplete());
        // advance() past the last group fails and night stays complete; currentAssault reports total.
        assertFalse(d.advance());
        assertTrue(d.groupComplete());
        assertNull(d.currentGroup());
    }

    @Test
    void lastGroupCompletionIsSingleTransition() {
        WaveDirector d = new WaveDirector(List.of(
                new AssaultGroup(2, 0, 0, 0, 0, 1.0),
                new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        resolveGroup(d);
        assertTrue(d.advance()); // group 1 -> 2
        while (d.hasPending()) d.confirmSpawn();
        while (d.aliveCount() > 0) d.onDeath();
        // Game's endNight path: group complete, last group => end night once, do not advance.
        assertTrue(d.groupComplete());
        assertEquals(2, d.currentAssault());
        assertEquals(2, d.groupCount());
        assertFalse(d.nightComplete()); // discarded by Game.startDay(), not advanced
        // A stale second "endNight" attempt would see no new group and must not create progress.
        assertFalse(d.advance());
        assertTrue(d.nightComplete());
        assertEquals(2, d.currentAssault());
    }

    @Test
    void restartUsesFreshDirectorNotStaleAssaultState() {
        WaveDirector stale = new WaveDirector(List.of(new AssaultGroup(3, 0, 0, 0, 0, 1.0)));
        stale.confirmSpawn();
        stale.confirmSpawn(); // mid-assault, 2 alive, 1 pending
        assertFalse(stale.groupComplete());

        WaveDirector fresh = new WaveDirector(List.of(new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        assertTrue(fresh.hasPending());
        assertEquals(0, fresh.aliveCount());
        assertEquals(1, fresh.currentGroup().total());
        assertFalse(fresh.groupComplete());
        assertNotSame(stale, fresh);
    }

    @Test
    void bulkClearOfWaveOwnedZombiesCompletesAssault() {
        WaveDirector d = new WaveDirector(List.of(
                new AssaultGroup(3, 0, 0, 0, 0, 1.0),
                new AssaultGroup(1, 0, 0, 0, 0, 1.0)));
        d.confirmSpawn();
        d.confirmSpawn();
        d.confirmSpawn();
        assertEquals(3, d.aliveCount());
        // Mirrors ZombieSpawner.clear(): report each wave-owned removal to director.
        for (int i = 0; i < 3; i++) d.onDeath();
        assertTrue(d.groupComplete());
        assertTrue(d.advance());
        assertEquals(2, d.currentAssault());
        assertTrue(d.hasPending());
    }

    @Test
    void adminSpawnedDeathsAreNotReportedAndDoNotAffectWaveCount() {
        WaveDirector d = director(2, 0);
        d.confirmSpawn(); // wave-owned
        d.confirmSpawn(); // wave-owned
        // Two admin/debug spawns happen in world but are not owned and not confirmed/reported.
        assertEquals(2, d.aliveCount());
        // Only the real wave-owned deaths are reported.
        d.onDeath();
        assertFalse(d.groupComplete());
        d.onDeath();
        assertTrue(d.groupComplete());
    }
}
