package dev.laststand.map;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Comparator;

/**
 * Pure filesystem transaction for replacing a mutable map world with a pristine copy.
 * The backup is deliberately kept until the caller commits after Bukkit reload/rebind.
 */
public final class PristineRestore {
    public enum Stage { NONE, STAGED, BACKED_UP, PROMOTED }

    /** Exact paths of an in-flight restore. Never re-resolve them while a world is being reloaded. */
    public record Transaction(PristineRestore restore, Path live, Path backup) {}

    /**
     * The restore was refused before anything on disk was modified (or a rollback was
     * refused because both live and backup are valid and no transaction is in flight).
     * The caller must not roll back: the previous world is still intact on disk.
     */
    public static final class RestoreRefusedException extends IOException {
        public RestoreRefusedException(String message) { super(message); }
    }

    @FunctionalInterface
    public interface Stager {
        /** Populates staging directory from the pristine source. */
        void stage(Path staging) throws IOException;
    }

    @FunctionalInterface
    interface Copier {
        void copy(Path src, Path dst) throws IOException;
    }

    private Stage stage = Stage.NONE;
    private Path staging;
    private Path backup;
    private final Copier copier;
    private Path ownedMarker;

    public PristineRestore() { this(PristineRestore::copyTree); }

    PristineRestore(Copier copier) { this.copier = copier; }

    public Stage stage() { return stage; }
    void stage(Stage stage) { this.stage = stage; } // test seam

    /** Marks a file created by this transaction's stager, to be removed if staging fails. */
    void markerTarget(Path marker) { this.ownedMarker = marker; }

    /**
     * Restores live from pristine. Keeps a valid backup for rollback.
     * If a previous transaction left a backup and live is unusable, recovers that backup first.
     */
    public void restore(Path live, Path staging, Path backup, Stager stager) throws IOException {
        this.staging = staging;
        this.backup = backup;
        recoverInterrupted(live, staging, backup);
        deleteTree(staging);
        if (Files.exists(backup) && isUsableWorld(backup) && isUsableWorld(live)) {
            throw new RestoreRefusedException("Both live world and backup are valid for " + live.getFileName()
                    + "; manual resolution required (backup kept at " + backup.getFileName() + ")");
        }
        // Never delete a valid backup. Delete only clearly invalid leftover backup.
        if (Files.exists(backup) && !isUsableWorld(backup)) deleteTree(backup);

        try {
            Files.createDirectories(staging);
            stager.stage(staging);
            if (!isUsableWorld(staging)) throw new IOException("Staged world is missing level.dat");
            stage = Stage.STAGED;

            if (Files.exists(live)) {
                Files.createDirectories(backup.getParent());
                moveTree(live, backup);
            }
            stage = Stage.BACKED_UP;

            Files.createDirectories(live.getParent());
            moveTree(staging, live);
            if (!isUsableWorld(live)) throw new IOException("Promoted world is missing level.dat");
            stage = Stage.PROMOTED;
        } catch (Exception e) {
            try {
                if (stage == Stage.BACKED_UP || stage == Stage.PROMOTED) rollback(live, backup);
                else if (staging != null) {
                    deleteTree(staging);
                    if (ownedMarker != null) Files.deleteIfExists(ownedMarker);
                }
            } catch (Exception rollbackErr) {
                e.addSuppressed(rollbackErr);
            }
            if (e instanceof IOException io) throw io;
            throw new IOException("Restore failed: " + e.getMessage(), e);
        }
    }

    /**
     * Restores backup into live when the transaction fails after backing up. Keeps backup on copy failure.
     *
     * <p>Only rolls back when live was actually moved aside (stage BACKED_UP/PROMOTED) or when live
     * is unusable and a valid backup exists (crash recovery). Refuses when both live and backup are
     * valid and no transaction is in flight: overwriting a valid live would destroy data. A successful
     * rollback resets the stage so a repeated call is a safe no-op instead of an error.
     */
    public void rollback(Path live, Path backup) throws IOException {
        this.backup = backup;
        try {
            boolean movedLive = stage == Stage.BACKED_UP || stage == Stage.PROMOTED;
            if (!movedLive) {
                if (!isUsableWorld(backup)) return; // nothing was moved from live; nothing to restore
                if (isUsableWorld(live)) {
                    throw new RestoreRefusedException("Both live world and backup are valid for "
                            + live.getFileName() + " and no restore is in flight; manual resolution"
                            + " required (backup kept at " + backup.getFileName() + ")");
                }
                // live is unusable: recover the backup (crash recovery)
            }
            if (!isUsableWorld(backup)) {
                throw new IOException("Cannot roll back: backup missing or invalid at " + backup);
            }
            Path broken = live.resolveSibling(live.getFileName() + ".restore_failed");
            if (Files.exists(broken)) {
                if (isUsableWorld(broken)) {
                    broken = live.resolveSibling(live.getFileName() + ".restore_failed." + System.currentTimeMillis());
                } else {
                    deleteTree(broken); // only remove clearly invalid leftover
                }
            }
            final Path brokenTarget = broken;
            if (Files.exists(live)) {
                try {
                    withFileLockRetry("move " + live + " -> " + brokenTarget,
                            () -> Files.move(live, brokenTarget, StandardCopyOption.ATOMIC_MOVE));
                } catch (IOException e) {
                    deleteTree(live); // best effort; backup still intact
                }
            }
            copier.copy(backup, live); // copy, not move: preserve backup if copy fails
            if (!isUsableWorld(live)) throw new IOException("Rollback copy produced invalid world");
            deleteTree(broken);
            deleteTree(backup); // rollback completed successfully
            stage = Stage.NONE; // settled: a repeated rollback must no-op, not error
        } finally {
            if (staging != null) deleteTree(staging);
        }
    }

    /** Called only after the restored world has loaded and runtime state has been rebound. */
    public void commit(Path backup) throws IOException {
        deleteTree(backup);
    }

    private void recoverInterrupted(Path live, Path staging, Path backup) throws IOException {
        deleteTree(staging);
        boolean liveOk = isUsableWorld(live);
        boolean backupOk = isUsableWorld(backup);
        if (!liveOk && backupOk) {
            deleteTree(live);
            copyTree(backup, live);
            if (!isUsableWorld(live)) throw new IOException("Interrupted-restore recovery failed");
            // Recovery complete: live now matches backup; remove backup so a new restore can proceed safely.
            deleteTree(backup);
            return;
        }
        if (liveOk && backupOk) {
            // Interrupted after promotion, before commit: leave both; restore() will refuse new tx.
            return;
        }
        // if backup invalid, restore() will remove it; if live invalid and no backup, restore() proceeds.
    }

    public static boolean isUsableWorld(Path dir) {
        if (dir == null || !Files.isDirectory(dir)) return false;
        return Files.isRegularFile(dir.resolve("level.dat"))
                || Files.isDirectory(dir.resolve("region"))
                || Files.isRegularFile(dir.resolve("paper-world.yml"));
    }

    /** Backoff in ms between file-lock retries; test seam allows shrinking the delays. */
    static long[] RETRY_BACKOFF_MS = {50, 200, 500};

    @FunctionalInterface
    interface IoCall<T> {
        T run() throws IOException;
    }

    /**
     * Runs a filesystem operation, retrying with backoff while the OS keeps the file locked
     * ({@link java.nio.file.AccessDeniedException} and other {@link FileSystemException}
     * subclasses, typically a Windows virus scanner or a late chunk-flush handle). The last
     * error is rethrown once the retries are exhausted or the thread is interrupted.
     */
    static <T> T withFileLockRetry(String description, IoCall<T> call) throws IOException {
        IOException last = null;
        for (int attempt = 0; ; attempt++) {
            try {
                return call.run();
            } catch (FileSystemException e) {
                last = e;
                if (attempt >= RETRY_BACKOFF_MS.length) break;
                try {
                    Thread.sleep(RETRY_BACKOFF_MS[attempt]);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        throw last;
    }

    private static void moveTree(Path src, Path dst) throws IOException {
        try {
            withFileLockRetry("move " + src + " -> " + dst,
                    () -> Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE));
            return;
        } catch (IOException ignored) {
            // cross-volume or filesystem without atomic directory move
        }
        copyTree(src, dst);
        deleteTree(src);
    }

    public static void copyTree(Path src, Path dst) throws IOException {
        Files.walkFileTree(src, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) throws IOException {
                Files.createDirectories(dst.resolve(src.relativize(dir).toString()));
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Path target = dst.resolve(src.relativize(file).toString());
                Files.createDirectories(target.getParent());
                Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    public static void deleteTree(Path path) throws IOException {
        if (path == null || !Files.exists(path)) return;
        try (var walk = Files.walk(path)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                withFileLockRetry("delete " + p, () -> Files.deleteIfExists(p));
            }
        }
    }
}
