package dev.laststand.pack;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackBuilderTest {

    private static PackSource source(String name, Map<String, byte[]> entries) {
        return new PackSource(name, entries);
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static List<PackSource> sources() {
        return List.of(
                source("static", Map.of(
                        "pack.mcmeta", PackBuilder.staticMetadata("test"),
                        "assets/laststand/font/hud.json", bytes("hud"))),
                source("secondary", Map.of(
                        "assets/secondary/models/x.json", bytes("model"))));
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws Exception {
        var found = new HashMap<String, byte[]>();
        try (var in = new ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            var entry = in.getNextEntry();
            while (entry != null) {
                if (!entry.isDirectory()) found.put(entry.getName(), in.readAllBytes());
                entry = in.getNextEntry();
            }
        }
        return found;
    }

    private static java.util.List<String> zipEntryNames(byte[] zip) throws Exception {
        var names = new java.util.ArrayList<String>();
        try (var in = new ZipInputStream(new java.io.ByteArrayInputStream(zip))) {
            var entry = in.getNextEntry();
            while (entry != null) {
                if (!entry.isDirectory()) names.add(entry.getName());
                entry = in.getNextEntry();
            }
        }
        return names;
    }

    @Test
    void buildsDeterministicArtifact() {
        PackArtifact a = PackBuilder.build(sources());
        PackArtifact b = PackBuilder.build(sources());
        assertArrayEquals(a.contents(), b.contents());
        assertEquals(a.sha1(), b.sha1());
        assertEquals(a.contents().length, a.size());
    }

    @Test
    void artifactContainsStaticAndSecondaryAssets() throws Exception {
        var found = unzip(PackBuilder.build(sources()).contents());
        assertTrue(found.containsKey("pack.mcmeta"));
        assertTrue(found.containsKey("assets/laststand/font/hud.json"));
        assertTrue(found.containsKey("assets/secondary/models/x.json"));
        assertArrayEquals(bytes("hud"), found.get("assets/laststand/font/hud.json"));
    }

    @Test
    void builderIgnoresSecondaryMetadataAndPreservesStaticMetadata() throws Exception {
        var sources = List.of(
                source("static", Map.of(
                        "pack.mcmeta", PackBuilder.staticMetadata("static-authoritative"),
                        "assets/x", bytes("x"))),
                source("secondary", Map.of(
                        "pack.mcmeta", PackBuilder.staticMetadata("secondary-should-lose"),
                        "assets/y", bytes("y"))));

        var found = unzip(PackBuilder.build(sources).contents());
        String meta = new String(found.get("pack.mcmeta"), StandardCharsets.UTF_8);
        assertTrue(meta.contains("static-authoritative"), "static metadata must win: " + meta);
        assertTrue(!meta.contains("secondary-should-lose"), "secondary metadata must be ignored: " + meta);
    }

    @Test
    void builderIgnoresSecondaryPackIcon() throws Exception {
        var sources = List.of(
                source("static", Map.of(
                        "pack.mcmeta", PackBuilder.staticMetadata("test"),
                        "pack.png", bytes("static-icon"),
                        "assets/x", bytes("x"))),
                source("secondary", Map.of(
                        "pack.png", bytes("secondary-icon"),
                        "assets/y", bytes("y"))));

        var found = unzip(PackBuilder.build(sources).contents());
        assertArrayEquals(bytes("static-icon"), found.get("pack.png"),
                "static pack.png must win over a secondary source's");
    }

    @Test
    void builderRejectsMissingStaticMetadata() {
        var sources = List.of(source("static", Map.of("assets/x", bytes("x"))));
        assertThrows(IllegalArgumentException.class, () -> PackBuilder.build(sources));
    }

    @Test
    void zipEntriesAreSortedAndReadable() throws Exception {
        var names = zipEntryNames(PackBuilder.build(sources()).contents());
        assertEquals(List.copyOf(names).stream().sorted().toList(), names,
                "ZIP entries must be emitted in sorted order");
    }
}
