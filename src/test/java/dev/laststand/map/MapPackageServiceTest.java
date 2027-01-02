package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.bukkit.plugin.java.JavaPlugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapPackageServiceTest {

    @TempDir
    Path root;

    private MapPackageService service() {
        JavaPlugin plugin = mock(JavaPlugin.class);
        when(plugin.getDataFolder()).thenReturn(root.toFile());
        when(plugin.getLogger()).thenReturn(Logger.getLogger("test-package-service"));
        return new MapPackageService(plugin, new MapCatalog(plugin));
    }

    private Path mapYml(String id) throws Exception {
        Path dir = root.resolve("maps").resolve(id);
        Files.createDirectories(dir);
        Path file = dir.resolve("map.yml");
        Files.writeString(file, "id: " + id + "\nworld:\n  name: laststand_" + id + "\n");
        return file;
    }

    @Test
    void refusesToDeleteTheActiveMap() throws Exception {
        Path file = mapYml("dockyard");
        String result = service().delete("dockyard", "dockyard");
        assertTrue(result.contains("Refusing to delete"), result);
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void deletesAnInactiveMapFolder() throws Exception {
        Path file = mapYml("dockyard");
        String result = service().delete("dockyard", "warehouse");
        assertTrue(result.startsWith("Deleted"), result);
        assertFalse(Files.exists(file));
        assertFalse(Files.exists(file.getParent()));
    }
}
