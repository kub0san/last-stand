package dev.laststand.pack.merge;

import dev.laststand.pack.PackSource;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PackMergerTest {

    private static PackSource source(String name, Map<String, byte[]> entries) {
        return new PackSource(name, entries);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void mergesSourcesAndKeepsStaticAssets() {
        var merged = PackMerger.merge(List.of(
                source("static", Map.of("assets/x.png", bytes("x"))),
                source("secondary", Map.of("assets/secondary/y.json", bytes("y")))));

        assertEquals(2, merged.size());
        assertArrayEquals(bytes("x"), merged.get("assets/x.png"));
        assertArrayEquals(bytes("y"), merged.get("assets/secondary/y.json"));
    }

    @Test
    void allowsIdenticalDuplicateContent() {
        var merged = PackMerger.merge(List.of(
                source("a", Map.of("assets/x", bytes("same"))),
                source("b", Map.of("assets/x", bytes("same")))));
        assertEquals(1, merged.size());
    }

    @Test
    void rejectsConflictingDuplicateContent() {
        assertThrows(IllegalArgumentException.class, () -> PackMerger.merge(List.of(
                source("a", Map.of("assets/x", bytes("one"))),
                source("b", Map.of("assets/x", bytes("two"))))));
    }

    @Test
    void rejectsNonCanonicalPaths() {
        for (String bad : List.of("../evil", "/abs", "a\\b", "assets//x", "assets/./x",
                "assets/../x", "C:/x", "assets/x/", "assets/\u0000x")) {
            assertThrows(IllegalArgumentException.class,
                    () -> PackMerger.merge(List.of(source("a", Map.of(bad, bytes("x"))))),
                    "expected rejection of: " + bad);
        }
    }
}
