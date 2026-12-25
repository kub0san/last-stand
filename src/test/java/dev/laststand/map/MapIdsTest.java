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
}
