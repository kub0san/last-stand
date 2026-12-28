package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapBaseTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50));
    private static final BlockPos CORE = new BlockPos(0, 64, 0);

    private static MapBase parse(String baseYaml) {
        String yaml = "schema: 1\nid: testmap\n" + baseYaml;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readBase(cfg, "testmap", BOUNDS, CORE);
    }

    @Test
    void absentBaseSectionYieldsDefaults() {
        MapBase base = parse("");
        assertEquals(-1, base.health());
        assertFalse(base.hasHealthOverride());
        assertEquals(0, base.repairRadius());
        assertEquals(0, base.noBuildPad());
        assertNull(base.noBuildPadAround(CORE));
    }

    @Test
    void parsesHealthRepairRadiusAndNoBuildPad() {
        MapBase base = parse("""
                base:
                  health: 2000
                  repair-radius: 8
                  no-build-pad: 3
                """);
        assertTrue(base.hasHealthOverride());
        assertEquals(2000, base.health());
        assertEquals(8, base.repairRadius());
        assertEquals(3, base.noBuildPad());
        Cuboid pad = base.noBuildPadAround(CORE);
        assertNotNull(pad);
        assertTrue(pad.contains(new BlockPos(2, 64, 2)));
        assertTrue(pad.contains(new BlockPos(-3, 62, -3)));
        assertFalse(pad.contains(new BlockPos(4, 64, 4)));
    }

    @Test
    void negativeHealthOmittedAndZeroRejected() {
        assertEquals(-1, parse("base:\n  repair-radius: 2\n").health());
        assertThrows(IllegalArgumentException.class, () -> parse("base:\n  health: 0\n"));
        assertThrows(IllegalArgumentException.class, () -> parse("base:\n  health: -5\n"));
    }

    @Test
    void rejectsNegativeRepairRadiusOrPad() {
        assertThrows(IllegalArgumentException.class, () -> parse("base:\n  repair-radius: -1\n"));
        assertThrows(IllegalArgumentException.class, () -> parse("base:\n  no-build-pad: -2\n"));
    }

    @Test
    void rejectsPadExceedingMapBounds() {
        // Core at 0,0; a 60-block pad would stick out of the 100x100 bounds.
        assertThrows(IllegalArgumentException.class, () -> parse("base:\n  no-build-pad: 60\n"));
    }
}
