package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import java.util.List;
import org.junit.jupiter.api.Test;

class MapObjectRegistryTest {
    private static MapObject obj(String id, String type, int x, int z) {
        return new MapObject(id, type, new BlockPos(x, 64, z), 1, java.util.Map.of());
    }

    @Test void lookupsByIdTypeAndPosition() {
        MapObject gen = obj("gen_a", "generator", 5, 5);
        MapObject door = obj("door_a", "door", -3, 8);
        MapObjectRegistry reg = new MapObjectRegistry(List.of(gen, door));
        assertEquals(2, reg.size());
        assertEquals(gen, reg.byId("gen_a"));
        assertNull(reg.byId("missing"));
        assertNull(reg.byId(null));
        assertEquals(List.of(gen), reg.byType("GENERATOR")); // case-insensitive
        assertEquals(List.of(door), reg.byType("door"));
        assertTrue(reg.byType("trap").isEmpty());
        assertTrue(reg.byType(null).isEmpty());
        assertEquals(gen, reg.at(new BlockPos(5, 64, 5)));
        assertNull(reg.at(new BlockPos(0, 64, 0)));
        assertNull(reg.at(null));
        assertFalse(reg.isEmpty());
    }

    @Test void emptyRegistryIsSafe() {
        MapObjectRegistry reg = new MapObjectRegistry(List.of());
        assertTrue(reg.isEmpty());
        assertEquals(0, reg.size());
        assertNull(reg.byId("anything"));
    }

    @Test void duplicateIdsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MapObjectRegistry(
                List.of(obj("dup", "door", 1, 1), obj("dup", "door", 2, 2))));
    }
}
