package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class PathRouteTest {
    private static final BlockPos A = new BlockPos(0, 100, 10);
    private static final BlockPos B = new BlockPos(0, 100, 0);
    private static final BlockPos C = new BlockPos(0, 102, -10);

    @Test
    void startsAtTheFirstWaypoint() {
        PathRoute route = new PathRoute(List.of(A, B, C), 2.0);
        assertEquals(A, route.current());
        assertEquals(0, route.index());
        assertFalse(route.finished());
        assertEquals(3, route.size());
    }

    @Test
    void staysOnTheWaypointUntilTheZombieIsCloseEnough() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        assertFalse(route.update(0.5, 100, 15));   // 5 blocks away
        assertEquals(A, route.current());
        assertFalse(route.update(0.5, 100, 13.0)); // 2.5 blocks from waypoint center, outside 2.0
        assertEquals(A, route.current());
    }

    @Test
    void advancesWhenTheZombieReachesTheWaypoint() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        assertTrue(route.update(0.5, 100, 8.5)); // 1.5 blocks from A
        assertEquals(B, route.current());
        assertEquals(1, route.index());
        assertFalse(route.finished());
    }

    @Test
    void advancesThroughSeveralCloseWaypointsInOneUpdate() {
        PathRoute route = new PathRoute(List.of(A, new BlockPos(0, 100, 9), B), 2.0);
        assertTrue(route.update(0.5, 100, 10.5));
        assertEquals(B, route.current());
        assertEquals(2, route.index());
    }

    @Test
    void finishesAfterTheLastWaypointAndStaysFinished() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        route.update(0.5, 100, 10.5);
        assertTrue(route.update(0.5, 100, 0.5));
        assertTrue(route.finished());
        assertEquals(2, route.index());
        assertEquals(B, route.current());
        assertFalse(route.update(0.5, 100, 0.5));
    }

    @Test
    void radiusUsesThreeDimensions() {
        PathRoute route = new PathRoute(List.of(C), 2.0);
        assertFalse(route.update(0.5, 104.5, -9.5)); // 2.5 blocks above C: outside
        assertTrue(route.update(0.5, 103, -9.5));    // 1 block above: inside
        assertTrue(route.finished());
    }

    @Test
    void rejectsEmptyRoutesAndNonPositiveRadius() {
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(), 2.0));
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(A), 0));
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(A), Double.NaN));
    }
}
