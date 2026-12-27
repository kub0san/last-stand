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
    void rollbackRestoresBackupAfterBrokenPromotion() throws IOException {
        // A promotion that left live unusable (no level.dat): recover the backup.
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("partial.tmp"), "half");
        Path backup = world("live.restore_bak", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        PristineRestore tx = new PristineRestore();
        tx.rollback(live, backup);
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
        assertFalse(Files.exists(staging));
    }

    @Test
    void rollbackRefusesWhenBothLiveAndBackupAreValidWithoutInFlightRestore() throws IOException {
        // stage NONE, both worlds valid: overwriting live with the backup would destroy data.
        Path live = world("live", "LIVE");
        Path backup = world("live.restore_bak", "OLD");
        PristineRestore tx = new PristineRestore();
        IOException ex = assertThrows(IOException.class, () -> tx.rollback(live, backup));
        assertTrue(ex.getMessage().contains("manual resolution"));
        assertEquals("LIVE", Files.readString(live.resolve("level.dat")));
        assertEquals("OLD", Files.readString(backup.resolve("level.dat")));
    }

    @Test
    void repeatedRollbackAfterSuccessIsANoOp() throws IOException {
        // A rollback that completed reset its stage: calling it again must not error (#102).
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("partial.tmp"), "half");
        Path backup = world("live.restore_bak", "OLD");
        PristineRestore tx = new PristineRestore();
        tx.stage(PristineRestore.Stage.BACKED_UP);
        tx.rollback(live, backup);
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
        assertFalse(Files.exists(backup));
        tx.rollback(live, backup); // second call: backup gone, stage NONE -> silent no-op
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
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

    @Test
    void bothLiveAndBackupValidRefusesToStartNewRestore() throws IOException {
        Path pristine = world("pristine", "NEW");
        Path live = world("live", "LIVE");
        Path backup = world("live.restore_bak", "OLD");
        Path staging = root.resolve("live.restore_tmp");
        PristineRestore tx = new PristineRestore();
        IOException ex = assertThrows(IOException.class, () -> tx.restore(live, staging, backup,
                s -> PristineRestore.copyTree(pristine, s)));
        assertTrue(ex.getMessage().contains("manual resolution"));
        assertEquals("LIVE", Files.readString(live.resolve("level.dat")));
        assertEquals("OLD", Files.readString(backup.resolve("level.dat")));
    }

    @Test
    void rollbackKeepsBackupWhenLiveCopyFails() throws IOException {
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("partial.txt"), "half"); // no level.dat
        Path backup = world("live.restore_bak", "OLD");
        Path staging = root.resolve("live.restore_tmp");

        PristineRestore failing = new PristineRestore((src, dst) -> {
            Files.createDirectories(dst);
            Files.writeString(dst.resolve("partial.tmp"), "PARTIAL");
            throw new IOException("simulated copy failure");
        });
        IOException ex = assertThrows(IOException.class, () -> failing.rollback(live, backup));
        assertTrue(ex.getMessage().contains("simulated copy failure") || ex.getMessage().contains("Rollback copy"));
        // backup must remain intact for retry
        assertEquals("OLD", Files.readString(backup.resolve("level.dat")));
        // live was not restored to a valid world
        assertNotEquals("OLD", Files.exists(live.resolve("level.dat")) ? Files.readString(live.resolve("level.dat")) : "");

        // retry with real copier succeeds
        PristineRestore retry = new PristineRestore();
        retry.rollback(live, backup);
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
        assertFalse(Files.exists(backup));
    }

    @Test
    void rollbackMovesAsideExistingValidRecoveryDir() throws IOException {
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("junk.txt"), "junk"); // no level.dat
        Path backup = world("live.restore_bak", "OLD");
        // existing valid recovery dir from a previous interrupted attempt
        world("live.restore_failed", "PREVIOUS");

        PristineRestore tx = new PristineRestore();
        tx.rollback(live, backup);
        assertEquals("OLD", Files.readString(live.resolve("level.dat")));
        assertTrue(Files.isRegularFile(root.resolve("live.restore_failed").resolve("level.dat")),
                "existing valid recovery dir must not be deleted");
    }

    @Test
    void missingBackupAfterPromotionFailsRollback() throws IOException {
        Path live = root.resolve("live");
        Files.createDirectories(live);
        Files.writeString(live.resolve("level.dat"), "BROKEN");
        Path backup = root.resolve("live.restore_bak"); // missing
        PristineRestore tx = new PristineRestore();
        tx.stage(PristineRestore.Stage.PROMOTED);
        IOException ex = assertThrows(IOException.class, () -> tx.rollback(live, backup));
        assertTrue(ex.getMessage().contains("backup missing or invalid"));
    }

    @Test
    void missingBackupBeforeMoveIsNoOp() throws IOException {
        Path live = world("live", "OK");
        Path backup = root.resolve("live.restore_bak"); // missing
        PristineRestore tx = new PristineRestore(); // stage NONE
        tx.rollback(live, backup);
        assertEquals("OK", Files.readString(live.resolve("level.dat")));
    }
}
