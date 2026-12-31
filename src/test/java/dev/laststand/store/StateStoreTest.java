package dev.laststand.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.laststand.core.BlockPos;
import dev.laststand.core.PlacedBlocks;
import java.io.File;
import java.util.logging.Logger;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Leftover-block cleanup, world guarding, write-failure rollback and flush version skipping (#143). */
class StateStoreTest {

    @TempDir
    File dir;

    private static final Logger LOG = Logger.getLogger("state-store-test");

    private File stateFile() {
        return new File(dir, "state.yml");
    }

    private void seedLeftovers(String world) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.set("blocks-world", world);
        y.set("blocks", java.util.List.of(
                java.util.List.of(1, 64, 1),
                java.util.List.of(2, 65, 2)));
        y.save(stateFile());
    }

    private World worldNamed(String name) {
        World world = mock(World.class);
        when(world.getName()).thenReturn(name);
        Block block = mock(Block.class);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(block);
        return world;
    }

    @Test
    void clearLeftoverBlocksAirsCoordinatesAndClearsRecord() throws Exception {
        seedLeftovers("world");
        World world = worldNamed("world");
        StateStore store = new StateStore(stateFile(), LOG, name -> world);

        assertTrue(store.clearLeftoverBlocks(world));
        verify(world, times(2)).getBlockAt(anyInt(), anyInt(), anyInt());

        YamlConfiguration after = YamlConfiguration.loadConfiguration(stateFile());
        assertNull(after.getList("blocks"), "the leftover record must be cleared on disk");
        assertNull(after.getString("blocks-world"));
    }

    @Test
    void clearLeftoverBlocksDoesNotTouchAnotherWorldsCoordinates() throws Exception {
        seedLeftovers("other_world");
        World world = worldNamed("world");
        StateStore store = new StateStore(stateFile(), LOG, name -> world);

        assertTrue(store.clearLeftoverBlocks(world));
        verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());

        YamlConfiguration after = YamlConfiguration.loadConfiguration(stateFile());
        assertEquals(2, after.getList("blocks").size(), "another world's record must be preserved");
    }

    @Test
    void failedWriteKeepsDiskRecordAndReturnsFalse() throws Exception {
        seedLeftovers("world");
        World world = worldNamed("world");
        StateStore store = new FailingWriteStore(stateFile(), LOG, name -> world);

        assertFalse(store.clearLeftoverBlocks(world));
        // The disk file was never rewritten by the failing write.
        YamlConfiguration after = YamlConfiguration.loadConfiguration(stateFile());
        assertEquals(2, after.getList("blocks").size());
        assertEquals("world", after.getString("blocks-world"));
    }

    @Test
    void flushSkipsUnchangedVersionsAndWritesOnChange() {
        World world = worldNamed("world");
        CountingStore store = new CountingStore(stateFile(), LOG, name -> world);
        PlacedBlocks placed = new PlacedBlocks();
        placed.add(new BlockPos(1, 64, 1));

        store.flush(world, placed);
        assertEquals(1, store.writes, "first flush writes");
        store.flush(world, placed);
        assertEquals(1, store.writes, "unchanged version must skip the write");

        placed.add(new BlockPos(2, 64, 2));
        store.flush(world, placed);
        assertEquals(2, store.writes, "a new block bumps the version and writes again");
    }

    @Test
    void corruptStateIsQuarantinedWithUniqueNamesAcrossRepeatedBoots() throws Exception {
        World world = worldNamed("world");
        for (int i = 0; i < 2; i++) {
            java.nio.file.Files.writeString(stateFile().toPath(), ":::not: valid: yaml: [");
            new StateStore(stateFile(), LOG, name -> world);
            assertFalse(stateFile().exists(), "corrupt state.yml must be moved aside");
        }
        String[] quarantined = dir.list((d, name) -> name.startsWith("state.yml.corrupt."));
        assertNotNull(quarantined);
        assertEquals(2, quarantined.length, "each corrupt boot must preserve its own evidence (#158)");
    }

    @Test
    void staleTmpFileIsCleanedOnBoot() throws Exception {
        File tmp = new File(dir, "state.yml.tmp");
        java.nio.file.Files.writeString(tmp.toPath(), "half-written");
        new StateStore(stateFile(), LOG, name -> worldNamed("world"));
        assertFalse(tmp.exists(), "a crash-left .tmp must be removed on boot (#201)");
    }

    /** StateStore whose writes always fail (mirrors the production IO failure path). */
    private static final class FailingWriteStore extends StateStore {
        FailingWriteStore(File file, Logger logger, WorldResolver worlds) {
            super(file, logger, worlds);
        }

        @Override
        protected boolean write() {
            return false;
        }
    }

    /** Counts successful write attempts while still writing for real. */
    private static final class CountingStore extends StateStore {
        int writes;

        CountingStore(File file, Logger logger, WorldResolver worlds) {
            super(file, logger, worlds);
        }

        @Override
        protected boolean write() {
            writes++;
            return super.write();
        }
    }
}
