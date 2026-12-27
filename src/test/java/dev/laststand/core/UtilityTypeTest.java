package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UtilityTypeTest {
    @Test
    void shopIdsAndConfigKeysAreResolvable() {
        for (UtilityType type : UtilityType.values()) {
            assertEquals(type, UtilityType.byId(type.id()).orElseThrow());
            assertTrue(type.id().matches("[a-z_]+"), type.id());
        }
        assertEquals(3, UtilityType.values().length);
        assertTrue(UtilityType.byId("sentry").isEmpty());
        assertTrue(UtilityType.byId(null).isEmpty());
    }
}
