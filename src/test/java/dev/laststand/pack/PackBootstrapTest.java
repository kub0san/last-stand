package dev.laststand.pack;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PackBootstrapTest {

    private static Map<String, byte[]> unzip(byte[] zip) throws Exception {
        Map<String, byte[]> found = new HashMap<>();
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            var entry = in.getNextEntry();
            while (entry != null) {
                if (!entry.isDirectory()) found.put(entry.getName(), in.readAllBytes());
                entry = in.getNextEntry();
            }
        }
        return found;
    }

    @Test
    void bundledStaticPackResolvesWithoutLeadingSlash() throws Exception {
        // JavaPlugin.getResource delegates to ClassLoader.getResource, which finds nothing when
        // the name has a leading '/'. Load it the same way to guard that regression.
        byte[] zip;
        try (var in = PackBootstrapTest.class.getClassLoader()
                .getResourceAsStream("laststand-resource-pack.zip")) {
            assertNotNull(in, "bundled static pack must be on the classpath");
            zip = in.readAllBytes();
        }
        assertTrue(unzip(zip).containsKey("pack.mcmeta"),
                "the static pack must carry pack.mcmeta at its root");
    }

    @Test
    void buildMergesStaticAndBetterModelSources() throws Exception {
        var staticSource = new PackSource("static", Map.of(
                "pack.mcmeta", PackBuilder.staticMetadata("test"),
                "assets/static/marker.txt", bytes("static")));
        var betterModelSource = new PackSource("bettermodel", Map.of(
                "assets/bettermodel/models/zombie.json", bytes("model")));

        var result = PackBootstrap.build(List.of(staticSource, betterModelSource),
                new dev.laststand.model.ModelRegistry(), Logger.getLogger("test"));

        assertNotNull(result.artifact());
        assertTrue(unzip(result.artifact().contents()).containsKey("assets/bettermodel/models/zombie.json"));
        assertNotNull(result.modelManager());
    }

    @Test
    void buildFailureReturnsUnavailableManager() throws Exception {
        var broken = new PackSource("static", Map.of("assets/no-metadata.txt", bytes("x")));

        var result = PackBootstrap.build(List.of(broken),
                new dev.laststand.model.ModelRegistry(), Logger.getLogger("test"));

        assertNull(result.artifact());
        assertNotNull(result.modelManager());
    }

    private static byte[] bytes(String value) {
        return value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }
}
