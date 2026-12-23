package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ShopRulesTest {
    @Test
    void moneyRefusesOnlyWhenShort() {
        assertNull(ShopRules.money(100, 100));
        assertNull(ShopRules.money(500, 100));
        assertEquals("Not enough money", ShopRules.money(99, 100));
    }

    @Test
    void armorFillsOnlyEmptySlots() {
        // worn: helmet, chestplate, leggings, boots
        assertArrayEquals(new boolean[]{true, true, true, true},
                ShopRules.armorToFill(new boolean[]{false, false, false, false}));
        assertArrayEquals(new boolean[]{true, false, true, true},
                ShopRules.armorToFill(new boolean[]{false, true, false, false}));
        assertArrayEquals(new boolean[]{false, false, false, false},
                ShopRules.armorToFill(new boolean[]{true, true, true, true}));
    }

    @Test
    void anyFindsAFilledSlot() {
        assertTrue(ShopRules.any(new boolean[]{false, true, false, false}));
        assertFalse(ShopRules.any(new boolean[]{false, false, false, false}));
    }
}
