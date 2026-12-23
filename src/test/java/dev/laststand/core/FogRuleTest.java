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
}
