package dev.laststand.map;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.logging.Logger;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Map-folder lifecycle and shareable package operations kept out of command classes: exporting
 * and importing {@code map-exports/*.zip} packages, and deleting a map together with its
 * marker-owned, unloaded world folder.
 *
 * <p>Deleting only {@code maps/<id>/} would leave Paper's dimension world behind; a later map with
 * the same id would then pass the ownership check and resurrect the old terrain. This service
 * removes the world folder only when it is unloaded, carries this map's ownership marker, and is
 * not the active runtime world.
 */
public final class MapPackageService {

    private final JavaPlugin plugin;
    private final MapCatalog catalog;
    private final Logger logger;

    public MapPackageService(JavaPlugin plugin, MapCatalog catalog) {
        this.plugin = plugin;
        this.catalog = catalog;
        this.logger = plugin.getLogger();
    }

    /** Whether a command token is a single safe .zip filename inside {@link #exportsDir()}. */
    public static boolean isSafeExportFileName(String raw) {
        return MapPackageArchive.isSafeExportFileName(raw);
    }

    /** {@code plugins/LastStand/map-exports}; all import tokens are restricted to this directory. */
    public Path exportsDir() {
        return new File(plugin.getDataFolder(), "map-exports").toPath().toAbsolutePath().normalize();
    }

    /** Exports {@code maps/<id>/} to a timestamped zip; returns one admin-facing result line. */
    public String export(String rawId, boolean withWorld) {
        String id = MapIds.normalize(rawId);
        if (!MapIds.isValid(id)) return "Invalid map id: " + rawId;
        Path mapsDir = catalog.mapsDir().toPath();
        if (!Files.isDirectory(mapsDir.resolve(id))) return "No map folder found for '" + id + "'";
        try {
            Path zip = MapPackageArchive.export(mapsDir, exportsDir(), id, withWorld);
            long bytes = Files.size(zip);
            return "Exported '" + id + "' to " + zip + " ("
                    + String.format(Locale.ROOT, "%.1f", bytes / 1048576.0) + " MB, "
                    + bytes + " bytes" + (withWorld ? ", with world" : "") + ").";
        } catch (IOException e) {
            return "Export failed: " + e.getMessage();
        }
    }

    /**
     * Imports a single safe zip filename from {@link #exportsDir()} into {@code maps/<id>/}.
     * Returns one admin-facing result line; the caller reloads the registry on success.
     */
    public String importPackage(String rawFile, Predicate<String> registryHas) {
        if (!MapPackageArchive.isSafeExportFileName(rawFile)) {
            return "Invalid package file '" + rawFile
                    + "'; expected a single .zip filename inside " + exportsDir();
        }
        Path dir = exportsDir();
        Path zip = dir.resolve(rawFile.trim()).normalize();
        if (!zip.startsWith(dir) || !Files.isRegularFile(zip)) {
            return "Package file not found: " + zip;
        }
        try {
            String id = MapPackageArchive.importPackage(zip, catalog.mapsDir().toPath(), registryHas);
            return "Imported map '" + id + "' from " + zip
                    + ". Next: /laststand maps visit " + id;
        } catch (IOException e) {
            return "Import failed: " + e.getMessage();
        }
    }

    /**
     * Deletes {@code maps/<id>/} and its owned, unloaded world folder.
     *
     * @param activeId currently bound runtime map id, which may never be deleted
     * @return one admin-facing result line
     */
    public String delete(String rawId, String activeId) {
        String id = MapIds.normalize(rawId);
        if (!MapIds.isValid(id)) return "Invalid map id: " + rawId;
        if (id.equalsIgnoreCase(activeId)) {
            return "Refusing to delete map '" + id + "' because it is active. Select another map first.";
        }
        File mapDir = catalog.mapDir(id);
        if (!mapDir.isDirectory()) return "No map folder found for '" + id + "'";

        String worldName = "laststand_" + id;
        File mapFile = new File(mapDir, "map.yml");
        if (mapFile.isFile()) {
            try {
                String configured = YamlConfiguration.loadConfiguration(mapFile).getString("world.name");
                if (configured != null && !configured.isBlank()) {
                    String candidate = configured.trim();
                    // Never resolve an unvalidated YAML path against the server filesystem.
                    if (MapIds.isValidWorldName(candidate)) worldName = candidate;
                    else logger.warning("Ignoring invalid world.name '" + candidate + "' while deleting " + id);
                }
            } catch (RuntimeException e) {
                logger.warning("Could not read world.name before deleting " + id + ": " + e.getMessage());
            }
        }

        // Bukkit lookups are guarded so the folder-only safety policy also holds in server-free tests.
        World loaded = null;
        Path worldFolder = null;
        try {
            loaded = Bukkit.getWorld(worldName);
        } catch (RuntimeException ignored) {
            // No live server: assume no loaded world and skip dimension-folder cleanup.
        }
        if (loaded != null) {
            return "World '" + worldName + "' is still loaded; switch to another map before deleting '" + id + "'.";
        }
        if (loaded == null) {
            try {
                worldFolder = MapWorldSupport.worldFolderOnDisk(worldName);
            } catch (RuntimeException ignored) {
                // No live server: skip dimension-folder cleanup.
            }
        }

        boolean markerOwned = worldFolder != null && ownedBy(worldFolder, id);
        if (markerOwned) {
            try {
                MapWorldSupport.deleteFolder(worldFolder);
            } catch (IOException e) {
                return "Could not delete owned world folder " + worldFolder + " (" + e.getMessage()
                        + "); map folder left untouched.";
            }
        }
        try {
            MapWorldSupport.deleteFolder(mapDir.toPath());
        } catch (IOException e) {
            return "Could not delete map folder " + mapDir + ": " + e.getMessage();
        }
        return "Deleted map '" + id + "'" + (markerOwned
                ? " and its owned world folder " + worldFolder + "."
                : " (no owned unloaded world folder was found).");
    }

    private static boolean ownedBy(Path folder, String id) {
        Path marker = folder.resolve(MapWorldSupport.MARKER);
        if (!Files.isRegularFile(marker)) return false;
        try {
            return id.equals(Files.readString(marker, StandardCharsets.UTF_8).trim());
        } catch (IOException e) {
            return false;
        }
    }
}
