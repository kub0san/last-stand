package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapEditorTest {
    private static final String BASE = """
            schema: 1
            id: testmap
            world:
              name: laststand_test
            bounds:
              min: [-50, 0, -50]
              max: [50, 128, 50]
            objectives:
              core:
                at: [0, 64, 0]
            player-spawns:
              strategy: spread
              surface: { headroom: 2, max-rise: 6, max-drop: 6 }
              locations:
                - at: [0, 64, 7]
                  yaw: 180
                  pitch: 0
            spawn-groups:
              - id: g1
                locations: [[0, 64, -40]]
                radius: 2
            build.materials:
              STONE: 1
            """;

    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50));

    private static YamlConfiguration yaml(String text) {
        return YamlConfiguration.loadConfiguration(new StringReader(text));
    }

    private static MapDefinition.LoadedSpawns spawns(String text) {
        return MapDefinition.readPlayerSpawns(yaml(text), "testmap",
                new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50)),
                new BlockPos(0, 64, 0));
    }

    @Test
    void setCoreRewritesCoreAt() {
        String edited = MapEditor.setCore(BASE, new BlockPos(5, 70, -3));
        assertEquals(List.of(5, 70, -3), yaml(edited).getIntegerList("objectives.core.at"));
    }

    @Test
    void setAmmoWritesLegacyAmmoBox() {
        String edited = MapEditor.setAmmo(BASE, new BlockPos(3, 64, 2), 180f);
        assertEquals(List.of(3, 64, 2), yaml(edited).getIntegerList("objectives.ammo-box.at"));
        assertEquals(180d, yaml(edited).getDouble("objectives.ammo-box.yaw"), 0.01);
    }

    @Test
    void setAmmoRefusesListFormObjectives() {
        String listForm = BASE.replace("""
                objectives:
                  core:
                    at: [0, 64, 0]
                """, """
                objectives:
                  - id: core
                    at: [0, 64, 0]
                """);
        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.setAmmo(listForm, new BlockPos(3, 64, 2), 0f));
    }

    @Test
    void addSpawnAppendsToMapFormAndPreservesSettings() {
        String edited = MapEditor.addSpawn(BASE, new BlockPos(4, 64, 8), 90f, -5f);
        var loaded = spawns(edited);
        assertEquals(2, loaded.spawns().size());
        assertEquals(new BlockPos(4, 64, 8), loaded.spawns().get(1).at());
        assertEquals(90f, loaded.spawns().get(1).yaw());
        assertEquals(-5f, loaded.spawns().get(1).pitch());
        assertEquals("spread", loaded.strategy().name().toLowerCase(Locale.ROOT));
    }

    @Test
    void addSpawnMigratesLegacySingleSpawn() {
        String legacy = BASE.replace("""
                player-spawns:
                  strategy: spread
                  surface: { headroom: 2, max-rise: 6, max-drop: 6 }
                  locations:
                    - at: [0, 64, 7]
                      yaw: 180
                      pitch: 0
                """, "player-spawn: [0, 64, 7]\n");
        String edited = MapEditor.addSpawn(legacy, new BlockPos(2, 64, 7), 0f, 0f);
        var loaded = spawns(edited);
        assertEquals(2, loaded.spawns().size());
        assertEquals(new BlockPos(0, 64, 7), loaded.spawns().get(0).at());
        assertNull(yaml(edited).get("player-spawn"));
    }

    @Test
    void removeSpawnRejectsLastAndOutOfRange() {
        assertThrows(IllegalArgumentException.class, () -> MapEditor.removeSpawn(BASE, 1));
        assertThrows(IllegalArgumentException.class, () -> MapEditor.removeSpawn(BASE, -1));
        assertThrows(IllegalArgumentException.class, () -> MapEditor.removeSpawn(BASE, 0));
        String two = MapEditor.addSpawn(BASE, new BlockPos(4, 64, 8), 90f, 0f);
        assertEquals(1, spawns(MapEditor.removeSpawn(two, 0)).spawns().size());
        assertEquals(new BlockPos(4, 64, 8), spawns(MapEditor.removeSpawn(two, 0)).spawns().get(0).at());
    }

    @Test
    void setCorePreservesListFormObjectives() {
        // #131: set-core must edit element 0 of a list, not replace the list with a legacy section.
        String listObjectives = """
                objectives:
                  - id: core
                    at: [0, 64, 0]
                  - id: generator
                    at: [5, 64, 5]
                    reach: 2.0
                """;
        String edited = MapEditor.setCore(listObjectives, new BlockPos(1, 70, 2));
        var objectives = MapDefinition.readObjectives(yaml(edited), "testmap", BOUNDS);
        assertEquals(2, objectives.size(), "the second objective must survive the edit");
        assertEquals(new BlockPos(1, 70, 2), objectives.get(0).at());
        assertEquals("generator", objectives.get(1).id());
        assertEquals(new BlockPos(5, 64, 5), objectives.get(1).at());
        assertEquals(2.0, objectives.get(1).reach());
    }

    @Test
    void addSpawnPreservesSectionAtSpawn() {
        // #131: player-spawns: { at: [...] } section form must be read, not dropped.
        String sectionAt = """
                player-spawns:
                  strategy: spread
                  at: [1, 64, 2]
                  yaw: 90
                """;
        String edited = MapEditor.addSpawn(sectionAt, new BlockPos(3, 64, 4), 0f, 0f);
        var loaded = MapDefinition.readPlayerSpawns(yaml(edited), "testmap", BOUNDS, new BlockPos(0, 64, 0));
        assertEquals(2, loaded.spawns().size(), "the section-at spawn must be preserved");
        assertEquals(new BlockPos(1, 64, 2), loaded.spawns().get(0).at());
        assertEquals(90f, loaded.spawns().get(0).yaw());
        assertEquals(new BlockPos(3, 64, 4), loaded.spawns().get(1).at());

        String removed = MapEditor.removeSpawn(edited, 0);
        var afterRemove = MapDefinition.readPlayerSpawns(yaml(removed), "testmap", BOUNDS, new BlockPos(0, 64, 0));
        assertEquals(1, afterRemove.spawns().size());
        assertEquals(new BlockPos(3, 64, 4), afterRemove.spawns().get(0).at());
    }

    @Test
    void addAndRemoveRegion() {
        MapRegion region = new MapRegion("lane_n", new Cuboid(new BlockPos(0, 60, 0), new BlockPos(10, 70, 20)),
                Set.of("LANE"), Map.of("zone", "north"));
        String withRegion = MapEditor.addRegion(BASE, region);
        List<MapRegion> parsed = MapDefinition.readRegions(yaml(withRegion), "testmap",
                new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50)));
        assertEquals(1, parsed.size());
        assertEquals(region, parsed.get(0));
        String removed = MapEditor.removeRegion(withRegion, "lane_n");
        assertTrue(MapDefinition.readRegions(yaml(removed), "testmap",
                new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50))).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> MapEditor.removeRegion(removed, "lane_n"));
    }

    @Test
    void addSpawnGroupAppendsAndPreservesSiblings() {
        // #52: edit add-spawn-group appends a group with explicit id/weight/radius at a position.
        String edited = MapEditor.addSpawnGroup(BASE, "g2", new BlockPos(6, 64, 20), 3, 5);
        var groups = MapDefinition.readSpawnGroups(yaml(edited), "testmap", BOUNDS);
        assertEquals(2, groups.size(), "the existing group must survive the edit");
        assertEquals("g1", groups.get(0).id());
        SpawnGroup added = groups.get(1);
        assertEquals("g2", added.id());
        assertEquals(List.of(new BlockPos(6, 64, 20)), added.locations());
        assertEquals(3, added.weight());
        assertEquals(5, added.radius());
    }

    @Test
    void addSpawnGroupMigratesLegacySpawnsList() {
        // Legacy spawns: [{at, radius}] must migrate into spawn-groups without losing entries.
        String legacy = BASE.replace("""
                spawn-groups:
                  - id: g1
                    locations: [[0, 64, -40]]
                    radius: 2
                """, """
                spawns:
                  - at: [0, 64, -40]
                    radius: 4
                """);
        String edited = MapEditor.addSpawnGroup(legacy, "g2", new BlockPos(6, 64, 20), 1, 4);
        assertNull(yaml(edited).get("spawns"), "the legacy list must not survive beside spawn-groups");
        var groups = MapDefinition.readSpawnGroups(yaml(edited), "testmap", BOUNDS);
        assertEquals(2, groups.size(), "the legacy group must migrate, not vanish");
        assertEquals("spawn_1", groups.get(0).id());
        assertEquals(List.of(new BlockPos(0, 64, -40)), groups.get(0).locations());
        assertEquals(4, groups.get(0).radius());
        assertEquals("g2", groups.get(1).id());
        assertEquals(List.of(new BlockPos(6, 64, 20)), groups.get(1).locations());
    }

    @Test
    void setBoundsWritesCanonicalCuboidAndKeepsOtherKeys() {
        Cuboid next = new Cuboid(new BlockPos(-20, 60, -20), new BlockPos(20, 100, 20));
        String edited = MapEditor.setBounds(BASE, next);

        Cuboid parsed = MapDefinition.readBounds(yaml(edited), "testmap");
        assertEquals(next.min(), parsed.min());
        assertEquals(next.max(), parsed.max());
        // Replacing bounds must not disturb the rest of the document.
        assertEquals(List.of(0, 64, 0), yaml(edited).getIntegerList("objectives.core.at"));
    }

    @Test
    void addNoBuildAppendsACuboid() {
        Cuboid box = new Cuboid(new BlockPos(1, 64, 1), new BlockPos(4, 70, 4));
        String edited = MapEditor.addNoBuild(BASE, box);

        List<Map<?, ?>> zones = yaml(edited).getMapList("no-build");
        assertEquals(1, zones.size());
        assertEquals(List.of(1, 64, 1), zones.get(0).get("min"));
        assertEquals(List.of(4, 70, 4), zones.get(0).get("max"));
    }

    // ---- paths ----

    private static final BlockPos WP_A = new BlockPos(0, 64, -10);
    private static final BlockPos WP_B = new BlockPos(0, 64, 10);
    private static final BlockPos WP_M = new BlockPos(2, 64, 0);

    @Test
    void upsertPathCreatesReloadablePathWithRadius() {
        String edited = MapEditor.upsertPath(BASE, "lane1", List.of(WP_A, WP_B), 2.5);
        List<MapPath> paths = MapDefinition.readPaths(yaml(edited), "testmap", BOUNDS);
        assertEquals(1, paths.size());
        MapPath path = paths.get(0);
        assertEquals("lane1", path.id());
        assertEquals(List.of(WP_A, WP_B), path.waypoints());
        assertEquals(2.5, path.advanceRadius(), 1e-9);
    }

    @Test
    void upsertNewPathWithoutRadiusLetsLoaderDefaultApply() {
        String edited = MapEditor.upsertPath(BASE, "lane1", List.of(WP_A, WP_B), null);
        assertNull(yaml(edited).getMapList("paths").get(0).get("advance-radius"));
        assertEquals(2.0, MapDefinition.readPaths(yaml(edited), "testmap", BOUNDS).get(0).advanceRadius());
    }

    @Test
    void upsertReplacesWaypointsAndKeepsRadiusAndUnknownKeys() {
        String withPath = """
                paths:
                  - id: lane-a
                    advance-radius: 3.5
                    label: North Lane
                    waypoints:
                      - [0, 64, -10]
                      - [0, 64, 10]
                """;
        String replaced = MapEditor.upsertPath(withPath, "LANE-A", List.of(WP_M, WP_B), null);

        YamlConfiguration cfg = yaml(replaced);
        assertEquals("North Lane", cfg.getMapList("paths").get(0).get("label"),
                "unknown path keys must survive");
        List<MapPath> paths = MapDefinition.readPaths(cfg, "testmap", BOUNDS);
        assertEquals(1, paths.size());
        assertEquals("lane-a", paths.get(0).id(), "replacement keeps the existing path id/casing");
        assertEquals(List.of(WP_M, WP_B), paths.get(0).waypoints());
        assertEquals(3.5, paths.get(0).advanceRadius(), "existing radius kept when no override supplied");

        String reRadius = MapEditor.upsertPath(replaced, "lane-a", List.of(WP_A), 1.25);
        assertEquals(1.25, MapDefinition.readPaths(yaml(reRadius), "testmap", BOUNDS)
                .get(0).advanceRadius());
    }

    @Test
    void upsertPathPreservesOtherPathsAndTopLevelKeys() {
        String two = MapEditor.upsertPath(BASE, "p1", List.of(WP_A, WP_B), null);
        two = MapEditor.upsertPath(two, "p2", List.of(WP_M, WP_B), 4.0);
        String replaced = MapEditor.upsertPath(two, "p1", List.of(WP_A), 9.0);

        List<MapPath> paths = MapDefinition.readPaths(yaml(replaced), "testmap", BOUNDS);
        assertEquals(2, paths.size());
        assertEquals(WP_A, paths.get(0).waypoints().get(0));
        assertEquals(9.0, paths.get(0).advanceRadius());
        assertEquals("p2", paths.get(1).id());
        assertEquals(List.of(WP_M, WP_B), paths.get(1).waypoints());
        assertEquals(4.0, paths.get(1).advanceRadius());
        assertEquals(List.of(0, 64, 0), yaml(replaced).getIntegerList("objectives.core.at"),
                "unrelated top-level keys must survive path edits");
    }

    @Test
    void upsertPathRejectsEmptyWaypointsAndBadRadius() {
        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.upsertPath(BASE, "empty", List.of(), null));
        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.upsertPath(BASE, "x", List.of(WP_A), 0.0));
        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.upsertPath(BASE, "  ", List.of(WP_A), null));
    }

    @Test
    void removePathDeletesMatchingIdCaseInsensitivelyAndErrorsWhenUnknown() {
        String two = MapEditor.upsertPath(BASE, "p1", List.of(WP_A, WP_B), null);
        two = MapEditor.upsertPath(two, "p2", List.of(WP_M, WP_B), null);

        String removed = MapEditor.removePath(two, "P1");
        List<MapPath> paths = MapDefinition.readPaths(yaml(removed), "testmap", BOUNDS);
        assertEquals(1, paths.size());
        assertEquals("p2", paths.get(0).id());

        String removeLast = MapEditor.removePath(removed, "p2");
        assertTrue(MapDefinition.readPaths(yaml(removeLast), "testmap", BOUNDS).isEmpty(),
                "an empty paths list is a valid no-paths document");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> MapEditor.removePath(removed, "p1"));
        assertTrue(e.getMessage().contains("unknown path 'p1'"), e.getMessage());
    }

    @Test
    void insertAndRemoveWaypointsKeepOrderAndGiveFriendlyRangeErrors() {
        String path = MapEditor.upsertPath(BASE, "lane", List.of(WP_A, WP_B), 2.0);

        String inserted = MapEditor.insertWaypoint(path, "lane", 1, WP_M);
        assertEquals(List.of(WP_A, WP_M, WP_B),
                MapDefinition.readPaths(yaml(inserted), "testmap", BOUNDS).get(0).waypoints());

        String appended = MapEditor.insertWaypoint(path, "lane", 2, WP_M);
        assertEquals(List.of(WP_A, WP_B, WP_M),
                MapDefinition.readPaths(yaml(appended), "testmap", BOUNDS).get(0).waypoints());

        String prepended = MapEditor.insertWaypoint(path, "LANE", 0, WP_M);
        assertEquals(List.of(WP_M, WP_A, WP_B),
                MapDefinition.readPaths(yaml(prepended), "testmap", BOUNDS).get(0).waypoints());

        IllegalArgumentException badInsert = assertThrows(IllegalArgumentException.class,
                () -> MapEditor.insertWaypoint(path, "lane", 3, WP_M));
        assertTrue(badInsert.getMessage().contains("0..2"), badInsert.getMessage());

        String removed = MapEditor.removeWaypoint(inserted, "lane", 1);
        assertEquals(List.of(WP_A, WP_B),
                MapDefinition.readPaths(yaml(removed), "testmap", BOUNDS).get(0).waypoints());

        IllegalArgumentException badRemove = assertThrows(IllegalArgumentException.class,
                () -> MapEditor.removeWaypoint(path, "lane", 5));
        assertTrue(badRemove.getMessage().contains("0..1"), badRemove.getMessage());

        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.insertWaypoint(path, "nope", 0, WP_M));
        assertThrows(IllegalArgumentException.class,
                () -> MapEditor.removeWaypoint(path, "nope", 0));
    }
}
