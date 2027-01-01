package dev.laststand.map;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Native Paper provider: all-air void generation with {@code THE_VOID} biome and bounded starter
 * blocks. It has no dependency on an external void generator or world-management plugin.
 */
public final class MapWorldManager implements MapWorldProvider {
    private final JavaPlugin plugin;
    private final MapCatalog catalog;
    private PristineRestore.Transaction restore;

    public MapWorldManager(JavaPlugin plugin) {
        this(plugin, new MapCatalog(plugin));
    }

    public MapWorldManager(JavaPlugin plugin, MapCatalog catalog) {
        this.plugin = plugin;
        this.catalog = catalog;
    }

    @Override
    public String name() { return "paper"; }

    /** Copies/unzips the pristine source into the folder {@link #ensureWorld} would install into. */
    @Override
    public void stagePristine(MapDefinition def) throws IOException {
        String name = def.worldName();
        Path container = MapWorldSupport.container();
        Path resolved = MapWorldSupport.resolveFolder(null, MapWorldSupport.levelDirectory(), container, name);
        if (MapWorldSupport.looksLikeWorld(resolved)) return; // ensureWorld will reuse or ownership-check it
        Path preferred = MapWorldSupport.worldFolder(MapWorldSupport.levelDirectory(), container, name);
        try {
            MapWorldSupport.installFresh(catalog, def, preferred);
        } catch (IOException e) {
            throw new IOException("Failed to install pristine world for map " + def.id() + ": " + e.getMessage(), e);
        }
    }

    @Override
    public boolean worldExists(MapDefinition def) {
        if (Bukkit.getWorld(def.worldName()) != null) return true;
        return MapWorldSupport.worldFolderOnDisk(def.worldName()) != null;
    }

    /** Ensures the world for this map is loaded. Installs pristine source or creates a void world only when absent. */
    @Override
    public World ensureWorld(MapDefinition def) {
        String name = def.worldName();
        if (isHardProtected(name)) {
            throw new IllegalStateException("Refusing to use protected server world '" + name + "'");
        }
        World existing = Bukkit.getWorld(name);
        if (existing != null) {
            // Loaded worlds without a marker are never claimed, even if another provider created them.
            requireOwnership(def, existing.getWorldFolder().toPath());
            lockDown(existing);
            applyEnvironment(existing, def);
            return existing;
        }

        Path container = MapWorldSupport.container();
        Path preferred = MapWorldSupport.worldFolder(MapWorldSupport.levelDirectory(), container, name);
        Path folder = MapWorldSupport.resolveFolder(null, MapWorldSupport.levelDirectory(), container, name);
        boolean fresh = false;
        if (MapWorldSupport.looksLikeWorld(folder)) {
            requireOwnership(def, folder);
        } else {
            folder = preferred;
            try {
                fresh = !MapWorldSupport.installFresh(catalog, def, folder);
                if (!fresh) {
                    // Paper must see LastStand's marker before its first load of an installed source,
                    // including a pristine source that contains foreign or stale ownership metadata.
                    MapWorldSupport.writeMarker(def.id(), folder);
                }
            } catch (IOException e) {
                throw new IllegalStateException("Failed to install pristine world for map " + def.id() + ": " + e.getMessage(), e);
            }
        }

        WorldCreator creator = new WorldCreator(name)
                .environment(World.Environment.NORMAL)
                .type(WorldType.NORMAL)
                .generateStructures(false)
                .keepSpawnLoaded(TriState.FALSE);
        boolean generatedVoid = fresh || MapWorldSupport.isLastStandGenerated(folder);
        if (fresh) {
            plugin.getLogger().warning("No prebuilt world found for map " + def.id() + "; creating a generated void Paper world. Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip");
        }
        if (generatedVoid) {
            creator.generator(new VoidGenerator()).biomeProvider(new VoidBiomeProvider());
        }
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("Could not load world " + name);
        Path actual = world.getWorldFolder().toPath().toAbsolutePath().normalize();
        if (fresh && !actual.equals(folder.toAbsolutePath().normalize())) {
            // Unload the misplaced world we just created before throwing (#167).
            try { Bukkit.unloadWorld(world, false); } catch (RuntimeException ignored) {}
            throw new IllegalStateException("Paper created world " + name + " at " + actual + " instead of " + folder);
        }
        if (fresh) {
            // Write generation/marker first, then build. If anything below fails, unload the
            // world we just created so the plugin never leaves a loaded unmarked "zombie" world
            // that it cannot own or unload (#167).
            MapWorldSupport.writeGeneration("LastStand", actual);
            MapWorldSupport.writeMarker(def.id(), actual);
            try {
                MapStarter.build(world, def);
                plugin.getLogger().info("Built map layout for " + def.id() + " inside " + def.bounds());
                lockDown(world);
                applyEnvironment(world, def);
            } catch (RuntimeException e) {
                try {
                    Bukkit.unloadWorld(world, false);
                } catch (RuntimeException unloadErr) {
                    plugin.getLogger().warning("Could not unload freshly created world " + name
                            + " after failure: " + unloadErr.getMessage());
                }
                throw e;
            }
            return world;
        }
        lockDown(world);
        applyEnvironment(world, def);
        return world;
    }

    File resolveWorldFolder(String worldName) {
        return MapWorldSupport.resolveFolder(Bukkit.getWorld(worldName), MapWorldSupport.levelDirectory(),
                MapWorldSupport.container(), worldName).toFile();
    }

    @Override
    public boolean isProtected(String name) {
        if (isHardProtected(name)) return true;
        World loaded = Bukkit.getWorld(name);
        return loaded != null && !MapWorldSupport.hasMarker(loaded.getWorldFolder().toPath());
    }

    private boolean isHardProtected(String name) {
        if (name == null) return true;
        String lobby = plugin.getConfig().getString("lobby.world");
        String primary = null;
        if (plugin.getServer() != null && !plugin.getServer().getWorlds().isEmpty()) {
            primary = plugin.getServer().getWorlds().get(0).getName();
        }
        return MapWorldSupport.isProtected(name, lobby, primary, null);
    }

    private void requireOwnership(MapDefinition def, Path worldFolder) {
        MapWorldSupport.requireOwnership(def.worldName(), def.id(), worldFolder);
    }

    private static void lockDown(World world) { MapWorldSupport.lockDown(world); }
    private static void applyEnvironment(World world, MapDefinition def) { MapWorldSupport.applyEnvironment(world, def); }

    @Override
    public boolean hasPristine(MapDefinition def) { return MapWorldSupport.hasPristine(catalog, def); }

    /** Staged world replacement. Backup is kept until commitRestore() is called after load/rebind. */
    @Override
    public synchronized void restoreFromPristine(MapDefinition def) throws IOException {
        try {
            restore = MapWorldSupport.restore(catalog, def);
        } catch (PristineRestore.RestoreRefusedException e) {
            restore = null; // refused before any disk change: no transaction is in flight
            throw e;
        }
    }

    @Override
    public synchronized void commitRestore(MapDefinition def) {
        PristineRestore.Transaction tx = restore;
        if (tx == null) return;
        MapWorldSupport.commit(tx, plugin.getLogger(), def);
        restore = null;
    }

    @Override
    public synchronized void rollbackRestore(MapDefinition def) throws IOException {
        PristineRestore.Transaction tx = restore;
        if (tx == null) return;
        MapWorldSupport.rollback(tx, plugin.getLogger());
        restore = null; // only clear on success
    }

    /** Unloads through Paper only; a false result is a failure, not a successful teardown. */
    @Override
    public void unloadWorld(World world, boolean save) {
        if (world == null) return;
        if (isHardProtected(world.getName())) {
            throw new IllegalStateException("Refusing to unload protected server world '" + world.getName() + "'");
        }
        if (!MapWorldSupport.hasMarker(world.getWorldFolder().toPath())) {
            throw new IllegalStateException("Refusing to unload unowned world '" + world.getName() + "'");
        }
        if (!Bukkit.unloadWorld(world, save)) {
            throw new IllegalStateException("Could not unload world " + world.getName());
        }
    }

    /** Strict: throws when any configured spawn point has no safe surface. */
    @Override
    public Location resolvePlayerSpawn(MapDefinition def, World world) {
        return MapWorldSupport.resolvePlayerSpawn(def, world);
    }

    /** Resolves every configured player spawn point to a safe surface; throws when any has none. */
    public List<Location> resolvePlayerSpawns(MapDefinition def, World world) {
        return MapWorldSupport.resolvePlayerSpawns(def, world);
    }

    @Override
    public boolean hasSafePlayerSpawn(MapDefinition def, World world) {
        return MapWorldSupport.hasSafePlayerSpawn(def, world);
    }

}
