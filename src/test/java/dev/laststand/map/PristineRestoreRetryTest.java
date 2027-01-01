package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Covers the Windows file-lock retry helper added for #132. */
class PristineRestoreRetryTest {
    @TempDir Path root;

    private long[] originalBackoff;

    @BeforeEach
    void shrinkBackoff() {
        originalBackoff = PristineRestore.RETRY_BACKOFF_MS;
        PristineRestore.RETRY_BACKOFF_MS = new long[] {1, 1, 1};
    }

    @AfterEach
    void restoreBackoff() {
        PristineRestore.RETRY_BACKOFF_MS = originalBackoff;
    }

    @Test
    void retriesTransientLocksUntilSuccess() throws IOException {
        AtomicInteger attempts = new AtomicInteger();
        String result = PristineRestore.withFileLockRetry("test op", () -> {
            if (attempts.incrementAndGet() < 3) throw new AccessDeniedException("locked");
            return "ok";
        });
        assertEquals("ok", result);
        assertEquals(3, attempts.get());
    }

    @Test
    void rethrowsLastLockErrorWhenRetriesAreExhausted() {
        AtomicInteger attempts = new AtomicInteger();
        AccessDeniedException ex = assertThrows(AccessDeniedException.class,
                () -> PristineRestore.withFileLockRetry("test op", () -> {
                    attempts.incrementAndGet();
                    throw new AccessDeniedException("locked forever");
                }));
        assertEquals("locked forever", ex.getMessage());
        assertEquals(PristineRestore.RETRY_BACKOFF_MS.length + 1, attempts.get());
    }

    @Test
    void doesNotRetryNonLockIOExceptions() {
        AtomicInteger attempts = new AtomicInteger();
        IOException ex = assertThrows(IOException.class,
                () -> PristineRestore.withFileLockRetry("test op", () -> {
                    attempts.incrementAndGet();
                    throw new IOException("plain failure");
                }));
        assertEquals("plain failure", ex.getMessage());
        assertEquals(1, attempts.get());
    }

    @Test
    void deleteTreeAndMoveTreeStillWorkWithoutLocks() throws IOException {
        Path src = root.resolve("src");
        Files.createDirectories(src.resolve("nested"));
        Files.writeString(src.resolve("nested/a.txt"), "A");
        Path dst = root.resolve("dst");

        PristineRestore.copyTree(src, dst);
        assertEquals("A", Files.readString(dst.resolve("nested/a.txt")));

        PristineRestore.deleteTree(src);
        assertFalse(Files.exists(src));

        PristineRestore.deleteTree(null); // no-op
        PristineRestore.deleteTree(root.resolve("missing")); // no-op
        assertTrue(Files.exists(dst));
        assertEquals("A", Files.readString(dst.resolve("nested/a.txt")));
    }
}
