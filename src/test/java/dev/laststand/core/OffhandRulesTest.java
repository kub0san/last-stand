package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class OffhandRulesTest {
    @Test
    void offhandRawSlotFollowsTheTopInventorySize() {
        assertTrue(OffhandRules.isOffhandRawSlot(45, 5));  // default player crafting view
        assertTrue(OffhandRules.isOffhandRawSlot(67, 27)); // chest
        assertTrue(OffhandRules.isOffhandRawSlot(49, 9));  // shop menu
    }

    @Test
    void topInventorySlotsAreNeverTheOffhand() {
        assertFalse(OffhandRules.isOffhandRawSlot(45, 46));
        assertFalse(OffhandRules.isOffhandRawSlot(40, 5));
        assertFalse(OffhandRules.isOffhandRawSlot(44, 5));
    }
}
