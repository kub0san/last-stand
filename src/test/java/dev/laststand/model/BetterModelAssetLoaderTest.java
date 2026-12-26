package dev.laststand.model;

import dev.laststand.model.bettermodel.BetterModelAssetLoader;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BetterModelAssetLoaderTest {

    @Test
    void discoversBundledZombieModel() throws Exception {
        Path models = Files.createTempDirectory("bettermodel-models");
        try (InputStream in = BetterModelAssetLoaderTest.class.getClassLoader()
                .getResourceAsStream("models/laststand/zombie_walker.bbmodel")) {
            assertTrue(in != null, "bundled zombie model must be on the test classpath");
            Path target = models.resolve("laststand/zombie_walker.bbmodel");
            Files.createDirectories(target.getParent());
            Files.copy(in, target);
        }

        List<BetterModelAssetLoader.DiscoveredAsset> assets = BetterModelAssetLoader.discover(models);

        assertEquals(1, assets.size());
        assertEquals(new ModelId("laststand", "zombie_walker"), assets.get(0).id());
        assertEquals("laststand_zombie_walker", assets.get(0).id().betterModelName());
        assertTrue(assets.get(0).bytes().length > 0);
    }
}