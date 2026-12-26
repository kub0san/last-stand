package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ShopAvailabilityTest {

    @Test
    void grenadeLauncherMapsToGrenadeEnabled() {
        assertTrue(Game.isShopItemAvailableById("grenade_launcher", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("grenade_launcher", true, true, false, true, true, true));
    }

    @Test
    void m203MapsToM203Enabled() {
        assertTrue(Game.isShopItemAvailableById("m203", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("m203", true, true, true, false, true, true));
    }

    @Test
    void flamethrowerMapsToFlameEnabled() {
        assertTrue(Game.isShopItemAvailableById("flamethrower", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("flamethrower", true, true, true, true, false, true));
    }

    @Test
    void buildToolMapsToBuildPiecesEnabled() {
        assertTrue(Game.isShopItemAvailableById("build_tool", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("build_tool", true, true, true, true, true, false));
    }

    @Test
    void m1911MapsToM1911Enabled() {
        assertTrue(Game.isShopItemAvailableById("m1911", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("m1911", false, true, true, true, true, true));
    }

    @Test
    void skorpionMapsToSkorpionEnabled() {
        assertTrue(Game.isShopItemAvailableById("skorpion", true, true, true, true, true, true));
        assertFalse(Game.isShopItemAvailableById("skorpion", true, false, true, true, true, true));
    }

    @Test
    void unknownItemIsAlwaysAvailable() {
        assertTrue(Game.isShopItemAvailableById("arrows", false, false, false, false, false, false));
    }
}
