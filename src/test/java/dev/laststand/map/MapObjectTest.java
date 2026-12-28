package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapObjectTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50));

    private static List<MapObject> parseObjects(String objectsYaml) {
        String yaml = "schema: 1\nid: testmap\n" + objectsYaml;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readObjects(cfg, "testmap", BOUNDS);
    }

    @Test
    void absentObjectsIsEmpty() {
        assertTrue(parseObjects("").isEmpty());
    }

    @Test
    void parsesIdTypeLocationAndSettings() {
        List<MapObject> objects = parseObjects("""
                objects:
                  - id: generator_main
                    type: generator
                    location: [25, 100, -15]
                    settings:
                      activation-cost: 500
                      powers: [underground_lights, security_door]
                  - id: side_door
                    type: door
                    location: [0, 100, 0]
                """);
        assertEquals(2, objects.size());
        MapObject gen = objects.get(0);
        assertEquals("generator_main", gen.id());
        assertEquals("generator", gen.type());
        assertEquals(new BlockPos(25, 100, -15), gen.at());
        assertEquals(500, gen.intSetting("activation-cost", -1));
        assertEquals(List.of("underground_lights", "security_door"), gen.listSetting("powers"));
        assertNull(gen.setting("missing"));
        MapObject door = objects.get(1);
        assertEquals(1, door.noBuildPad()); // default pad
        assertTrue(door.settings().isEmpty());
    }

    @Test
    void intSettingFallsBackOnGarbage() {
        List<MapObject> objects = parseObjects("""
                objects:
                  - id: g
                    type: generator
                    location: [0, 64, 0]
                    settings:
                      activation-cost: cheap
                """);
        assertEquals(42, objects.get(0).intSetting("activation-cost", 42));
    }

    @Test
    void rejectsDuplicateObjectIds() {
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: dup
                    type: generator
                    location: [0, 64, 0]
                  - id: dup
                    type: door
                    location: [1, 64, 0]
                """));
    }

    @Test
    void rejectsMissingIdTypeOrLocation() {
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - type: generator
                    location: [0, 64, 0]
                """));
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: g
                    location: [0, 64, 0]
                """));
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: g
                    type: generator
                """));
    }

    @Test
    void rejectsLocationOutsideBounds() {
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: far
                    type: generator
                    location: [500, 64, 0]
                """));
    }

    @Test
    void rejectsNegativeNoBuildPadAndBlankSettingsKey() {
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: g
                    type: generator
                    location: [0, 64, 0]
                    no-build-pad: -1
                """));
        assertThrows(IllegalArgumentException.class, () -> parseObjects("""
                objects:
                  - id: g
                    type: generator
                    location: [0, 64, 0]
                    settings:
                      "": value
                """));
    }
}
