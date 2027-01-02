package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MineSchematicTest {

    private static Blueprint blueprint() {
        Blueprint bp = new Blueprint();
        MineSchematic.build(bp);
        return bp;
    }

    private static YamlConfiguration yaml(String resource) throws Exception {
        try (InputStream in = MineSchematicTest.class.getResourceAsStream(resource)) {
            assertNotNull(in, "missing resource " + resource);
            return YamlConfiguration.loadConfiguration(
                    new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }

    private static BlockPos pos(Object raw) {
        List<?> l = (List<?>) raw;
        return new BlockPos(((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue(),
                ((Number) l.get(2)).intValue());
    }

    private static void assertWalkable(Blueprint bp, BlockPos at, String label) {
        assertNotNull(bp.materialAt(at.x(), at.y() - 1, at.z()),
                label + " " + at + " has no floor");
        assertTrue(bp.isSolid(at.x(), at.y() - 1, at.z()),
                label + " " + at + " floor is not solid: " + bp.materialAt(at.x(), at.y() - 1, at.z()));
        assertFalse(bp.isSolid(at.x(), at.y(), at.z()),
                label + " " + at + " feet blocked by " + bp.materialAt(at.x(), at.y(), at.z()));
        assertFalse(bp.isSolid(at.x(), at.y() + 1, at.z()),
                label + " " + at + " head blocked by " + bp.materialAt(at.x(), at.y() + 1, at.z()));
        assertFalse(bp.isSolid(at.x(), at.y() + 2, at.z()),
                label + " " + at + " upper head blocked by " + bp.materialAt(at.x(), at.y() + 2, at.z()));
    }

    @Test
    void bundledSchematicBuildsTheMineLayout() {
        Blueprint bp = blueprint();
        assertTrue(bp.blocks().size() > 20_000, "expected a detailed carved cavern, got " + bp.blocks().size());

        // Shop hall floor and facade
        assertEquals(Material.SMOOTH_STONE, bp.materialAt(0, 100, -50));
        assertEquals(Material.BLACK_CONCRETE, bp.materialAt(0, 107, -53));
        assertEquals(Material.RED_TERRACOTTA, bp.materialAt(-14, 103, -53));
        assertEquals(Material.YELLOW_STAINED_GLASS, bp.materialAt(-10, 104, -52));
        assertEquals(Material.YELLOW_STAINED_GLASS, bp.materialAt(10, 104, -52));
        assertTrue(bp.isEmpty(0, 102, -53), "shop doorway must be open");

        // Gigantic ceiling shaft open above the base hall
        for (int y = 120; y <= 143; y++) {
            assertTrue(bp.isEmpty(0, y, -47), "skylight shaft blocked at y=" + y);
        }

        // Elevated centre viaduct and mine rails
        assertEquals(Material.SPRUCE_PLANKS, bp.materialAt(2, 105, 1));
        assertEquals(Material.STONE_BRICKS, bp.materialAt(2, 105, 0));
        assertEquals(Material.RAIL, bp.materialAt(0, 106, 0));
        assertEquals(Material.RAIL, bp.materialAt(-16, 101, 0));
        assertEquals(Material.RAIL, bp.materialAt(16, 101, 0));
        assertTrue(bp.isEmpty(0, 107, 0), "headroom over centre viaduct");
        assertTrue(bp.isEmpty(-16, 105, 0), "headroom over west lane");
        assertTrue(bp.isEmpty(16, 105, 0), "headroom over east lane");
    }

    @Test
    void everySpawnObjectiveAndWaypointIsWalkable() throws Exception {
        Blueprint bp = blueprint();
        YamlConfiguration cfg = yaml("/maps/mine/map.yml");
        Cuboid bounds = new Cuboid(pos(((java.util.Map<?, ?>) cfg.getList("bounds").get(0)).get("min")),
                pos(((java.util.Map<?, ?>) cfg.getList("bounds").get(0)).get("max")));

        assertWalkable(bp, pos(cfg.get("objectives.core.at")), "core");
        assertWalkable(bp, pos(cfg.get("objectives.ammo-box.at")), "ammo-box");
        for (Object raw : (List<?>) cfg.getList("player-spawns.locations")) {
            assertWalkable(bp, pos(((java.util.Map<?, ?>) raw).get("at")), "player spawn");
        }
        for (Object raw : (List<?>) cfg.getList("spawn-groups")) {
            java.util.Map<?, ?> group = (java.util.Map<?, ?>) raw;
            for (Object loc : (List<?>) group.get("locations")) {
                assertWalkable(bp, pos(loc), "spawn group " + group.get("id"));
            }
        }
        for (MapPath path : MapDefinition.readPaths(cfg, "mine", bounds)) {
            assertTrue(bounds.contains(path.waypoints().get(0)), "path " + path.id() + " outside bounds");
            for (BlockPos wp : path.waypoints()) {
                assertWalkable(bp, wp, "path " + path.id());
            }
            for (int i = 1; i < path.waypoints().size(); i++) {
                assertTrue(Math.abs(path.waypoints().get(i).y() - path.waypoints().get(i - 1).y()) <= 1,
                        "path " + path.id() + " has a jump higher than one block");
            }
        }
    }

    @Test
    void bundledMapYamlMatchesTheMineStructure() throws Exception {
        YamlConfiguration cfg = yaml("/maps/mine/map.yml");
        assertEquals(1, cfg.getInt("schema"));
        assertEquals("mine", cfg.getString("id"));
        assertEquals("Mine", cfg.getString("display-name"));
        assertEquals("laststand_mine", cfg.getString("world.name"));
        assertEquals("mine", MapDefinition.readStructure(cfg, "mine"));
        assertEquals(new Cuboid(new BlockPos(-48, 96, -64), new BlockPos(47, 143, 63)),
                new Cuboid(pos(((java.util.Map<?, ?>) cfg.getList("bounds").get(0)).get("min")),
                        pos(((java.util.Map<?, ?>) cfg.getList("bounds").get(0)).get("max"))));
        assertEquals(7, ((List<?>) cfg.getList("spawn-groups")).size());
        assertEquals(7, ((List<?>) cfg.getList("paths")).size());
        assertEquals(116, cfg.getInt("build.max-height"));
        assertTrue(MapStructures.known("mine"));
        assertTrue(MapIds.BUNDLED.contains("mine"));
    }

    @Test
    void mineTemplateRendersUnderANewId() {
        String rendered = MapTemplates.render(MapTemplates.MINE, "deep-mine");
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(rendered));
        assertEquals("deep-mine", cfg.getString("id"));
        assertEquals("laststand_deep-mine", cfg.getString("world.name"));
        assertEquals("mine", cfg.getString("structure"));
        assertEquals("deep-mine", cfg.getString("display-name"));
    }

    @Test
    void buildClipsToDeclaredBounds() {
        Blueprint bp = new Blueprint();
        Cuboid tight = new Cuboid(new BlockPos(-4, 100, -54), new BlockPos(4, 108, -52));
        MineSchematic.build(bp, tight);
        assertFalse(bp.blocks().isEmpty(), "expected blocks inside the clip cuboid");
        for (BlockPos p : bp.blocks().keySet()) {
            assertTrue(tight.contains(p), "block outside clip bounds: " + p);
        }
        assertEquals(Material.BLACK_CONCRETE, bp.materialAt(0, 107, -53));
        assertNull(bp.materialAt(5, 107, -53), "block right of clip bounds must not be stamped");
        assertNull(bp.materialAt(0, 109, -53), "block above clip bounds must not be stamped");
    }

    @Test
    void blockStateParsingPreservesProperties() {
        BlockSpec spec = MineSchematic.parseState(
                "minecraft:spruce_stairs[facing=north,half=bottom,shape=straight,waterlogged=false]");
        assertEquals(Material.SPRUCE_STAIRS, spec.material());
        assertEquals("facing=north,half=bottom,shape=straight,waterlogged=false", spec.props());
        assertEquals(Material.WATER, MineSchematic.parseState("minecraft:water[level=0]").material());
    }
}
