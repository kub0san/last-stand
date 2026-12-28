package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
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
    void addSpawnAppendsToMapFormAndPreservesSettings() {
        String edited = MapEditor.addSpawn(BASE, new BlockPos(4, 64, 8), 90f, -5f);
        var loaded = spawns(edited);
        assertEquals(2, loaded.spawns().size());
        assertEquals(new BlockPos(4, 64, 8), loaded.spawns().get(1).at());
        assertEquals(90f, loaded.spawns().get(1).yaw());
        assertEquals(-5f, loaded.spawns().get(1).pitch());
        assertEquals("spread", loaded.strategy().name().toLowerCase());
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
}
