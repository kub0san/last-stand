package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.File;
import java.io.StringReader;
import java.nio.file.Files;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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

    @Test
    void duplicateRegionIdsAreRejectedCaseInsensitively() {
        YamlConfiguration cfg = yaml("""
                regions:
                  - id: Lane
                    bounds: { min: [0, 0, 0], max: [10, 10, 10] }
                  - id: lane
                    bounds: { min: [1, 1, 1], max: [5, 5, 5] }
                """);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.readRegions(cfg, "m", BOUNDS));
        assertTrue(ex.getMessage().contains("duplicate region id"), ex.getMessage());
    }

    @TempDir File dir;

    private MapDefinition load(String text) throws Exception {
        File file = new File(dir, "map.yml");
        Files.writeString(file.toPath(), "id: m\n" + text);
        return MapDefinition.load(file);
    }

    @Test
    void invalidYamlReportsTheParseErrorNotMissingBounds() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> load("bounds: [unclosed\n"));
        assertTrue(ex.getMessage().contains("Invalid YAML"), ex.getMessage());
        assertFalse(ex.getMessage().contains("bounds are required"), ex.getMessage());
    }

    @Test
    void malformedNoBuildEntryFailsWithIndex() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> load("""
                bounds: { min: [-10, 0, -10], max: [10, 100, 10] }
                objectives:
                  - id: core
                    at: [0, 64, 0]
                    reach: 1.8
                spawn-groups:
                  - id: g
                    locations: [[0, 64, -5]]
                no-build:
                  - [1, 2, 3]
                """));
        assertTrue(ex.getMessage().contains("no-build[0]"), ex.getMessage());
    }

    @Test
    void buildMaxHeightCannotExceedMapBounds() {
        assertThrows(IllegalArgumentException.class, () -> load("""
                bounds: { min: [-10, 0, -10], max: [10, 100, 10] }
                objectives:
                  - id: core
                    at: [0, 64, 0]
                    reach: 1.8
                spawn-groups:
                  - id: g
                    locations: [[0, 64, -5]]
                build:
                  max-height: 120
                """));
    }

    @Test
    void objectNoBuildPadCannotExceedMapBounds() {
        // Test bounds are x/z -50..50: an object at x=49 with pad 2 reaches x=51 > 50 (#48).
        MapObject edgeGen = new MapObject("edge_gen", "generator",
                new BlockPos(49, 64, 49), 2, java.util.Map.of());
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.requireObjectPadInBounds(BOUNDS, edgeGen, "m"));
        assertTrue(ex.getMessage().contains("no-build-pad"), ex.getMessage());
        assertTrue(ex.getMessage().contains("edge_gen"), ex.getMessage());
        // Pad of 1 from x=49 stays inside: no throw.
        MapObject edgeGen1 = new MapObject("edge_gen", "generator",
                new BlockPos(49, 64, 49), 1, java.util.Map.of());
        assertDoesNotThrow(() -> MapDefinition.requireObjectPadInBounds(BOUNDS, edgeGen1, "m"));
        // Zero pad opts out entirely.
        MapObject noPad = new MapObject("no_pad", "door", new BlockPos(50, 64, 50), 0, java.util.Map.of());
        assertDoesNotThrow(() -> MapDefinition.requireObjectPadInBounds(BOUNDS, noPad, "m"));
    }

    @Test
    void objectNoBuildPadLandsInNoBuild() {
        // The pad cuboid covers the object position plus the pad ring (#48).
        MapObject obj = new MapObject("gen", "generator", new BlockPos(0, 64, 0), 1, java.util.Map.of());
        var pad = MapDefinition.objectPadCuboid(obj);
        assertTrue(pad.contains(new BlockPos(1, 64, 0)), "pad must extend one block east");
        assertTrue(pad.contains(new BlockPos(-1, 64, 0)), "pad must extend one block west");
        assertTrue(pad.contains(new BlockPos(0, 66, 0)), "pad must cover two blocks up");
    }
}
