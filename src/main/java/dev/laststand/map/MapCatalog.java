package dev.laststand.map;

import java.io.File;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Plugin-owned map files and previews. Kept separate from world management so commands and
 * preview cleanup do not depend on which {@link MapWorldProvider} is active.
 */
public final class MapCatalog {
    private final File mapsDir;
    private final MapPreview preview;

    public MapCatalog(JavaPlugin plugin) {
        this.mapsDir = new File(plugin.getDataFolder(), "maps");
        this.preview = new MapPreview(plugin);
    }

    public File mapsDir() { return mapsDir; }

    public File mapDir(String id) { return new File(mapsDir, MapIds.requireValid(id)); }

    public MapDefinition loadDefinition(String id) {
        File file = new File(mapDir(id), "map.yml");
        if (!file.isFile()) throw new IllegalStateException("Map config not found: " + file);
        return MapDefinition.load(file);
    }

    public MapPreview preview() { return preview; }

    public void stopPreviews() { preview.stopAll(); }
}
