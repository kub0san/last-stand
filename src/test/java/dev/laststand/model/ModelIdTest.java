package dev.laststand.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ModelIdTest {

    @Test
    void normalizesAndFlattens() {
        ModelId id = new ModelId("LastStand", "Zombie");
        assertEquals(new ModelId("laststand", "zombie"), id);
        assertEquals("laststand_zombie", id.betterModelName());
        assertEquals("laststand:zombie", id.toString());
    }

    @Test
    void rejectsBlankAndNonPackCompliantParts() {
        assertThrows(IllegalArgumentException.class, () -> new ModelId("", "zombie"));
        assertThrows(IllegalArgumentException.class, () -> new ModelId("laststand", ""));
        assertThrows(IllegalArgumentException.class, () -> new ModelId("laststand", "bad:id"));
        assertThrows(IllegalArgumentException.class, () -> new ModelId("bad namespace", "zombie"));
    }
}