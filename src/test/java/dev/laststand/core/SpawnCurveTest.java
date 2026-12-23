package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class SpawnCurveTest {
    @Test
    void startsAtTheBaseRateAndDoublesBySunrise() {
        assertEquals(1, SpawnCurve.count(1, 1, 100, 100));
        assertEquals(2, SpawnCurve.count(1, 1, 0, 100));
    }

    @Test
    void growsWithNightAndTeamSize() {
        assertTrue(SpawnCurve.count(9, 1, 50, 100) > SpawnCurve.count(1, 1, 50, 100));
        assertTrue(SpawnCurve.count(1, 6, 50, 100) > SpawnCurve.count(1, 1, 50, 100));
    }

    @Test
    void neverDropsAsSunriseApproaches() {
        int previous = 0;
        for (int left = 100; left >= 0; left--) {
            int count = SpawnCurve.count(5, 4, left, 100);
            assertTrue(count >= previous, "left " + left);
            previous = count;
        }
    }

    @Test
    void zeroLengthNightIsSafe() {
        assertEquals(2, SpawnCurve.count(1, 1, 0, 0));
    }
}
