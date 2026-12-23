package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

class SpawnAnimationTest {
    private static final IntPredicate OPEN = y -> true;

    private static IntPredicate solidAt(Set<Integer> ys) { return ys::contains; }

    @Test
    void offsetStartsBuriedAndReachesTheSurface() {
        assertEquals(-2, SpawnAnimation.offsetY(0, 20, 2), 1e-9);
        assertEquals(-1, SpawnAnimation.offsetY(10, 20, 2), 1e-9);
        assertEquals(0, SpawnAnimation.offsetY(20, 20, 2), 1e-9);
    }

    @Test
    void offsetClampsPastTheEnd() {
        assertEquals(-2, SpawnAnimation.offsetY(-5, 20, 2), 1e-9);
        assertEquals(0, SpawnAnimation.offsetY(25, 20, 2), 1e-9);
    }

    @Test
    void offsetIsZeroWhenDisabled() {
        assertEquals(0, SpawnAnimation.offsetY(5, 0, 2), 1e-9);
    }

    @Test
    void revealOnlyAfterTheFirstQuarter() {
        assertFalse(SpawnAnimation.revealed(4, 20));
        assertTrue(SpawnAnimation.revealed(5, 20));
        assertTrue(SpawnAnimation.revealed(19, 20));
        assertFalse(SpawnAnimation.revealed(0, 0));
    }

    @Test
    void depthCapsAtTheMobHeightAndTheRoom() {
        assertEquals(1.95, SpawnAnimation.depth(1.95, 10), 1e-9);
        assertEquals(2.5, SpawnAnimation.depth(2.73, 10), 1e-9);
        assertEquals(1, SpawnAnimation.depth(5, 1), 1e-9);
        assertEquals(0, SpawnAnimation.depth(2, 0), 1e-9);
    }

    @Test
    void groundFindsTheFloorUnderTheSpawn() {
        assertEquals(100, SpawnAnimation.ground(100, 4, 2, 2, solidAt(Set.of(99)), OPEN));
    }

    @Test
    void groundRisesOutOfABuriedSpawn() {
        assertEquals(101, SpawnAnimation.ground(100, 4, 2, 2, solidAt(Set.of(100)), OPEN));
    }

    @Test
    void groundDropsToAFloatingSpawn() {
        assertEquals(100, SpawnAnimation.ground(102, 4, 2, 2, solidAt(Set.of(99)), OPEN));
    }

    @Test
    void groundRequiresHeadroomForTheWholeBody() {
        IntPredicate ceiling = y -> y <= 101; // only 100 and 101 are clear above the floor at 99
        assertEquals(SpawnAnimation.NO_GROUND,
                SpawnAnimation.ground(100, 4, 2, 3, solidAt(Set.of(99)), ceiling));
        assertEquals(100,
                SpawnAnimation.ground(100, 4, 2, 2, solidAt(Set.of(99)), ceiling));
    }

    @Test
    void groundSkipsLiquidSupport() {
        // 99 is water: neither support nor clear body space
        IntPredicate clear = y -> y != 99;
        assertEquals(SpawnAnimation.NO_GROUND,
                SpawnAnimation.ground(101, 4, 2, 2, solidAt(Set.of(95)), clear));
        assertEquals(97,
                SpawnAnimation.ground(101, 4, 2, 2, solidAt(Set.of(96)), clear));
    }

    @Test
    void groundReturnsNoGroundOverTheVoid() {
        assertEquals(SpawnAnimation.NO_GROUND, SpawnAnimation.ground(100, 4, 2, 2, y -> false, OPEN));
    }
}
