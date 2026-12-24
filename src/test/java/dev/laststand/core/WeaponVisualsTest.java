package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class WeaponVisualsTest {
    @Test
    void stagesClampAndNeverHideTheLastRound() {
        assertEquals(0, WeaponVisuals.stage(0, 4));
        assertEquals(1, WeaponVisuals.stage(1, 100));
        assertEquals(2, WeaponVisuals.stage(50, 100));
        assertEquals(4, WeaponVisuals.stage(9, 4));
        assertEquals(4, WeaponVisuals.stage(1, 0));
    }

    @Test
    void meterHasAFixedWidth() {
        assertEquals("##--", WeaponVisuals.meter(2, 4, 4, '#', '-'));
        assertEquals("----", WeaponVisuals.meter(-3, 4, 4, '#', '-'));
    }

    @Test
    void easeOutHitsBothEnds() {
        assertEquals(0.0, WeaponVisuals.easeOut(-1), 1e-9);
        assertEquals(0.875, WeaponVisuals.easeOut(0.5), 1e-9);
        assertEquals(1.0, WeaponVisuals.easeOut(2), 1e-9);
    }
}
