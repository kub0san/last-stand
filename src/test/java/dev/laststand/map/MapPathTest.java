package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/** Schema coverage for {@code paths:}, spawn-group {@code path:} bindings and {@code structure:}. */
class MapPathTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(0, 90, 0), new BlockPos(20, 120, 40));

    private static YamlConfiguration yaml(String text) {
        return YamlConfiguration.loadConfiguration(new StringReader(text));
    }

    private static List<MapPath> readPaths(String text) {
        return MapDefinition.readPaths(yaml(text), "pathmap", BOUNDS);
    }

    private static List<SpawnGroup> readGroups(String text) {
        return MapDefinition.readSpawnGroups(yaml(text), "pathmap", BOUNDS);
    }

    @Test
    void parsesPathsAndBindsSpawnGroups() {
        String text = """
                paths:
                  - id: main
                    advance-radius: 2.5
                    waypoints:
                      - [10, 100, 30]
                      - [10, 100, 10]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                    radius: 2
                    path: main
                """;
        List<MapPath> paths = readPaths(text);
        assertEquals(1, paths.size());
        MapPath path = MapDefinition.findPath(paths, "MAIN");
        assertNotNull(path);
        assertEquals("main", path.id());
        assertEquals(2.5, path.advanceRadius());
        assertEquals(List.of(new BlockPos(10, 100, 30), new BlockPos(10, 100, 10)), path.waypoints());
        List<SpawnGroup> groups = readGroups(text);
        assertEquals("main", groups.get(0).path());
        assertDoesNotThrow(() -> MapDefinition.validatePathBindings(groups, paths, "pathmap"));
    }

    @Test
    void defaultsAdvanceRadiusWhenOmitted() {
        List<MapPath> paths = readPaths("""
                paths:
                  - id: main
                    waypoints:
                      - [10, 100, 30]
                """);
        assertEquals(2.0, paths.get(0).advanceRadius());
    }

    @Test
    void spawnGroupWithoutPathKeepsEmptyBinding() {
        List<SpawnGroup> groups = readGroups("""
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """);
        assertEquals("", groups.get(0).path());
        assertNull(MapDefinition.findPath(List.of(), "main"));
    }

    @Test
    void rejectsUnknownPathReference() {
        String text = """
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                    path: missing
                """;
        List<SpawnGroup> groups = readGroups(text);
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.validatePathBindings(groups, List.of(), "pathmap"));
        assertTrue(e.getMessage().contains("unknown path 'missing'"), e.getMessage());
    }

    @Test
    void rejectsDuplicatePathIds() {
        assertThrows(IllegalArgumentException.class, () -> readPaths("""
                paths:
                  - id: main
                    waypoints: [[10, 100, 30]]
                  - id: MAIN
                    waypoints: [[10, 100, 20]]
                """));
    }

    @Test
    void rejectsWaypointOutsideBounds() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> readPaths("""
                paths:
                  - id: main
                    waypoints: [[10, 100, 50]]
                """));
        assertTrue(e.getMessage().contains("outside bounds"), e.getMessage());
    }

    @Test
    void rejectsPathWithoutWaypoints() {
        assertThrows(IllegalArgumentException.class, () -> readPaths("""
                paths:
                  - id: main
                    waypoints: []
                """));
    }

    @Test
    void rejectsNonPositiveAdvanceRadius() {
        assertThrows(IllegalArgumentException.class, () -> readPaths("""
                paths:
                  - id: main
                    advance-radius: 0
                    waypoints: [[10, 100, 30]]
                """));
    }

    @Test
    void acceptsKnownStructureAndRejectsUnknown() {
        assertEquals("warehouse", MapDefinition.readStructure(yaml("structure: warehouse\n"), "pathmap"));
        assertEquals("warehouse", MapDefinition.readStructure(yaml("structure: Warehouse\n"), "pathmap"));
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MapDefinition.readStructure(yaml("structure: castle\n"), "pathmap"));
        assertTrue(e.getMessage().contains("unknown structure 'castle'"), e.getMessage());
    }

    @Test
    void absentStructureIsNull() {
        assertNull(MapDefinition.readStructure(yaml("id: pathmap\n"), "pathmap"));
    }
}
