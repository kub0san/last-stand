package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.PlayerSpawnStrategy;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class WarehouseGeneratorTest {
    private static final class Recorder implements MapStarter.BlockWriter {
        final Map<String, Material> blocks = new HashMap<>();
        final Map<String, BlockFace> stairs = new HashMap<>();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;

        @Override
        public void set(int x, int y, int z, Material material) {
            blocks.put(key(x, y, z), material);
            track(x, y, z);
        }

        @Override
        public void stairs(int x, int y, int z, Material material, BlockFace facing) {
            blocks.put(key(x, y, z), material);
            stairs.put(key(x, y, z), facing);
            track(x, y, z);
        }

        private void track(int x, int y, int z) {
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }

        private static String key(int x, int y, int z) { return x + "," + y + "," + z; }

        Material at(int x, int y, int z) { return blocks.get(key(x, y, z)); }
    }

    private static MapDefinition warehouseDef() {
        BlockPos core = new BlockPos(0, 102, -68);
        List<MapDefinition.PlayerSpawn> spawns = List.of(
                new MapDefinition.PlayerSpawn(new BlockPos(-3, 102, -65), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(-1, 102, -65), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(1, 102, -65), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(3, 102, -65), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(-2, 102, -66), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(2, 102, -66), 0f, 0f));
        MapPath main = new MapPath("main", List.of(
                new BlockPos(0, 100, 72), new BlockPos(0, 100, 20), new BlockPos(0, 100, -30),
                new BlockPos(0, 100, -58), new BlockPos(0, 102, -66)), 2.5);
        SpawnGroup gate = new SpawnGroup("gate", List.of(new BlockPos(0, 100, 76)), 2, 1, true,
                1, 99, Set.of(), Set.of("NONE", "FOG", "SWARM", "CLIMBERS"), 3, 4, 4, 8,
                0, Integer.MAX_VALUE, Integer.MAX_VALUE, "main");
        return new MapDefinition("warehouse", "Warehouse", "laststand_warehouse",
                new Cuboid(new BlockPos(-50, 96, -82), new BlockPos(50, 122, 82)),
                core, 1.8, spawns.get(0).at(), 0f,
                List.of(gate), List.of(), Map.of(Material.OAK_PLANKS, 10), 118, null,
                new BlockPos(3, 102, -68), 180f, new MapDefinition.SpawnSurface(2, 4, 6),
                spawns, PlayerSpawnStrategy.SPREAD, List.of(), MapBase.defaults(), List.of(),
                MapEnvironment.defaults(), null, List.of(new Objective("core", core, 1.8)),
                List.of(main), MapStructures.WAREHOUSE);
    }

    private static MapDefinition genericDef() {
        SpawnGroup main = new SpawnGroup("main", List.of(new BlockPos(0, 100, -15)), 4, 1, true,
                1, 99, Set.of(), Set.of("NONE"), 3, 4, 4, 4);
        return new MapDefinition("generic", "Generic", "laststand_generic",
                new Cuboid(new BlockPos(-10, 95, -20), new BlockPos(10, 115, 20)),
                new BlockPos(0, 100, 10), 1.8, new BlockPos(0, 100, 5), 0f,
                List.of(main), List.of(), Map.of(Material.STONE, 10), 110, null,
                new BlockPos(3, 100, 10), 0f);
    }

    private static Recorder build(MapDefinition def) {
        Recorder recorder = new Recorder();
        MapStarter.build(def, recorder);
        return recorder;
    }

    private static YamlConfiguration bundledYaml() throws Exception {
        try (InputStream in = WarehouseGeneratorTest.class.getResourceAsStream("/maps/warehouse/map.yml")) {
            assertNotNull(in, "bundled warehouse map.yml is missing from resources");
            return YamlConfiguration.loadConfiguration(new StringReader(new String(in.readAllBytes(), StandardCharsets.UTF_8)));
        }
    }

    private static BlockPos pos(Object raw) {
        List<?> l = (List<?>) raw;
        return new BlockPos(((Number) l.get(0)).intValue(), ((Number) l.get(1)).intValue(),
                ((Number) l.get(2)).intValue());
    }

    @Test
    void bundledYamlMatchesTheWarehouseFixture() throws Exception {
        YamlConfiguration cfg = bundledYaml();
        MapDefinition fixture = warehouseDef();
        assertEquals("warehouse", cfg.getString("id"));
        assertEquals(fixture.structure(), MapDefinition.readStructure(cfg, "warehouse"));
        Map<?, ?> boundsMap = (Map<?, ?>) cfg.getList("bounds").get(0);
        Cuboid bounds = new Cuboid(pos(boundsMap.get("min")), pos(boundsMap.get("max")));
        assertEquals(fixture.bounds(), bounds);
        assertEquals(fixture.core(), pos(cfg.get("objectives.core.at")));
        assertEquals(fixture.ammoBox(), pos(cfg.get("objectives.ammo-box.at")));
        assertEquals(List.of(fixture.path("main")), MapDefinition.readPaths(cfg, "warehouse", bounds));
        List<SpawnGroup> groups = MapDefinition.readSpawnGroups(cfg, "warehouse", bounds);
        assertEquals(1, groups.size());
        assertEquals("gate", groups.get(0).id());
        assertEquals("main", groups.get(0).path());
        assertEquals(List.of(new BlockPos(0, 100, 76)), groups.get(0).locations());
        assertEquals(2, groups.get(0).radius());
        List<?> spawns = cfg.getList("player-spawns.locations");
        assertEquals(6, spawns.size());
        assertEquals(fixture.playerSpawns().get(0).at(), pos(((Map<?, ?>) spawns.get(0)).get("at")));
        assertEquals(5, cfg.getInt("base.no-build-pad"));
    }

    @Test
    void floorIsLaidAcrossTheBounds() {
        Recorder r = build(warehouseDef());
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(0, 99, 0));
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(-50, 99, -82));
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(50, 99, 82));
    }

    @Test
    void wallsAndRoofEncloseTheHall() {
        Recorder r = build(warehouseDef());
        assertEquals(Material.GRAY_CONCRETE, r.at(-49, 100, 0));  // west wall bottom
        assertEquals(Material.GRAY_CONCRETE, r.at(49, 119, 0));   // east wall top
        assertEquals(Material.SMOOTH_STONE, r.at(0, 120, 0));     // roof
        assertNull(r.at(0, 119, 0));                              // interior is air
    }

    @Test
    void gateIsAnOpeningInTheSouthWall() {
        Recorder r = build(warehouseDef());
        assertNull(r.at(0, 100, 81));
        assertNull(r.at(2, 103, 81));
        assertEquals(Material.GRAY_CONCRETE, r.at(3, 100, 81));   // wall beside the gate
        assertEquals(Material.GRAY_CONCRETE, r.at(0, 104, 81));   // wall above the gate
    }

    @Test
    void centralAisleIsClearOfShelves() {
        Recorder r = build(warehouseDef());
        for (int z = 70; z >= -60; z -= 5) {
            assertNull(r.at(0, 100, z), "aisle blocked at z=" + z);
            assertNull(r.at(3, 100, z), "aisle edge blocked at z=" + z);
            assertNull(r.at(-3, 100, z), "aisle edge blocked at z=" + z);
        }
    }

    @Test
    void shelvesStandOnBothSidesOfTheAisle() {
        Recorder r = build(warehouseDef());
        assertEquals(Material.BARREL, r.at(8, 100, -79));
        assertEquals(Material.OAK_PLANKS, r.at(9, 101, -79));
        assertEquals(Material.BARREL, r.at(-8, 100, -79));
        assertEquals(Material.OAK_PLANKS, r.at(-9, 102, -79));
    }

    @Test
    void basePlatformIsRaisedAroundTheCore() {
        Recorder r = build(warehouseDef());
        assertEquals(Material.POLISHED_ANDESITE, r.at(0, 101, -68));
        assertEquals(Material.POLISHED_ANDESITE, r.at(4, 101, -64));
        assertEquals(Material.GLOWSTONE, r.at(0, 102, -68));      // core marker block
        assertNull(r.at(5, 100, -68));                            // outside the platform
        assertNull(r.at(0, 101, -63));                            // above the stairs
    }

    @Test
    void stairsLeadUpTheSouthEdgeOfThePlatform() {
        Recorder r = build(warehouseDef());
        for (int x = -4; x <= 4; x++) {
            String key = x + ",100,-63";
            assertEquals(Material.POLISHED_ANDESITE_STAIRS, r.blocks.get(key), "missing stair at x=" + x);
            assertEquals(BlockFace.NORTH, r.stairs.get(key), "wrong stair facing at x=" + x);
        }
    }

    @Test
    void ceilingLightsAreEmbeddedInTheRoof() {
        Recorder r = build(warehouseDef());
        assertEquals(Material.SEA_LANTERN, r.at(0, 120, -8));
        assertEquals(Material.SEA_LANTERN, r.at(36, 120, 72));
        assertEquals(Material.SEA_LANTERN, r.at(-36, 120, -72));
    }

    @Test
    void everyWriteStaysInsideTheMapBounds() {
        Recorder r = build(warehouseDef());
        var b = warehouseDef().bounds();
        assertTrue(r.minX >= b.min().x() && r.maxX <= b.max().x());
        assertTrue(r.minY >= b.min().y() && r.maxY <= b.max().y());
        assertTrue(r.minZ >= b.min().z() && r.maxZ <= b.max().z());
    }

    @Test
    void genericStarterLaysAFloorAndABasePlatform() {
        Recorder r = build(genericDef());
        assertEquals(Material.STONE, r.at(0, 99, 0));             // flat floor at spawnY - 1
        assertEquals(Material.STONE_BRICKS, r.at(0, 100, 10));    // platform around the core
        assertEquals(Material.GLOWSTONE, r.at(0, 101, 10));       // core marker on the platform top
        assertTrue(r.stairs.isEmpty());
    }
}
