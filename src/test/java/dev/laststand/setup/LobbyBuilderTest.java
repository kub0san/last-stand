package dev.laststand.setup;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.map.Blueprint;
import dev.laststand.map.BuildQuality;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class LobbyBuilderTest {
    private final Blueprint bp = LobbyBuilder.blueprint(0, 64, 0);

    private Material at(int x, int y, int z) {
        return bp.materialAt(x, y, z);
    }

    private String props(int x, int y, int z) {
        var spec = bp.specAt(x, y, z);
        return spec == null ? null : spec.props();
    }

    @Test
    void spawnSitsOnALitOpenPlaza() {
        assertNotNull(at(0, 63, 0), "spawn must stand on solid ground");
        assertNull(at(0, 64, 0), "spawn cell must be clear");
        assertNull(at(0, 65, 0), "headroom above spawn must be clear");
        assertEquals(Material.STONE_BRICKS, at(6, 63, 0));           // plaza disc
        assertEquals(Material.POLISHED_ANDESITE, at(7, 63, 0));      // polished ring
        assertEquals(Material.CAMPFIRE, at(0, 64, -9));              // signal-fire brazier
    }

    @Test
    void perimeterWallGateAndTowersEncloseTheCompound() {
        // Two-thick perimeter wall.
        assertNotNull(at(32, 64, 0));
        assertNotNull(at(31, 64, 0));
        assertNotNull(at(-32, 70, 0));
        // Gate opening at the south wall with a half-raised portcullis.
        assertNull(at(0, 64, 32));
        assertNull(at(0, 66, 32));
        assertEquals(Material.IRON_BARS, at(0, 67, 32));
        assertNotNull(at(4, 64, 32));
        // Gatehouse above the opening.
        assertEquals(Material.SEA_LANTERN, at(3, 72, 34));
        assertNotNull(at(0, 74, 31)); // gatehouse roof deck
        // Corner watchtowers rise above the wall with pyramid roofs.
        for (int sx : new int[]{-1, 1}) {
            for (int sz : new int[]{-1, 1}) {
                assertNotNull(at(sx * 31, 73, sz * 33), "tower shaft missing at corner");
                assertEquals(Material.SPRUCE_PLANKS, at(sx * 31, 79, sz * 31), "tower roof cap missing");
            }
        }
        // Barbed wire on the wall top.
        assertEquals(Material.IRON_BARS, at(1, 71, 32));
        assertEquals(Material.STONE_BRICK_WALL, at(0, 71, 32));
    }

    @Test
    void commandPostHasDoorWindowsRoofAndRadioMast() {
        var lower = bp.specAt(0, 64, -18);
        assertNotNull(lower);
        assertEquals(Material.DARK_OAK_DOOR, lower.material());
        assertEquals("lower", lower.propertyMap().get("half"));
        var upper = bp.specAt(0, 65, -18);
        assertNotNull(upper);
        assertEquals("upper", upper.propertyMap().get("half"));
        // Barred ground-floor windows and glazed upper windows.
        assertEquals(Material.IRON_BARS, at(6, 65, -18));
        assertEquals(Material.GLASS, at(4, 69, -18));
        // Roof deck, parapet and radio mast.
        assertNotNull(at(0, 72, -24));
        assertEquals(Material.CHISELED_STONE_BRICKS, at(-12, 73, -30));
        assertEquals(Material.SEA_LANTERN, at(9, 83, -26));
        assertEquals(Material.LIGHTNING_ROD, at(9, 84, -26));
    }

    @Test
    void yardContainsEverySurvivorStation() {
        // Motor pool shed and armoured truck.
        assertEquals(Material.WAXED_WEATHERED_CUT_COPPER, at(-20, 69, 20));
        assertEquals(Material.IRON_BLOCK, at(-21, 66, 14)); // truck cargo roof
        // Supply yard generator.
        assertEquals(Material.BLAST_FURNACE, at(-20, 64, -27));
        // Medical tent roof with a red cross.
        assertEquals(Material.WHITE_WOOL, at(16, 69, -24));
        assertEquals(Material.RED_WOOL, at(20, 69, -21));
        // Water tower.
        assertEquals(Material.WAXED_WEATHERED_CUT_COPPER, at(28, 70, -27));
        // Barracks tent canopies and campfire mess.
        assertTrue(at(18, 67, 15) == Material.GREEN_WOOL || at(18, 67, 15) == Material.LIGHT_GRAY_WOOL);
        assertTrue(at(25, 67, 23) == Material.BROWN_WOOL || at(25, 67, 23) == Material.LIGHT_GRAY_WOOL);
        assertEquals(Material.CAMPFIRE, at(21, 63, 19));
        // Fallback jersey barriers in front of the command post.
        assertEquals(Material.SMOOTH_STONE, at(-8, 64, -14));
        assertEquals(Material.YELLOW_CONCRETE, at(-12, 64, -14));
    }

    @Test
    void outsideTheGateIsAWastelandKillZone() {
        assertNotNull(at(0, 63, 40));                 // scarred road
        assertEquals(Material.BLACK_CONCRETE, at(5, 64, 37)); // wrecked truck wheel
        assertEquals(Material.POLISHED_BLACKSTONE_WALL, at(-11, 64, 36)); // Czech hedgehog
        assertEquals(Material.IRON_BARS, at(5, 65, 44));      // barbed-wire fence rail
        assertEquals(Material.SPRUCE_FENCE, at(4, 64, 44));   // fence post
    }

    @Test
    void layoutFollowsTheSpawnOrigin() {
        Blueprint shifted = LobbyBuilder.blueprint(100, 70, -40);
        assertNotNull(shifted.materialAt(100, 69, -40));       // floor under the shifted spawn
        assertNotNull(shifted.materialAt(132, 70, -40));       // shifted perimeter wall
        assertNull(shifted.materialAt(0, 63, 0));              // nothing left at the origin
    }

    @Test
    void blueprintPassesQualityChecks() {
        BuildQuality.Report report = BuildQuality.inspect(bp, java.util.List.of(),
                java.util.List.of(new BlockPos(0, 64, 0)),
                java.util.List.of(new BlockPos(0, 64, 36), new BlockPos(0, 64, -15)), 0);
        assertTrue(report.clean(), "lobby quality issues:\n" + String.join("\n", report.issues()));
    }
}
