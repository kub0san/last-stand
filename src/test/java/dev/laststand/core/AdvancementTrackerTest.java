package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class AdvancementTrackerTest {
    @Test
    void firstKillUnlocks() {
        var p = AdvancementTracker.record(AdvancementTracker.Progress.empty(), Criterion.FIRST_KILL, 1);
        assertTrue(p.unlocked("first_kill"));
        assertEquals(1, p.counter(Criterion.FIRST_KILL));
    }

    @Test
    void counterAccumulates() {
        var p = AdvancementTracker.record(AdvancementTracker.Progress.empty(), Criterion.KILLS, 2);
        p = AdvancementTracker.record(p, Criterion.KILLS, 3);
        assertEquals(5, p.counter(Criterion.KILLS));
    }

    @Test
    void noDuplicateUnlock() {
        var p = AdvancementTracker.record(AdvancementTracker.Progress.empty(), Criterion.FIRST_KILL, 1);
        var before = p;
        p = AdvancementTracker.record(p, Criterion.FIRST_KILL, 1);
        assertEquals(1, p.unlocked().size());
        assertTrue(AdvancementTracker.newlyUnlocked(before, p).isEmpty());
    }

    @Test
    void progressIsLifetimeAcrossMatches() {
        var p = AdvancementTracker.record(AdvancementTracker.Progress.empty(), Criterion.NIGHTS_SURVIVED, 2);
        p = AdvancementTracker.record(p, Criterion.NIGHTS_SURVIVED, 1); // next match continues the total
        assertEquals(3, p.counter(Criterion.NIGHTS_SURVIVED));
        assertTrue(p.unlocked("nights_3"));
    }

    @Test
    void winUnlocksTheFinalAdvancement() {
        var p = AdvancementTracker.record(AdvancementTracker.Progress.empty(), Criterion.WINS, 1);
        assertTrue(p.unlocked("win"));
    }

    @Test
    void unknownCriterionDoesNothing() {
        var empty = AdvancementTracker.Progress.empty();
        assertSame(empty, AdvancementTracker.record(empty, null, 5));
        assertSame(empty, AdvancementTracker.record(empty, Criterion.KILLS, 0));
    }
}
