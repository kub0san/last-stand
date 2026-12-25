package dev.laststand.ammo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RefillTrackerTest {
    @Test
    void fullReserveTakesExactlyTheConfiguredTicks() {
        for (int reserve : new int[]{45, 28, 12, 300}) {
            RefillTracker tracker = new RefillTracker(reserve, 40);
            int elapsed = 0;
            int total = 0;

            while (total < reserve) {
                total += tracker.take(1, reserve - total);
                elapsed++;
                if (elapsed > 40) {
                    throw new AssertionError("reserve " + reserve + " took longer than 40 ticks");
                }
            }

            assertEquals(40, elapsed, "reserve " + reserve + " should fill in exactly 40 ticks");
            assertEquals(reserve, total);
        }
    }

    @Test
    void partialReserveFillsProportionally() {
        int reserve = 45;
        int refillTicks = 40;
        int missing = 10;
        int expectedTicks = (missing * refillTicks + reserve - 1) / reserve; // ceil

        RefillTracker tracker = new RefillTracker(reserve, refillTicks);
        int elapsed = 0;
        int total = 0;

        while (total < missing) {
            total += tracker.take(1, missing - total);
            elapsed++;
        }

        assertEquals(expectedTicks, elapsed);
        assertEquals(missing, total);
    }

    @Test
    void trackerDoesNotOverdeliverPastTheFullReserve() {
        RefillTracker tracker = new RefillTracker(10, 40);
        int total = 0;
        while (total < 10) {
            total += tracker.take(1, 10 - total);
        }

        assertEquals(0, tracker.take(1, 10), "a full refill must not deliver extra rounds");
    }

    @Test
    void twoTickStepsCompleteInTheExpectedIntervals() {
        RefillTracker tracker = new RefillTracker(45, 40);
        int calls = 0;
        int total = 0;

        while (total < 45) {
            total += tracker.take(2, 45 - total);
            calls++;
        }

        assertEquals(20, calls);
        assertEquals(45, total);
    }

    @Test
    void fullReserveHonoursNonStepAlignedDurations() {
        RefillTracker tracker = new RefillTracker(45, 41);
        int elapsed = 0;
        int total = 0;

        while (total < 45) {
            total += tracker.take(1, 45 - total);
            elapsed++;
        }

        assertEquals(41, elapsed);
        assertEquals(45, total);
    }
}
