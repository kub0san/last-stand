package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Authoring-error validation: bounds spans, malformed group entries, numeric coercion (#133/#139). */
class MapDefinitionValidationTest {

    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50));

    private static YamlConfiguration yaml(String text) {
        return YamlConfiguration.loadConfiguration(new StringReader(text));
    }

    @Test
    void acceptsNormalBoundsAndRejectsOversizedSpan() {
        Cuboid normal = new Cuboid(new BlockPos(-10, 60, -10), new BlockPos(10, 100, 10));
        assertDoesNotThrow(() -> MapDefinition.validateBoundsSpan(normal, "m"));

        Cuboid huge = new Cuboid(new BlockPos(-5, 95, -55), new BlockPos(5000, 115, 5000));
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.validateBoundsSpan(huge, "m"));
        assertTrue(ex.getMessage().contains("too large"));
    }

    @Test
    void malformedSpawnGroupEntryFailsWithIndex() {
        YamlConfiguration cfg = yaml("""
                spawn-groups:
                  - not-a-map
                """);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.readSpawnGroups(cfg, "m", BOUNDS));
        assertTrue(ex.getMessage().contains("spawn-groups[0]"), ex.getMessage());
        assertTrue(ex.getMessage().contains("must be a map"));
    }

    @Test
    void quotedNumericRadiusIsParsedNotSilentlyDefaulted() {
        YamlConfiguration cfg = yaml("""
                spawn-groups:
                  - id: g1
                    locations: [[0, 64, -5]]
                    radius: "3"
                """);
        var groups = MapDefinition.readSpawnGroups(cfg, "m", BOUNDS);
        assertEquals(3, groups.get(0).radius());
    }

    @Test
    void numCoercionHandlesStringsAndDefaults() {
        assertEquals(8, ((Number) MapDefinition.num("8", 4)).intValue());
        assertEquals(2.5, ((Number) MapDefinition.num("2.5", 1)).doubleValue(), 0.0001);
        assertEquals(4, ((Number) MapDefinition.num(true, 4)).intValue());
        assertEquals(4, ((Number) MapDefinition.num(null, 4)).intValue());
    }
}
