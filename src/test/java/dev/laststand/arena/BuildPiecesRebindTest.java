package dev.laststand.arena;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.SpawnGroup;
import java.io.File;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.World;
import org.junit.jupiter.api.Test;

/** After a hot map switch the Build Tool must read the newly bound map's materials (#126). */
class BuildPiecesRebindTest {

    private MapDefinition map(String id, Material material) {
        return new MapDefinition(id, id, "world_" + id,
                new Cuboid(new BlockPos(-10, 50, -10), new BlockPos(10, 100, 10)),
                new BlockPos(0, 64, 0), 2.0, new BlockPos(0, 64, 5), 0f,
                List.of(new SpawnGroup("g", List.of(new BlockPos(0, 64, -5)), 2, 1, true,
                        1, 99, Set.of(), Set.of(), 3, 4, 4, 4)),
                List.of(), Map.of(material, 10), 100, new File("map.yml"),
                new BlockPos(3, 64, 0), 0f);
    }

    @Test
    void materialOrderFollowsTheReboundArenaDefinition() {
        World world = mock(World.class);
        Arena arena = new Arena(map("one", Material.OAK_PLANKS), world);

        assertTrue(BuildPieces.materialOrder(arena).contains("OAK_PLANKS"));

        // Simulate MapLifecycle's hot switch: Arena.bind replaces definition/rules in place.
        arena.bind(map("two", Material.COBBLESTONE), world);

        List<String> order = BuildPieces.materialOrder(arena);
        assertTrue(order.contains("COBBLESTONE"), "new map materials must be recognised: " + order);
        assertFalse(order.contains("OAK_PLANKS"), "old map materials must not linger: " + order);
    }

    @Test
    void nullPieceDeclarationAllowsEveryPieceForBothMaps() {
        World world = mock(World.class);
        Arena arena = new Arena(map("one", Material.OAK_PLANKS), world);
        int allPieces = dev.laststand.core.PieceRules.Piece.values().length;
        assertEquals(allPieces, BuildPieces.allowedPieces(arena).size());
        arena.bind(map("two", Material.COBBLESTONE), world);
        assertEquals(allPieces, BuildPieces.allowedPieces(arena).size());
    }
}
