package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapRegionTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(0, -64, 0), new BlockPos(100, 100, 100));

    private static List<MapRegion> parseRegions(String regionsYaml) {
        String yaml = "schema: 1\nid: testmap\nregions:\n" + regionsYaml;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readRegions(cfg, "testmap", BOUNDS);
    }

    @Test
    void parsesRegionsWithTagsAndProperties() {
        List<MapRegion> regions = parseRegions("""
                - id: north_lane
                  min: [0, 0, 0]
                  max: [100, 100, 40]
                  tags: [lane, north]
                  properties: {zone: attack}
                - id: south_lane
                  bounds:
                    min: [0, 0, 60]
                    max: [100, 100, 100]
                  tags: [lane]
                """);
        assertEquals(2, regions.size());
        MapRegion lane = regions.get(0);
        assertEquals("north_lane", lane.id());
        assertEquals(Set.of("LANE", "NORTH"), lane.tags());
        assertEquals("attack", lane.properties().get("zone"));
        assertTrue(lane.contains(new BlockPos(50, 64, 20)));
        assertFalse(lane.contains(new BlockPos(50, 64, 80)));
        MapRegion south = regions.get(1);
        assertEquals("south_lane", south.id());
        assertTrue(south.contains(new BlockPos(50, 64, 80)));
    }

    @Test
    void absentRegionsIsEmpty() {
        assertTrue(parseRegions("").isEmpty());
    }

    @Test
    void rejectsDuplicateRegionIds() {
        assertThrows(IllegalArgumentException.class, () -> parseRegions("""
                - id: dup
                  min: [0, 0, 0]
                  max: [10, 10, 10]
                - id: dup
                  min: [20, 0, 0]
                  max: [30, 10, 10]
                """));
    }

    @Test
    void rejectsRegionOutsideBounds() {
        assertThrows(IllegalArgumentException.class, () -> parseRegions("""
                - id: outside
                  min: [0, 0, 0]
                  max: [200, 100, 100]
                """));
    }

    @Test
    void rejectsRegionWithoutBounds() {
        assertThrows(IllegalArgumentException.class, () -> parseRegions("""
                - id: nobounds
                """));
    }
}