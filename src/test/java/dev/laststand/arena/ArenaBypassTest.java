package dev.laststand.arena;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.map.MapDefinition;
import java.io.File;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Creative bypass edits must be tracked and undone by the soft-reset path (removePlaced). */
class ArenaBypassTest {
    private World world;
    private Block block;
    private Arena arena;

    @BeforeEach
    void setUp() {
        world = mock(World.class);
        block = mock(Block.class);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(block);
        MapDefinition def = new MapDefinition("test", "Test", "test_world",
                new Cuboid(new BlockPos(-10, 50, -10), new BlockPos(10, 100, 10)),
                new BlockPos(0, 64, 0), 2.0, new BlockPos(0, 64, 5), 0f,
                List.of(new dev.laststand.map.SpawnGroup("g", List.of(new BlockPos(0, 64, -5)), 2, 1, true,
                        1, 99, java.util.Set.of(), java.util.Set.of(), 3, 4, 4, 4)),
                List.of(), Map.of(Material.OAK_PLANKS, 10), 100, new File("map.yml"),
                new BlockPos(3, 64, 0), 0f);
        arena = new Arena(def, world);
    }

    @Test
    void bypassPlacementIsTrackedAndRestoredToItsPreBypassState() {
        BlockPos pos = new BlockPos(1, 65, 1);
        BlockData grass = blockData(Material.GRASS_BLOCK);

        arena.recordBypassRestore(pos, grass);
        arena.placed().add(pos);

        assertTrue(arena.isPlaced(blockAt(pos)));
        arena.removePlaced();

        verify(block).setBlockData(grass, false);
        assertEquals(0, arena.placed().size());
        assertEquals(0, arena.bypassRestoreCount());
    }

    @Test
    void bypassBrokenNaturalBlockIsRestoredEvenThoughItIsNotPlaced() {
        BlockPos pos = new BlockPos(2, 64, 2);
        BlockData stone = blockData(Material.STONE);

        arena.recordBypassRestore(pos, stone);
        arena.removePlaced();

        verify(block).setBlockData(stone, false);
        assertEquals(0, arena.bypassRestoreCount());
    }

    @Test
    void normalPlacedBlockIsClearedToAir() {
        BlockPos pos = new BlockPos(3, 64, 3);
        arena.placed().add(pos);

        arena.removePlaced();

        verify(block).setType(Material.AIR, false);
        verify(block, never()).setBlockData(any(), anyBoolean());
    }

    @Test
    void originalStateIsKeptOnceAndAirIsNotRecorded() {
        BlockPos pos = new BlockPos(4, 64, 4);
        BlockData stone = blockData(Material.STONE);
        BlockData dirt = blockData(Material.DIRT);
        BlockData air = blockData(Material.AIR);

        arena.recordBypassRestore(pos, stone);
        arena.recordBypassRestore(pos, dirt);
        arena.recordBypassRestore(new BlockPos(5, 64, 4), air);

        assertEquals(1, arena.bypassRestoreCount());
        arena.removePlaced();
        verify(block).setBlockData(stone, false);
    }

    @Test
    void discardPlacedDropsRecordsWithoutTouchingAnyBlock() {
        // For an unloaded world (map regeneration): records must vanish, no block writes may happen.
        BlockPos pos = new BlockPos(6, 64, 6);
        arena.recordBypassRestore(pos, blockData(Material.STONE));
        arena.placed().add(pos);
        arena.placed().add(new BlockPos(7, 64, 6));

        arena.discardPlaced();

        assertEquals(0, arena.placed().size());
        assertEquals(0, arena.bypassRestoreCount());
        verify(block, never()).setType(any(), anyBoolean());
        verify(block, never()).setBlockData(any(), anyBoolean());
        // A later removePlaced() (e.g. from Game.stop()) must also be a no-op.
        arena.removePlaced();
        verify(block, never()).setType(any(), anyBoolean());
        verify(block, never()).setBlockData(any(), anyBoolean());
    }

    private Block blockAt(BlockPos pos) {
        Block b = mock(Block.class);
        when(b.getWorld()).thenReturn(world);
        when(b.getX()).thenReturn(pos.x());
        when(b.getY()).thenReturn(pos.y());
        when(b.getZ()).thenReturn(pos.z());
        return b;
    }

    private static BlockData blockData(Material material) {
        BlockData data = mock(BlockData.class);
        when(data.getMaterial()).thenReturn(material);
        return data;
    }
}
