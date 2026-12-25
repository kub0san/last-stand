package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PristineRestoreTest {
    @TempDir Path root;

    private Path world(String name, String content) throws IOException {
        Path dir = root.resolve(name);
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("level.dat"), content);
        Files.writeString(dir.resolve("data.txt"), content);
        return dir;
    }

    @Test
    void restoresStagedWorldAndKeepsBackupUntilCommit() throws IOException {
        Path pristine = world("pristine", "NEW");
        Path live = world("live", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        Path backup = root.resolve("live.restore_bak");
        PristineRestore tx = new PristineRestore();
        tx.restore(live, staging, backup, s -> PristineRestore.copyTree(pristine, s));
        assertEquals("NEW", Files.readString(live.resolve("level.dat")));
        assertEquals("OLD", Files.readString(backup.resolve("level.dat"))); // backup retained until commit
        assertEquals(PristineRestore.Stage.PROMOTED, tx.stage());
        tx.commit(backup);
        assertFalse(Files.exists(backup));
    }

    @Test
    void failedStageRollsBackToOldWorld() throws IOException {
        Path live = world("live", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        Path backup = root.resolve("live.restore_bak");
        PristineRestore tx = new PristineRestore();
        assertThrows(IOException.class, () -> tx.restore(live, staging, backup,
                s -> Files.createDirectories(s))); // no level.dat -> fail
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
    }

    @Test
    void rollbackRestoresBackupAfterPartialPromotion() throws IOException {
        Path live = world("live", "PARTIAL");
        Path backup = world("live.restore_bak", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        PristineRestore tx = new PristineRestore();
        tx.rollback(live, backup);
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
        assertFalse(Files.exists(staging));
    }

    @Test
    void recoversInterruptedBackupWithoutDeletingItFirst() throws IOException {
        Path pristine = world("pristine", "NEW");
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("partial.txt"), "half"); // no level.dat
        Path backup = world("live.restore_bak", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        Files.createDirectories(staging);
        Files.writeString(staging.resolve("junk"), "x");

        PristineRestore tx = new PristineRestore();
        tx.restore(live, staging, backup, s -> PristineRestore.copyTree(pristine, s));
        assertEquals("NEW", Files.readString(live.resolve("level.dat")));
        assertEquals("OLD", Files.readString(backup.resolve("level.dat"))); // still available until commit
    }
}
