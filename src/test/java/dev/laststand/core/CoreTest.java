package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BuildRules.Verdict;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class CoreTest {
    private final BuildRules rules = new BuildRules(
            new Cuboid(new BlockPos(-10, 100, -10), new BlockPos(10, 105, 10)),
            List.of(new Cuboid(new BlockPos(2, 105, 2), new BlockPos(-2, 100, -2))),
            Set.of("OAK_PLANKS"));

    @Test
    void buildRules() {
        assertEquals(Verdict.OK, rules.check(new BlockPos(5, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.NO_BUILD_ZONE, rules.check(new BlockPos(2, 100, -2), "OAK_PLANKS"));
        assertEquals(Verdict.TOO_HIGH, rules.check(new BlockPos(5, 106, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(11, 100, 0), "OAK_PLANKS"));
        assertEquals(Verdict.MATERIAL_NOT_ALLOWED, rules.check(new BlockPos(5, 100, 5), "TNT"));
    }

    @Test
    void buildRulesDefensivelyCopiesItsCollections() {
        List<Cuboid> zones = new java.util.ArrayList<>();
        Set<String> materials = new java.util.HashSet<>(Set.of("OAK_PLANKS"));
        BuildRules copy = new BuildRules(
                new Cuboid(new BlockPos(-10, 100, -10), new BlockPos(10, 105, 10)),
                zones, materials, 105);
        zones.add(new Cuboid(new BlockPos(0, 100, 0), new BlockPos(5, 105, 5)));
        materials.add("TNT");
        assertEquals(Verdict.OK, copy.check(new BlockPos(2, 100, 2), "OAK_PLANKS"),
                "mutating the caller's zone list must not change the rules (#183)");
        assertEquals(Verdict.MATERIAL_NOT_ALLOWED, copy.check(new BlockPos(5, 100, 5), "TNT"),
                "mutating the caller's material set must not change the rules (#183)");
        assertThrows(UnsupportedOperationException.class, () -> copy.noBuild().add(null));
        assertThrows(UnsupportedOperationException.class, () -> copy.materials().add("STONE"));
    }

    @Test
    void cuboidNormalizesSwappedCorners() {
        Cuboid c = new Cuboid(new BlockPos(10, 105, 10), new BlockPos(-10, 100, -10));
        assertEquals(new BlockPos(-10, 100, -10), c.min());
        assertEquals(new BlockPos(10, 105, 10), c.max());
        assertTrue(c.contains(new BlockPos(-10, 100, -10)));
        assertTrue(c.contains(new BlockPos(10, 105, 10)));
        assertTrue(c.contains(new BlockPos(0, 102, 0)));
        assertFalse(c.contains(new BlockPos(-11, 100, 0)));
        assertFalse(c.contains(new BlockPos(0, 106, 0)));
        assertFalse(c.contains(new BlockPos(0, 100, 11)));
    }

    @Test
    void buildRulesEdgesAreInclusive() {
        assertEquals(Verdict.OK, rules.check(new BlockPos(-10, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(10, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(-11, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(11, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(5, 100, -10), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(5, 100, 10), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(5, 100, -11), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(5, 100, 11), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(5, 100, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OUTSIDE_ARENA, rules.check(new BlockPos(5, 99, 5), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(5, 105, 5), "OAK_PLANKS"));
        assertEquals(Verdict.TOO_HIGH, rules.check(new BlockPos(5, 106, 5), "OAK_PLANKS"));
        assertEquals(Verdict.NO_BUILD_ZONE, rules.check(new BlockPos(-2, 100, -2), "OAK_PLANKS"));
        assertEquals(Verdict.NO_BUILD_ZONE, rules.check(new BlockPos(2, 105, 2), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(3, 100, 0), "OAK_PLANKS"));
        assertEquals(Verdict.OK, rules.check(new BlockPos(0, 100, -3), "OAK_PLANKS"));
    }

    @Test
    void placedBlocksRemoveAndClear() {
        PlacedBlocks blocks = new PlacedBlocks();
        BlockPos a = new BlockPos(1, 0, 0), b = new BlockPos(2, 0, 0);
        blocks.add(a);
        blocks.add(b);
        blocks.remove(a);
        assertFalse(blocks.contains(a));
        assertTrue(blocks.contains(b));
        assertEquals(1, blocks.size());
        assertEquals(0, blocks.hit(a));
        blocks.clear();
        assertEquals(0, blocks.size());
        assertTrue(blocks.all().isEmpty());
        assertFalse(blocks.contains(b));
    }

    @Test
    void placedBlocksForgetDamageWhenReplaced() {
        PlacedBlocks blocks = new PlacedBlocks();
        BlockPos p = new BlockPos(0, 0, 0);
        assertEquals(0, blocks.hit(p));
        blocks.add(p);
        assertEquals(1, blocks.hit(p));
        assertEquals(2, blocks.hit(p));
        blocks.remove(p);
        blocks.add(p);
        assertEquals(1, blocks.hit(p));
    }

    @Test
    void placedBlocksVersionBumpsOnMutations() {
        PlacedBlocks blocks = new PlacedBlocks();
        long v0 = blocks.version();
        assertEquals(v0, blocks.version(), "reading the version is not a mutation");
        blocks.add(new BlockPos(1, 0, 0));
        long v1 = blocks.version();
        assertTrue(v1 > v0, "add bumps the version");
        blocks.hit(new BlockPos(1, 0, 0));
        assertEquals(v1, blocks.version(), "damage is not persisted state");
        blocks.remove(new BlockPos(1, 0, 0));
        long v2 = blocks.version();
        assertTrue(v2 > v1, "remove bumps the version");
        blocks.add(new BlockPos(2, 0, 0));
        long v3 = blocks.version();
        assertTrue(v3 > v2, "add bumps the version again");
        blocks.clear();
        assertTrue(blocks.version() > v3, "clear bumps the version");
    }

    @Test
    void stuckAfterPatienceUnlessMoving() {
        StuckDetector d = new StuckDetector(0.75, 60);
        assertFalse(d.sample(0, 0, 0));
        assertFalse(d.sample(0.2, 0, 59));
        assertTrue(d.sample(0.2, 0, 60));
        assertFalse(d.sample(2, 0, 61));
        d.reset();
        assertFalse(d.sample(2, 0, 500));
    }

    @Test
    void progressStuckWhenDistanceStopsImproving() {
        StuckDetector d = new StuckDetector(0.75, 60);
        assertFalse(d.progress(10, 0));
        assertFalse(d.progress(10, 59)); // pacing sideways: no progress
        assertTrue(d.progress(10, 60));
        assertFalse(d.progress(9.0, 61)); // real progress resets the anchor
        assertFalse(d.progress(9.0, 120));
        assertTrue(d.progress(9.0, 121)); // then no progress is stuck again
    }

    @Test
    void idleTrackerResetsOnProgressAndForgetsRemoved() {
        IdleTracker idle = new IdleTracker();
        UUID id = UUID.randomUUID();
        idle.track(id, 100);
        assertEquals(0, idle.idleTicks(id, 100));
        assertEquals(40, idle.idleTicks(id, 140));
        idle.progress(id, 140);
        assertEquals(0, idle.idleTicks(id, 140));
        assertEquals(30, idle.idleTicks(id, 170));
        idle.remove(id);
        assertEquals(-1, idle.idleTicks(id, 200)); // removed entries are forgotten

        UUID other = UUID.randomUUID();
        idle.progress(other, 5); // progress also starts tracking
        assertEquals(10, idle.idleTicks(other, 15));
        idle.clear();
        assertEquals(-1, idle.idleTicks(other, 15));
    }

    @Test
    void progressFollowsSlowSteadyApproach() {
        StuckDetector d = new StuckDetector(0.75, 60);
        for (int tick = 0; tick <= 100; tick++) {
            assertFalse(d.progress(100 - 0.2 * tick, tick), "stuck at tick " + tick);
        }
    }

    @Test
    void stepProgressCountsOnlyGroundedNetGain() {
        assertFalse(StepProgress.advanced(Double.NaN, 100, true), "no baseline yet");
        assertFalse(StepProgress.advanced(100, 100.4, true), "less than half a block");
        assertTrue(StepProgress.advanced(100, 100.5, true), "half block step");
        assertFalse(StepProgress.advanced(100, 101, false), "mid-jump is not progress");
        assertFalse(StepProgress.advanced(101, 100.2, true), "stepping down is not progress");
    }
}
