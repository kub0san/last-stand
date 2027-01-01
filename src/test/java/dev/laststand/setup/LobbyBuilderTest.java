package dev.laststand.setup;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class LobbyBuilderTest {
    private final Map<String, Material> blocks = new HashMap<>();

    private Material at(int x, int y, int z) { return blocks.get(x + "," + y + "," + z); }

    private void build(int sx, int sy, int sz) {
        LobbyBuilder.build(sx, sy, sz, (x, y, z, m) -> blocks.put(x + "," + y + "," + z, m));
    }

    @Test
    void buildsPlatformWallsPillarsAndLightsAroundSpawn() {
        build(0, 64, 0);
        assertEquals(Material.STONE_BRICKS, at(0, 63, 0));       // platform under the spawn
        assertEquals(Material.STONE_BRICKS, at(16, 63, -16));    // platform corner
        assertNull(at(17, 63, 0));                               // nothing beyond the platform
        assertEquals(Material.SEA_LANTERN, at(16, 64, 16));      // corner pillar
        assertEquals(Material.SEA_LANTERN, at(16, 69, 16));      // pillar top
        assertEquals(Material.SMOOTH_QUARTZ, at(0, 64, 16));     // perimeter wall
        assertEquals(Material.SMOOTH_QUARTZ, at(0, 67, 16));     // wall top
        assertNull(at(0, 68, 16));                               // open above the wall
        assertEquals(Material.SEA_LANTERN, at(8, 63, 8));        // lit floor accent
        assertEquals(Material.SEA_LANTERN, at(-8, 63, -8));
    }

    @Test
    void layoutFollowsTheSpawnOrigin() {
        build(100, 70, -40);
        assertEquals(Material.STONE_BRICKS, at(100, 69, -40));
        assertEquals(Material.SMOOTH_QUARTZ, at(116, 70, -40));
        assertNull(at(0, 63, 0));
    }
}
