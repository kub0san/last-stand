package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Pins the production wave planner, the game's core balance rule (#156). The values below were
 * hand-computed from AssaultPlan.groups and mirrored against the old wave-table test; every
 * future balance change must consciously update this file.
 */
class AssaultPlanTest {

    @Test
    void nightOneSinglePlayer() {
        List<AssaultGroup> groups = AssaultPlan.groups(1, 1);
        assertEquals(2, groups.size());
        assertEquals(new AssaultGroup(2, 0, 0, 0, 0, 1.0), groups.get(0));
        assertEquals(new AssaultGroup(3, 0, 0, 0, 0, 1.0), groups.get(1));
        assertEquals(5, total(groups));
    }

    @Test
    void nightThreeSinglePlayerRunnersAppear() {
        List<AssaultGroup> groups = AssaultPlan.groups(3, 1);
        assertEquals(2, groups.size());
        assertEquals(new AssaultGroup(4, 0, 0, 0, 0, 1.16), groups.get(0));
        assertEquals(new AssaultGroup(3, 0, 1, 0, 0, 1.16), groups.get(1));
        assertEquals(8, total(groups));
    }

    @Test
    void nightFiveBossNightFourPlayers() {
        List<AssaultGroup> groups = AssaultPlan.groups(5, 4);
        assertEquals(3, groups.size());
        // horde 21 split 7/7/7; climbers 3, runners 3 spread evenly; boss rides in the last group
        assertEquals(new AssaultGroup(5, 1, 1, 0, 0, 1.32), groups.get(0));
        assertEquals(new AssaultGroup(5, 1, 1, 0, 0, 1.32), groups.get(1));
        assertEquals(new AssaultGroup(4, 1, 1, 0, 1, 1.32), groups.get(2));
        assertEquals(21, total(groups));
    }

    @Test
    void nightSevenBombersJoinFourPlayers() {
        List<AssaultGroup> groups = AssaultPlan.groups(7, 4);
        assertEquals(3, groups.size());
        assertEquals(new AssaultGroup(7, 1, 1, 0, 0, 1.48), groups.get(0));
        assertEquals(new AssaultGroup(6, 1, 1, 1, 0, 1.48), groups.get(1));
        assertEquals(new AssaultGroup(4, 2, 2, 1, 0, 1.48), groups.get(2));
        assertEquals(27, total(groups));
    }

    @Test
    void nightFifteenFiveGroupsSixPlayers() {
        List<AssaultGroup> groups = AssaultPlan.groups(15, 6);
        assertEquals(5, groups.size());
        // horde 68 split 13x4 + 16; climbers 20, runners 10, bombers 5 spread evenly; boss last
        assertEquals(new AssaultGroup(6, 4, 2, 1, 0, 2.12), groups.get(0));
        assertEquals(new AssaultGroup(6, 4, 2, 1, 0, 2.12), groups.get(1));
        assertEquals(new AssaultGroup(6, 4, 2, 1, 0, 2.12), groups.get(2));
        assertEquals(new AssaultGroup(6, 4, 2, 1, 0, 2.12), groups.get(3));
        assertEquals(new AssaultGroup(8, 4, 2, 1, 1, 2.12), groups.get(4));
        assertEquals(68, total(groups));
    }

    @Test
    void swarmMultipliesWalkersRunnersAndCutsHealth() {
        List<AssaultGroup> groups = AssaultPlan.groups(3, 1, Modifier.SWARM);
        assertEquals(2, groups.size());
        assertEquals(new AssaultGroup(6, 0, 0, 0, 0, 0.696), groups.get(0));
        assertEquals(new AssaultGroup(5, 0, 2, 0, 0, 0.696), groups.get(1));
    }

    @Test
    void climbersConvertHalfTheWalkersPreservingTotal() {
        List<AssaultGroup> plain = AssaultPlan.groups(7, 4, Modifier.NONE);
        List<AssaultGroup> groups = AssaultPlan.groups(7, 4, Modifier.CLIMBERS);
        assertEquals(new AssaultGroup(4, 4, 1, 0, 0, 1.48), groups.get(0));
        assertEquals(new AssaultGroup(3, 4, 1, 1, 0, 1.48), groups.get(1));
        assertEquals(new AssaultGroup(2, 4, 2, 1, 0, 1.48), groups.get(2));
        assertEquals(total(plain), total(groups));
    }

    @Test
    void groupCountStepsAtFourEightAndTwelve() {
        assertEquals(2, AssaultPlan.groupCount(1));
        assertEquals(2, AssaultPlan.groupCount(3));
        assertEquals(3, AssaultPlan.groupCount(4));
        assertEquals(3, AssaultPlan.groupCount(7));
        assertEquals(4, AssaultPlan.groupCount(8));
        assertEquals(4, AssaultPlan.groupCount(11));
        assertEquals(5, AssaultPlan.groupCount(12));
        assertEquals(5, AssaultPlan.groupCount(15));
    }

    @Test
    void totalZombiesMatchesGroupSums() {
        assertEquals(5, AssaultPlan.totalZombies(1, 1));
        assertEquals(21, AssaultPlan.totalZombies(5, 4));
        assertEquals(68, AssaultPlan.totalZombies(15, 6));
    }

    @Test
    void noGroupSplitsBelowZeroWalkers() {
        // Monotone growth sanity + never-negative walkers across a wide sweep.
        int previous = 0;
        for (int night = 1; night <= 20; night++) {
            for (int players = 1; players <= 8; players++) {
                for (AssaultGroup g : AssaultPlan.groups(night, players)) {
                    assertTrue(g.walkers() >= 0, "negative walkers night=" + night);
                }
            }
            assertTrue(AssaultPlan.totalZombies(night, 4) >= previous);
            previous = AssaultPlan.totalZombies(night, 4);
        }
    }

    private static int total(List<AssaultGroup> groups) {
        return groups.stream().mapToInt(AssaultGroup::total).sum();
    }
}
