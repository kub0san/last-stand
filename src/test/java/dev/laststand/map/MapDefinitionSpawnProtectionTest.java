package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MapDefinitionSpawnProtectionTest {
    @Test
    void padsCoverTheFullSurfaceSearchRangeBelowTheConfiguredBlocks() {
        Cuboid bounds = new Cuboid(new BlockPos(-10, 50, -10), new BlockPos(10, 100, 10));
        BlockPos player = new BlockPos(0, 100, 0);
        MapDefinition.SpawnSurface playerSurface = new MapDefinition.SpawnSurface(2, 6, 6);
        SpawnGroup group = new SpawnGroup("g", List.of(new BlockPos(0, 100, 5)), 4, 1, true,
                1, 99, Set.of(), Set.of(), 3, 4, 6, 4);

        List<Cuboid> pads = MapDefinition.spawnProtection(bounds, player, playerSurface, List.of(group));

        assertTrue(contains(pads, new BlockPos(0, 94, 5)), "group pad must cover its lowest resolvable surface");
        assertFalse(contains(pads, new BlockPos(0, 93, 5)), "group pad must not cover below the search range");
        assertTrue(contains(pads, new BlockPos(0, 94, 0)), "player pad must cover its lowest resolvable surface");
        assertFalse(contains(pads, new BlockPos(0, 93, 0)), "player pad must not cover below the search range");
        assertTrue(contains(pads, new BlockPos(0, 100, 5)), "pad must cover the configured spawn block");
        assertTrue(contains(pads, new BlockPos(0, 100, 0)), "pad must cover the configured player spawn");
    }

    @Test
    void spawnGroupRejectsNegativeSurfaceLimits() {
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0, 0, 0)),
                1, 1, true, 1, 99, Set.of(), Set.of(), 3, 4, -1, 4));
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0, 0, 0)),
                1, 1, true, 1, 99, Set.of(), Set.of(), 3, -4, 4, 4));
    }

    private static boolean contains(List<Cuboid> pads, BlockPos p) {
        return pads.stream().anyMatch(c -> c.contains(p));
    }
}