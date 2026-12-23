package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorldPolicyTest {
    @Test
    void usesExisting() {
        assertEquals(WorldPolicy.Decision.USE_EXISTING, WorldPolicy.decide("world", true));
        assertEquals(WorldPolicy.Decision.USE_EXISTING, WorldPolicy.decide("auto", true));
    }

    @Test
    void createsOnlyForAuto() {
        assertEquals(WorldPolicy.Decision.CREATE, WorldPolicy.decide("auto", false));
    }

    @Test
    void failsForMissingNamedWorld() {
        assertEquals(WorldPolicy.Decision.FAIL, WorldPolicy.decide("world", false));
    }

    @Test
    void autoNamesTheOwnedWorld() {
        assertEquals("laststand", WorldPolicy.worldName("auto"));
        assertEquals("laststand", WorldPolicy.worldName("AUTO"));
        assertEquals("world", WorldPolicy.worldName("world"));
    }

    @Test
    void ownsOnlyAutoAndNeverTheMainWorld() {
        assertTrue(WorldPolicy.owned("auto", false));
        assertFalse(WorldPolicy.owned("auto", true));
        assertFalse(WorldPolicy.owned("world", false));
    }

    @Test
    void leftoversOnlyApplyToTheirWorld() {
        assertTrue(WorldPolicy.leftoversBelongTo("laststand", "laststand"));
        assertFalse(WorldPolicy.leftoversBelongTo("laststand", "world"));
        assertTrue(WorldPolicy.leftoversBelongTo(null, "world")); // legacy state.yml
    }
}
