package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class WorldPolicyTest {
    @Test
    void leftoversOnlyApplyToTheirWorld() {
        assertTrue(WorldPolicy.leftoversBelongTo("laststand", "laststand"));
        assertFalse(WorldPolicy.leftoversBelongTo("laststand", "world"));
        assertTrue(WorldPolicy.leftoversBelongTo(null, "world")); // legacy state.yml
    }
}
