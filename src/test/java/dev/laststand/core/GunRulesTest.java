package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GunRulesTest {
    @Test
    void falloffDropsToTheFloorAndStopsAtRange() {
        assertEquals(9.0, GunRules.damageAt(9, 0, 30, 0.6), 1e-9);
        assertEquals(7.2, GunRules.damageAt(9, 15, 30, 0.6), 1e-9);
        assertEquals(5.4, GunRules.damageAt(9, 30, 30, 0.6), 1e-9);
        assertEquals(0, GunRules.damageAt(9, 30.01, 30, 0.6), 1e-9);
        assertEquals(0, GunRules.damageAt(9, 5, 0, 0.6), 1e-9);
    }

    @Test
    void bloomBuildsCapsAndResetsAfterQuiet() {
        double bloom = 0;
        for (int i = 0; i < 10; i++) bloom = GunRules.bloomAfterShot(bloom, 0.25, 3.5);
        assertEquals(2.5, bloom, 1e-9);
        assertEquals(3.5, GunRules.bloomAfterShot(3.4, 0.25, 3.5), 1e-9);
        assertEquals(6.0, GunRules.spread(2.5, 3.5), 1e-9);
        assertEquals(2.5, GunRules.bloomAt(2.5, 14, 15), 1e-9);
        assertEquals(0, GunRules.bloomAt(2.5, 15, 15), 1e-9);
    }

    @Test
    void timingAndAmmoNeverGoNegative() {
        assertTrue(GunRules.ready(10, 15, 5));
        assertFalse(GunRules.ready(10, 14, 5));
        assertEquals(0, GunRules.ammoAfterShot(0));
        assertEquals(2, GunRules.ammoAfterShot(3));
    }
}
