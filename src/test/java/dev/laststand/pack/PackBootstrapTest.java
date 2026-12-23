package dev.laststand.pack;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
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
}
