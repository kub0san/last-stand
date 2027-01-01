package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ShopAvailabilityTest {

    @Test
    void grenadeLauncherMapsToGrenadeEnabled() {
        assertTrue(ShopService.availableById("grenade_launcher", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("grenade_launcher", true, true, false, true, true, true));
    }

    @Test
    void m203MapsToM203Enabled() {
        assertTrue(ShopService.availableById("m203", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("m203", true, true, true, false, true, true));
    }

    @Test
    void flamethrowerMapsToFlameEnabled() {
        assertTrue(ShopService.availableById("flamethrower", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("flamethrower", true, true, true, true, false, true));
    }

    @Test
    void buildToolMapsToBuildPiecesEnabled() {
        assertTrue(ShopService.availableById("build_tool", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("build_tool", true, true, true, true, true, false));
    }

    @Test
    void m1911MapsToM1911Enabled() {
        assertTrue(ShopService.availableById("m1911", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("m1911", false, true, true, true, true, true));
    }

    @Test
    void skorpionMapsToSkorpionEnabled() {
        assertTrue(ShopService.availableById("skorpion", true, true, true, true, true, true));
        assertFalse(ShopService.availableById("skorpion", true, false, true, true, true, true));
    }

    @Test
    void unknownItemIsAlwaysAvailable() {
        assertTrue(ShopService.availableById("arrows", false, false, false, false, false, false));
    }
}
