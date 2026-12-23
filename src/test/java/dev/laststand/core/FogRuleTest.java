package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FogRuleTest {
    @Test
    void fogAppliesAtNightExceptToOutPlayers() {
        assertEquals(FogRule.Action.APPLY, FogRule.eachSecond(true, true, false));
        assertEquals(FogRule.Action.CLEAR, FogRule.eachSecond(true, true, true));
    }

    @Test
    void nothingWithoutFogOrByDay() {
        assertEquals(FogRule.Action.NONE, FogRule.eachSecond(false, true, false));
        assertEquals(FogRule.Action.NONE, FogRule.eachSecond(true, false, false));
    }

    @Test
    void fogPulsesThreeSecondsOnTwoOff() {
        assertTrue(FogRule.visibleThisSecond(0));
        assertTrue(FogRule.visibleThisSecond(1));
        assertTrue(FogRule.visibleThisSecond(2));
        assertFalse(FogRule.visibleThisSecond(3));
        assertFalse(FogRule.visibleThisSecond(4));
        assertTrue(FogRule.visibleThisSecond(5));
    }
}
