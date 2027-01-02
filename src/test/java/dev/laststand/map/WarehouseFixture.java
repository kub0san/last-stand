package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.PlayerSpawnStrategy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;

/** Hand-built map definition matching the bundled {@code maps/warehouse/map.yml} (no server needed). */
final class WarehouseFixture {
    private WarehouseFixture() {}

    static MapDefinition def() {
        BlockPos core = new BlockPos(0, 102, -58);
        List<MapDefinition.PlayerSpawn> spawns = List.of(
                new MapDefinition.PlayerSpawn(new BlockPos(-4, 102, -53), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(-2, 102, -53), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(0, 102, -53), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(2, 102, -53), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(4, 102, -53), 0f, 0f),
                new MapDefinition.PlayerSpawn(new BlockPos(0, 102, -54), 0f, 0f));

        List<BlockPos> main = List.of(
                new BlockPos(0, 100, -20), new BlockPos(0, 100, -30), new BlockPos(0, 100, -44),
                new BlockPos(0, 101, -46), new BlockPos(0, 102, -48), new BlockPos(0, 102, -56));
        MapPath south = new MapPath("south", join(List.of(
                new BlockPos(0, 100, 58), new BlockPos(0, 100, 44), new BlockPos(0, 100, 30),
                new BlockPos(0, 100, 16), new BlockPos(0, 100, 2), new BlockPos(0, 100, -10)), main), 2.5);
        MapPath west = new MapPath("west", join(List.of(
                new BlockPos(-36, 100, 31), new BlockPos(-30, 100, 31), new BlockPos(-20, 100, 31),
                new BlockPos(-13, 100, 31), new BlockPos(-13, 100, 20), new BlockPos(-13, 100, 8),
                new BlockPos(-13, 100, -6), new BlockPos(-13, 100, -16), new BlockPos(-13, 100, -20),
                new BlockPos(-8, 100, -20), new BlockPos(-4, 100, -20)), main), 2.5);
        MapPath east = new MapPath("east", join(List.of(
                new BlockPos(36, 100, 11), new BlockPos(30, 100, 11), new BlockPos(20, 100, 11),
                new BlockPos(13, 100, 11), new BlockPos(13, 100, 4), new BlockPos(13, 100, -4),
                new BlockPos(13, 100, -12), new BlockPos(13, 100, -20), new BlockPos(8, 100, -20),
                new BlockPos(4, 100, -20)), main), 2.5);

        Set<String> mods = Set.of("NONE", "FOG", "SWARM", "CLIMBERS");
        SpawnGroup gate = new SpawnGroup("gate", List.of(new BlockPos(0, 100, 62)), 2, 2, true,
                1, 99, Set.of(), mods, 3, 4, 4, 8, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, "south");
        SpawnGroup westDock = new SpawnGroup("west-dock", List.of(new BlockPos(-37, 100, 31)), 2, 2, true,
                1, 99, Set.of(), mods, 3, 4, 4, 8, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, "west");
        SpawnGroup eastDock = new SpawnGroup("east-dock", List.of(new BlockPos(37, 100, 11)), 2, 2, true,
                1, 99, Set.of(), mods, 3, 4, 4, 8, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, "east");

        return new MapDefinition("warehouse", "Warehouse", "laststand_warehouse",
                new Cuboid(new BlockPos(-42, 96, -66), new BlockPos(42, 129, 66)),
                core, 1.8, spawns.get(0).at(), 0f,
                List.of(gate, westDock, eastDock), List.of(),
                Map.of(Material.OAK_PLANKS, 10, Material.COBBLESTONE, 18, Material.STONE_BRICKS, 24),
                112, null, new BlockPos(3, 102, -57), 180f, new MapDefinition.SpawnSurface(2, 4, 6),
                spawns, PlayerSpawnStrategy.SPREAD, List.of(), new MapBase(-1, 0, 6), List.of(),
                MapEnvironment.defaults(), null, List.of(new Objective("core", core, 1.8)),
                List.of(south, west, east), MapStructures.WAREHOUSE);
    }

    static MapDefinition genericDef() {
        SpawnGroup main = new SpawnGroup("main", List.of(new BlockPos(0, 100, -15)), 4, 1, true,
                1, 99, Set.of(), Set.of("NONE"), 3, 4, 4, 4);
        return new MapDefinition("generic", "Generic", "laststand_generic",
                new Cuboid(new BlockPos(-10, 95, -20), new BlockPos(10, 115, 20)),
                new BlockPos(0, 100, 10), 1.8, new BlockPos(0, 100, 5), 0f,
                List.of(main), List.of(), Map.of(Material.STONE, 10), 110, null,
                new BlockPos(3, 100, 10), 0f);
    }

    private static List<BlockPos> join(List<BlockPos> head, List<BlockPos> tail) {
        List<BlockPos> out = new ArrayList<>(head);
        out.addAll(tail);
        return out;
    }
}
