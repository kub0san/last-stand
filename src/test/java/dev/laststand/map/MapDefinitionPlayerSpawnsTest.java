package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.PlayerSpawnStrategy;
import java.io.IOException;
import java.io.StringReader;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapDefinitionPlayerSpawnsTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-5, 95, -55), new BlockPos(5, 115, 25));
    private static final BlockPos CORE = new BlockPos(0, 100, 10);

    private static MapDefinition.LoadedSpawns parse(String spawns) throws IOException {
        String yaml = """
                schema: 1
                id: testmap
                %s
                """.formatted(spawns);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readPlayerSpawns(cfg, "testmap", BOUNDS, CORE);
    }

    @Test
    void mapFormReadsStrategySurfaceAndEveryLocationWithYawAndPitch() throws IOException {
        MapDefinition.LoadedSpawns loaded = parse("""
                player-spawns:
                  strategy: random
                  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
                  locations:
                    - at: [0, 100, 7]
                      yaw: 180
                      pitch: 10
                    - at: [3, 100, 7]
                      yaw: 90
                      pitch: -5
                """);
        assertEquals(PlayerSpawnStrategy.RANDOM, loaded.strategy());
        assertEquals(2, loaded.spawns().size());
        assertEquals(new BlockPos(0, 100, 7), loaded.spawns().get(0).at());
        assertEquals(180f, loaded.spawns().get(0).yaw());
        assertEquals(10f, loaded.spawns().get(0).pitch());
        assertEquals(new BlockPos(3, 100, 7), loaded.spawns().get(1).at());
        assertEquals(90f, loaded.spawns().get(1).yaw());
        assertEquals(-5f, loaded.spawns().get(1).pitch());
        assertEquals(new MapDefinition.SpawnSurface(2, 4, 6), loaded.surface());
    }

    @Test
    void mapFormDefaultsToSpreadAndDefaultSurface() throws IOException {
        MapDefinition.LoadedSpawns loaded = parse("""
                player-spawns:
                  locations:
                    - at: [0, 100, 7]
                    - at: [2, 100, 7]
                """);
        assertEquals(PlayerSpawnStrategy.SPREAD, loaded.strategy());
        assertEquals(2, loaded.spawns().size());
        assertEquals(new MapDefinition.SpawnSurface(2, 6, 6), loaded.surface());
        assertEquals(0f, loaded.spawns().get(0).pitch());
    }

    @Test
    void legacyListFormStillReadsEveryEntryAndFirstSurface() throws IOException {
        MapDefinition.LoadedSpawns loaded = parse("""
                player-spawns:
                  - at: [0, 100, 7]
                    yaw: 180
                    surface: { headroom: 2, max-rise: 4, max-drop: 6 }
                  - at: [4, 100, 7]
                    yaw: 0
                """);
        assertEquals(PlayerSpawnStrategy.SPREAD, loaded.strategy());
        assertEquals(2, loaded.spawns().size());
        assertEquals(new BlockPos(4, 100, 7), loaded.spawns().get(1).at());
        assertEquals(new MapDefinition.SpawnSurface(2, 4, 6), loaded.surface());
    }

    @Test
    void legacySinglePlayerSpawnAndDefaultStillWork() throws IOException {
        MapDefinition.LoadedSpawns legacy = parse("player-spawn: [1, 100, 6]");
        assertEquals(1, legacy.spawns().size());
        assertEquals(new BlockPos(1, 100, 6), legacy.spawns().get(0).at());

        MapDefinition.LoadedSpawns fallback = parse("");
        assertEquals(1, fallback.spawns().size());
        assertEquals(new BlockPos(0, 100, 18), fallback.spawns().get(0).at());
    }

    @Test
    void rejectsOutOfBoundsSpawnInvalidStrategyAndBadPitch() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                player-spawns:
                  locations:
                    - at: [0, 100, 7]
                    - at: [50, 100, 7]
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                player-spawns:
                  strategy: clustered
                  locations:
                    - at: [0, 100, 7]
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                player-spawns:
                  locations:
                    - at: [0, 100, 7]
                      pitch: 120
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                player-spawns:
                  strategy: spread
                """));
    }

    @Test
    void noBuildPadsCoverEveryPlayerSpawn() throws IOException {
        MapDefinition.LoadedSpawns loaded = parse("""
                player-spawns:
                  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
                  locations:
                    - at: [0, 100, 7]
                    - at: [4, 100, 7]
                """);
        List<Cuboid> pads = MapDefinition.spawnProtection(BOUNDS, loaded.spawns(), loaded.surface(), List.of());
        assertTrue(pads.stream().anyMatch(c -> c.contains(new BlockPos(0, 94, 7))));
        assertTrue(pads.stream().anyMatch(c -> c.contains(new BlockPos(4, 94, 7))));
        assertTrue(pads.stream().anyMatch(c -> c.contains(new BlockPos(4, 100, 7))));
    }
}
