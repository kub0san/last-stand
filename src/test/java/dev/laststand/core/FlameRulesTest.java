package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FlameRulesTest {
    @Test
    void perIntervalValues() {
        assertEquals(3.0, FlameRules.damagePerInterval(12.0, 5), 1e-9); // 12 dps, 5 ticks
        assertEquals(1.5, FlameRules.damagePerInterval(6.0, 5), 1e-9);
        assertEquals(95, FlameRules.fuelSpent(100, 20.0, 5));          // 20/s for 5 ticks
        assertEquals(0, FlameRules.fuelSpent(2, 20.0, 5));             // never below zero
    }

    @Test
    void refuelIsClampedToCapacity() {
        assertEquals(100, FlameRules.refuel(40, 100, 100));
        assertEquals(70, FlameRules.refuel(40, 30, 100));
    }

    @Test
    void coneWidensWithDistance() {
        assertTrue(FlameRules.coneHit(3, 1.0, 7, 0.65));   // 0.65 * 3 = 1.95 allowed
        assertFalse(FlameRules.coneHit(3, 2.5, 7, 0.65));
        assertFalse(FlameRules.coneHit(8, 0.1, 7, 0.65));   // beyond range
        assertFalse(FlameRules.coneHit(-1, 0.1, 7, 0.65));  // behind the player
    }

    @Test
    void burnsRefreshInsteadOfStacking() {
        assertEquals(140, FlameRules.burnExpiry(100, 40));
        assertEquals(190, FlameRules.burnExpiry(150, 40)); // a refresh, never additive
    }

    @Test
    void burnTicksOnItsInterval() {
        assertTrue(FlameRules.burnTickDue(105, 105));
        assertFalse(FlameRules.burnTickDue(105, 104));
    }
}
