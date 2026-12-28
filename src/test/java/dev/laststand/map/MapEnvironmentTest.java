package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.SkyTime;
import java.io.StringReader;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapEnvironmentTest {
    private static MapEnvironment parse(String envYaml) {
        String yaml = "schema: 1\nid: testmap\n" + envYaml;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readEnvironment(cfg, "testmap");
    }

    @Test
    void absentEnvironmentYieldsDefaults() {
        MapEnvironment env = parse("");
        assertEquals(0, env.timeOffset());
        assertEquals(MapEnvironment.Weather.CLEAR, env.weather());
        assertFalse(env.hasTimeOffset());
        assertNull(env.fog());
        assertTrue(env.ambientSounds().isEmpty());
        assertEquals(MapEnvironment.DEFAULT_AMBIENT_RANGE, env.ambientRange());
    }

    @Test
    void parsesAllFields() {
        MapEnvironment env = parse("""
                environment:
                  time-offset: 3000
                  weather: rain
                  fog: eerie_mist
                  ambient-sounds: [ambient_wind, ambient_creak]
                  ambient-range: 48
                """);
        assertTrue(env.hasTimeOffset());
        assertEquals(3000, env.timeOffset());
        assertEquals(MapEnvironment.Weather.RAIN, env.weather());
        assertEquals("eerie_mist", env.fog());
        assertEquals(List.of("ambient_wind", "ambient_creak"), env.ambientSounds());
        assertEquals(48, env.ambientRange());
    }

    @Test
    void rejectsUnknownWeatherAndInvalidOffsets() {
        assertThrows(IllegalArgumentException.class, () -> parse("environment:\n  weather: snow\n"));
        assertThrows(IllegalArgumentException.class, () -> parse("environment:\n  time-offset: -1\n"));
        assertThrows(IllegalArgumentException.class, () -> parse("environment:\n  time-offset: 24000\n"));
        assertThrows(IllegalArgumentException.class, () -> parse("environment:\n  ambient-range: 0\n"));
    }

    @Test
    void timeOffsetWrapsIntoDayCycle() {
        assertEquals(1000, SkyTime.offset(SkyTime.DAY, 0));
        assertEquals(4000, SkyTime.offset(SkyTime.DAY, 3000));
        assertEquals(SkyTime.DAY, SkyTime.offset(SkyTime.DAY, 24000));
        assertEquals(0, SkyTime.offset(23000, 1000));
    }
}
