package dev.laststand.model;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelRegistryTest {

    @Test
    void registersDefinitionsAndRejectsDuplicateIds() {
        var registry = new ModelRegistry();
        var id = new ModelId("laststand", "zombie");
        registry.register(new ModelDefinition(id, Set.of("idle", "walk")));

        assertTrue(registry.definition(id).isPresent());
        assertEquals(Set.of("idle", "walk"), registry.definition(id).orElseThrow().animations());
        assertEquals("laststand_zombie", registry.betterModelName(id).orElseThrow());
        assertThrows(IllegalArgumentException.class,
                () -> registry.register(new ModelDefinition(id, Set.of())));
    }

    @Test
    void rejectsDuplicateFlattenedBetterModelNames() {
        var registry = new ModelRegistry();
        registry.register(new ModelDefinition(new ModelId("a_b", "c"), Set.of()));
        assertThrows(IllegalArgumentException.class,
                () -> registry.register(new ModelDefinition(new ModelId("a", "b_c"), Set.of())));
    }
}