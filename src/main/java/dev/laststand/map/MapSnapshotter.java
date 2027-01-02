package dev.laststand.map;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Consumer;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Captures a built map world into {@code maps/<id>/pristine.zip}.
 *
 * <p>Threading: called on the main thread, where {@link World#save()} is valid; the folder walk and
 * zip run on the async scheduler (world IO off the main thread, lesson #132); the result callback
 * is dispatched back to the main thread. The archive uses the single-root layout that
 * {@link MapWorldSupport#unzip} and the pristine restore pipeline already understand.
 */
public final class MapSnapshotter {

    private final JavaPlugin plugin;
    private final MapCatalog catalog;

    public MapSnapshotter(JavaPlugin plugin, MapCatalog catalog) {
        this.plugin = plugin;
        this.catalog = catalog;
    }

    /** Saves and zips the given loaded world for the map; reports a single admin-facing result. */
    public void snapshot(MapDefinition def, World world, Consumer<String> callback) {
        Path folder = MapWorldSupport.worldFolderOnDisk(world.getName());
        if (folder == null || !MapWorldSupport.looksLikeWorld(folder)) {
            callback.accept("Could not resolve a world folder for '" + world.getName()
                    + "' (expected level.dat or a region/ directory).");
            return;
        }

        try {
            world.save();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("World save before snapshot failed: " + e.getMessage());
        }

        Path mapDir = catalog.mapDir(def.id()).toPath();
        Path target = mapDir.resolve("pristine.zip");
        Logger log = plugin.getLogger();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String result;
            try {
                Files.createDirectories(mapDir);
                if (Files.isRegularFile(target)) {
                    Files.copy(target, mapDir.resolve("pristine.zip.bak"),
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
                int entries = MapWorldZipper.zipWorld(folder, world.getName(), target);
                long bytes = Files.size(target);
                result = "Snapshot saved maps/" + def.id() + "/pristine.zip ("
                        + String.format(java.util.Locale.ROOT, "%.1f", bytes / 1048576.0)
                        + " MB, " + entries + " entries). /laststand maps regenerate now restores this build.";
            } catch (Exception e) {
                log.warning("Snapshot failed for " + def.id() + ": " + e.getMessage());
                result = "Snapshot failed: " + e.getMessage();
            }
            String finalResult = result;
            Bukkit.getScheduler().runTask(plugin, () -> callback.accept(finalResult));
        });
    }
}
