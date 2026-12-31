package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MapIdsTest {
    @Test
    void normalizesAndValidates() {
        assertEquals("subway", MapIds.normalize(" Subway "));
        assertTrue(MapIds.isValid("tower-1"));
        assertFalse(MapIds.isValid("../bad"));
        assertFalse(MapIds.isValid("a b"));
        assertFalse(MapIds.isValid(null));
    }

    @Test
    void requireValidThrows() {
        assertThrows(IllegalArgumentException.class, () -> MapIds.requireValid("bad/name"));
    }

    @Test
    void worldNamesAllowTheLongDefaultLaststandPrefix() {
        // #138: a 32-char id yields a 42-char laststand_<id> world name that the old id cap rejected.
        String id32 = "a".repeat(32);
        assertEquals(32, id32.length());
        String world = "laststand_" + id32;
        assertEquals(42, world.length());
        assertTrue(MapIds.isValidWorldName(world));
        assertTrue(MapIds.isValidWorldName("laststand_testmap"));
        assertTrue(MapIds.isValidWorldName("LastStand_Test Map-1.0"));
        assertTrue(MapIds.isValidWorldName("a".repeat(64)));
    }

    @Test
    void worldNamesRejectTraversalSeparatorsAndOverlong() {
        assertFalse(MapIds.isValidWorldName(null));
        assertFalse(MapIds.isValidWorldName(""));
        assertFalse(MapIds.isValidWorldName("a".repeat(65)));
        assertFalse(MapIds.isValidWorldName("../escape"));
        assertFalse(MapIds.isValidWorldName("a/b"));
        assertFalse(MapIds.isValidWorldName("a\\b"));
        assertFalse(MapIds.isValidWorldName(".."));
    }
}
