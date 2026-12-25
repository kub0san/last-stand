package dev.laststand.map;

import java.io.IOException;
import java.nio.file.FileVisitResult;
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

    @FunctionalInterface
    public interface Stager {
        /** Populates staging directory from the pristine source. */
        void stage(Path staging) throws IOException;
    }

    private Stage stage = Stage.NONE;
    private Path staging;

    public Stage stage() { return stage; }

    /**
     * Restores live from pristine. Keeps a valid backup for rollback.
     * If a previous transaction left a backup and live is unusable, recovers that backup first.
     */
    public void restore(Path live, Path staging, Path backup, Stager stager) throws IOException {
        this.staging = staging;
        recoverInterrupted(live, staging, backup);
        deleteTree(staging);
        // Never delete an existing backup at the start of a transaction.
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
            if (stage == Stage.BACKED_UP || stage == Stage.PROMOTED) rollback(live, backup);
            else if (staging != null) deleteTree(staging);
            if (e instanceof IOException io) throw io;
            throw new IOException("Restore failed: " + e.getMessage(), e);
        }
    }

    /** Restores backup into live when the transaction fails after backing up. */
    public void rollback(Path live, Path backup) throws IOException {
        try {
            if (isUsableWorld(backup)) {
                deleteTree(live);
                moveTree(backup, live);
            }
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
        if (!isUsableWorld(live) && isUsableWorld(backup)) {
            deleteTree(live);
            moveTree(backup, live);
        }
    }

    public static boolean isUsableWorld(Path dir) {
        return Files.isRegularFile(dir.resolve("level.dat"));
    }

    private static void moveTree(Path src, Path dst) throws IOException {
        try {
            Files.move(src, dst, StandardCopyOption.ATOMIC_MOVE);
            return;
        } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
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
        if (!Files.exists(path)) return;
        try (var walk = Files.walk(path)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(p);
            }
        }
    }
}
