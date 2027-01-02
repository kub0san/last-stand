package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class WarehouseGeneratorTest {
    /** Fixture cross-checked against the bundled map.yml (MapDefinition.load needs a live server registry). */
    private static MapDefinition bundled() throws Exception {
        try (InputStream in = WarehouseGeneratorTest.class.getResourceAsStream("/maps/warehouse/map.yml")) {
            assertNotNull(in, "bundled warehouse map.yml is missing from resources");
            YamlConfiguration cfg = YamlConfiguration.loadConfiguration(
                    new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
            MapDefinition fixture = WarehouseFixture.def();
            assertEquals("warehouse", cfg.getString("id"));
            assertEquals(fixture.structure(), MapDefinition.readStructure(cfg, "warehouse"));
            Map<?, ?> boundsMap = (Map<?, ?>) cfg.getList("bounds").get(0);
            Cuboid bounds = new Cuboid(pos(boundsMap.get("min")), pos(boundsMap.get("max")));
            assertEquals(fixture.bounds(), bounds);
            assertEquals(fixture.core(), pos(cfg.get("objectives.core.at")));
            assertEquals(fixture.ammoBox(), pos(cfg.get("objectives.ammo-box.at")));
            assertEquals(fixture.paths(), MapDefinition.readPaths(cfg, "warehouse", bounds));
            assertEquals(fixture.spawnGroups(), MapDefinition.readSpawnGroups(cfg, "warehouse", bounds));
            assertEquals(6, ((List<?>) cfg.getList("player-spawns.locations")).size());
            assertEquals(6, cfg.getInt("base.no-build-pad"));
            assertEquals(112, cfg.getInt("build.max-height"));
            return fixture;
        }
    }

    private static BlockPos pos(Object raw) {
        List<?> l = (List<?>) raw;
        return new BlockPos(((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue(),
                ((Number) l.get(2)).intValue());
    }

    private static Blueprint build(MapDefinition def) {
        return MapStarter.blueprint(def);
    }

    private static BlockSpec spec(Blueprint bp, int x, int y, int z) {
        return bp.specAt(x, y, z);
    }

    private static Material at(Blueprint bp, int x, int y, int z) {
        return bp.materialAt(x, y, z);
    }

    private static MapDefinition genericDef() {
        return WarehouseFixture.genericDef();
    }

    @Test
    void bundledYamlDeclaresTheRedesignedWarehouse() throws Exception {
        MapDefinition def = bundled();
        assertEquals("warehouse", def.id());
        assertEquals("warehouse", def.structure());
        assertEquals(new Cuboid(new BlockPos(-42, 96, -66), new BlockPos(42, 129, 66)), def.bounds());
        assertEquals(new BlockPos(0, 102, -58), def.core());
        assertEquals(new BlockPos(3, 102, -57), def.ammoBox());
        assertEquals(6, def.playerSpawns().size());
        assertEquals(6, def.base().noBuildPad());
        assertEquals(112, def.maxHeight());

        // Three approach lanes, each bound to its own spawn group.
        assertEquals(3, def.paths().size());
        assertEquals(3, def.spawnGroups().size());
        assertEquals(List.of("gate", "west-dock", "east-dock"),
                def.spawnGroups().stream().map(SpawnGroup::id).toList());
        for (SpawnGroup g : def.spawnGroups()) {
            assertNotNull(def.path(g.path()), "spawn group " + g.id() + " must bind a declared path");
        }
        assertEquals("south", def.spawnGroups().get(0).path());
        assertEquals("west", def.spawnGroups().get(1).path());
        assertEquals("east", def.spawnGroups().get(2).path());

        // All three lanes converge at (0, 100, -20) and share the same main corridor to the base.
        List<BlockPos> south = def.path("south").waypoints();
        List<BlockPos> west = def.path("west").waypoints();
        List<BlockPos> east = def.path("east").waypoints();
        int merge = south.indexOf(new BlockPos(0, 100, -20));
        assertTrue(merge > 0, "south path must pass the merge point");
        List<BlockPos> shared = south.subList(merge, south.size());
        assertTrue(shared.size() >= 6, "shared main corridor should span merge -> kill zone -> stairs -> platform");
        assertTrue(west.subList(west.indexOf(new BlockPos(0, 100, -20)), west.size()).equals(shared),
                "west lane must merge into the same main corridor");
        assertTrue(east.subList(east.indexOf(new BlockPos(0, 100, -20)), east.size()).equals(shared),
                "east lane must merge into the same main corridor");
        assertEquals(new BlockPos(0, 102, -56), shared.get(shared.size() - 1));
    }

    @Test
    void floorIsLaidAcrossTheBounds() throws Exception {
        Blueprint bp = build(bundled());
        assertNotNull(at(bp, 0, 99, 0));
        assertNotNull(at(bp, -42, 99, -66));
        assertNotNull(at(bp, 42, 99, 66));
    }

    @Test
    void wallsAndPitchedRoofEncloseTheHall() throws Exception {
        Blueprint bp = build(bundled());
        assertNotNull(at(bp, -41, 100, 0));          // west wall plinth
        assertNotNull(at(bp, 41, 115, 0));           // east wall top
        assertNotNull(at(bp, 0, 126, 0));            // ridge of the pitched roof
        assertNotNull(at(bp, 41, 116, 0));           // eave line
        assertNull(at(bp, 0, 110, 0));               // interior is air
        assertNull(at(bp, 3, 121, 0));               // open space under the ridge beside the king post
        // Trusses every 12 blocks carry tie beams at wall-top height and a king post under the ridge.
        assertEquals(Material.SPRUCE_PLANKS, at(bp, 10, 115, 0));
        assertEquals(Material.SPRUCE_LOG, at(bp, 0, 121, 0));
    }

    @Test
    void threeEntrancesOpenInTheHallWalls() throws Exception {
        Blueprint bp = build(bundled());
        // South gate.
        assertNull(at(bp, 0, 100, 65));
        assertNull(at(bp, 2, 103, 65));
        assertEquals(Material.IRON_BARS, at(bp, 0, 104, 65)); // half-lowered shutter
        assertNotNull(at(bp, 4, 100, 65));                    // iron jamb beside the gate
        // West loading dock.
        assertNull(at(bp, -41, 100, 31));
        assertNull(at(bp, -41, 103, 29));
        assertNotNull(at(bp, -41, 100, 27));                  // wall beside the breach
        // East service dock.
        assertNull(at(bp, 41, 100, 11));
        assertNull(at(bp, 41, 103, 13));
        assertNotNull(at(bp, 41, 100, 15));
    }

    @Test
    void racksStandOnBothSidesOfTheCentralAisle() throws Exception {
        Blueprint bp = build(bundled());
        long westRack = countRackBlocks(bp, -9, -6, -16, 26);
        long eastRack = countRackBlocks(bp, 6, 9, 16, 62);
        assertTrue(westRack > 40, "west rack strip should be stocked, found " + westRack);
        assertTrue(eastRack > 40, "east rack strip should be stocked, found " + eastRack);
        for (int z = 60; z >= -40; z -= 4) {
            assertNull(at(bp, 0, 100, z), "central lane blocked at z=" + z);
            assertNull(at(bp, 0, 101, z), "central lane headroom blocked at z=" + z);
        }
    }

    private static long countRackBlocks(Blueprint bp, int x0, int x1, int z0, int z1) {
        long n = 0;
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                for (int y = 100; y <= 104; y++) {
                    Material m = at(bp, x, y, z);
                    if (m == Material.ANDESITE_WALL || m == Material.SPRUCE_TRAPDOOR
                            || m == Material.BARREL || m == Material.NOTE_BLOCK) n++;
                }
            }
        }
        return n;
    }

    @Test
    void basePlatformStairsAndFiringLine() throws Exception {
        Blueprint bp = build(bundled());
        assertNotNull(at(bp, 0, 100, -55));          // platform body
        assertNotNull(at(bp, 0, 101, -55));          // platform top surface
        assertEquals(Material.GLOWSTONE, at(bp, 0, 102, -58)); // core marker block
        assertNull(at(bp, 0, 102, -48));             // platform edge in front of the stairs is clear
        assertNull(at(bp, 0, 102, -56));             // path waypoint in front of the core is clear

        // Two-step stair up the middle of the south edge.
        for (int x = -4; x <= 4; x++) {
            BlockSpec top = spec(bp, x, 101, -47);
            assertEquals(Material.POLISHED_ANDESITE_STAIRS, top.material(), "missing upper stair at x=" + x);
            assertEquals("north", top.propertyMap().get("facing"));
            BlockSpec low = spec(bp, x, 100, -46);
            assertEquals(Material.POLISHED_ANDESITE_STAIRS, low.material(), "missing lower stair at x=" + x);
            assertEquals("north", low.propertyMap().get("facing"));
        }
        // Sandbag firing line on both sides of the stair opening.
        assertEquals(Material.SMOOTH_SANDSTONE, at(bp, -10, 102, -48));
        assertEquals(Material.SMOOTH_SANDSTONE, at(bp, 10, 102, -48));
        assertNull(at(bp, 0, 102, -48));
    }

    @Test
    void baseHasGuardTowersTentsAndBulkhead() throws Exception {
        Blueprint bp = build(bundled());
        assertNotNull(at(bp, -21, 106, -44));        // west guard tower deck
        assertNotNull(at(bp, 21, 106, -44));         // east guard tower deck
        assertEquals(Material.SEA_LANTERN, at(bp, 0, 107, -64)); // bulkhead floodlight
        assertEquals(Material.DEEPSLATE_TILES, at(bp, 0, 106, -64)); // bulkhead frame column
        assertNotNull(at(bp, -14, 106, -57));        // command tent canopy
        assertEquals(Material.RED_WOOL, at(bp, 14, 106, -57));  // red cross on the medical tent
        // Flanking chain-link partition spans the hall outside the platform.
        assertNotNull(at(bp, -30, 100, -48));
        assertNotNull(at(bp, 30, 100, -48));
    }

    @Test
    void everyWriteStaysInsideTheMapBounds() throws Exception {
        MapDefinition def = bundled();
        Blueprint bp = build(def);
        Cuboid b = def.bounds();
        Cuboid used = bp.bounds();
        assertNotNull(used);
        assertTrue(used.min().x() >= b.min().x() && used.max().x() <= b.max().x());
        assertTrue(used.min().y() >= b.min().y() && used.max().y() <= b.max().y());
        assertTrue(used.min().z() >= b.min().z() && used.max().z() <= b.max().z());
    }

    @Test
    void generationIsDeterministic() throws Exception {
        MapDefinition def = bundled();
        Blueprint a = build(def);
        Blueprint b = build(def);
        assertEquals(a.size(), b.size());
        for (var e : a.blocks().entrySet()) assertEquals(e.getValue(), b.specAt(e.getKey().x(), e.getKey().y(), e.getKey().z()));
    }

    @Test
    void genericStarterLaysAFloorAndABasePlatform() {
        Blueprint bp = build(genericDef());
        assertEquals(Material.STONE, at(bp, 0, 99, 0));             // flat floor at spawnY - 1
        assertEquals(Material.STONE_BRICKS, at(bp, 0, 100, 10));    // platform around the core
        assertEquals(Material.GLOWSTONE, at(bp, 0, 101, 10));       // core marker on the platform top
        assertEquals(Set.of(Material.STONE, Material.STONE_BRICKS, Material.GLOWSTONE),
                BuildQuality.palette(bp).keySet());                 // no structure blocks leak into the generic starter
    }
}
