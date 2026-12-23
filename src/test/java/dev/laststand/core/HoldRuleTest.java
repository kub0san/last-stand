package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HoldRuleTest {
    @Test
    void holdingWithinGrace() {
        assertTrue(HoldRule.holding(100, 104, 5));
    }

    @Test
    void graceBoundaryIsInclusive() {
        assertTrue(HoldRule.holding(100, 105, 5));
    }

    @Test
    void releasedAfterGrace() {
        assertFalse(HoldRule.holding(100, 106, 5));
    }

    @Test
    void neverUsedIsNotHolding() {
        assertFalse(HoldRule.holding(0, 500, 5));
    }
}
