package dev.laststand.pack;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackSourceTest {

    @TempDir
    Path tempDir;

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void defensivelyCopiesEntryBytesOnConstructionAndAccess() {
        byte[] asset = {1, 2, 3};
        PackSource source = new PackSource("s", Map.of("assets/x", asset));

        asset[0] = 99; // mutate the caller's array
        assertArrayEquals(new byte[]{1, 2, 3}, source.entries().get("assets/x"),
                "constructor must clone input arrays");

        source.entries().get("assets/x")[0] = 77; // mutate the exposed array
        assertArrayEquals(new byte[]{1, 2, 3}, source.entries().get("assets/x"),
                "entries() must return a deep copy");
    }

    @Test
    void fromDirectoryRejectsMissingDirectory() {
        assertThrows(java.io.IOException.class,
                () -> PackSource.fromDirectory("s", tempDir.resolve("nope")));
    }

    @Test
    void fromDirectoryRejectsNonDirectory() throws Exception {
        Path file = tempDir.resolve("afile");
        Files.write(file, bytes("x"));
        assertThrows(java.io.IOException.class,
                () -> PackSource.fromDirectory("s", file));
    }

    @Test
    void fromDirectoryReadsTreeWithForwardSlashPaths() throws Exception {
        Path model = tempDir.resolve("assets").resolve("laststand").resolve("m.json");
        Files.createDirectories(model.getParent());
        Files.write(model, bytes("{}"));

        PackSource source = PackSource.fromDirectory("s", tempDir);
        assertEquals(1, source.entries().size());
        assertArrayEquals(bytes("{}"), source.entries().get("assets/laststand/m.json"));
    }
}
