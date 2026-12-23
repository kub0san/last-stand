package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GrenadeRulesTest {
    @Test void cooldownBlocksUntilElapsed() {
        assertFalse(GrenadeRules.ready(100, 120, 30));
        assertTrue(GrenadeRules.ready(100, 130, 30));
        assertTrue(GrenadeRules.ready(100, 131, 30));
    }

    @Test void aShotNeedsAmmo() {
        assertEquals(3, GrenadeRules.ammoAfterShot(4));
        assertEquals(0, GrenadeRules.ammoAfterShot(0));
    }

    @Test void knockbackFallsOffWithDistance() {
        assertEquals(0.8, GrenadeRules.knockback(0.8, 0, 4), 1e-9);
        assertEquals(0.4, GrenadeRules.knockback(0.8, 2, 4), 1e-9);
        assertEquals(0.0, GrenadeRules.knockback(0.8, 4, 4), 1e-9);
    }
}
