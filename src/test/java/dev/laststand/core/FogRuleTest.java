package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class FogRuleTest {
    @Test
    void appliesToStandingAndDownedPlayersAtNight() {
        assertTrue(FogRule.desired(true, true, false));
    }

    @Test
    void clearsFogForOutPlayersAtNight() {
        assertFalse(FogRule.desired(true, true, true));
    }

    @Test
    void nothingWithoutFogOrByDay() {
        assertFalse(FogRule.desired(false, true, false));
        assertFalse(FogRule.desired(true, false, false));
        assertFalse(FogRule.desired(false, true, true));
    }
}
