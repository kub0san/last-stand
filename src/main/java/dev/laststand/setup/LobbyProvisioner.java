package dev.laststand.setup;

import dev.laststand.game.LobbyService;
import dev.laststand.map.MapWorldSupport;
import dev.laststand.map.VoidBiomeProvider;
import dev.laststand.map.VoidGenerator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Creates, loads and removes the dedicated Last Stand lobby world and its structure. */
public final class LobbyProvisioner {
    public static final String DEFAULT_WORLD = "laststand_lobby";
    public static final String MARKER = "laststand-lobby.marker";

    private final JavaPlugin plugin;
    private final LobbyService lobby;

    public LobbyProvisioner(JavaPlugin plugin, LobbyService lobby) {
        this.plugin = plugin;
        this.lobby = lobby;
    }

    /** True when the configured lobby world exists on disk (loaded or not). */
    public boolean onDisk() {
        return MapWorldSupport.worldFolderOnDisk(lobby.worldName()) != null;
    }

    /** True when the named lobby world is loaded or exists on disk. */
    public boolean exists(String worldName) {
        return Bukkit.getWorld(worldName) != null || MapWorldSupport.worldFolderOnDisk(worldName) != null;
    }

    /** Loads an existing lobby world from disk (never generates a new one). */
    public World load() {
        String name = lobby.worldName();
        World existing = Bukkit.getWorld(name);
        if (existing != null) return existing;
        WorldCreator creator = new WorldCreator(name).environment(World.Environment.NORMAL).type(WorldType.NORMAL)
                .generateStructures(false);
        // Last Stand creates the lobby as a void world. Keep that generator on reload,
        // otherwise Paper generates vanilla overworld terrain around the built compound.
        Path folder = MapWorldSupport.worldFolderOnDisk(name);
        if (folder != null && Files.isRegularFile(folder.resolve(MARKER))) {
            creator.generator(new VoidGenerator()).biomeProvider(new VoidBiomeProvider());
        }
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("Could not load lobby world '" + name + "'");
        lobby.applySafeRules(world);
        return world;
    }

    /** Creates a fresh void lobby world with its platform, walls and lit spawn area. */
    public World create() {
        String name = lobby.worldName();
        if (Bukkit.getWorld(name) != null) {
            throw new IllegalStateException("Lobby world '" + name + "' already exists");
        }
        World world = new WorldCreator(name).environment(World.Environment.NORMAL).type(WorldType.NORMAL)
                .generateStructures(false)
                .generator(new VoidGenerator()).biomeProvider(new VoidBiomeProvider())
                .createWorld();
        if (world == null) throw new IllegalStateException("Could not create lobby world '" + name + "'");
        try {
            LobbyBuilder.build(world, lobby.x(), lobby.y(), lobby.z());
            Path folder = world.getWorldFolder().toPath();
            Files.writeString(folder.resolve(MARKER), "laststand-lobby");
            world.setSpawnLocation((int) Math.floor(lobby.x()), (int) Math.floor(lobby.y()), (int) Math.floor(lobby.z()));
            lobby.applySafeRules(world);
            world.save();
        } catch (IOException e) {
            throw new IllegalStateException("Could not finish lobby world '" + name + "': " + e.getMessage(), e);
        }
        plugin.getLogger().info("Created lobby world '" + name + "' at " + lobby.describe());
        return world;
    }

    /** Deletes the named lobby world (unloading it first). Refuses worlds Last Stand did not create. */
    public void delete(String worldName) {
        World world = Bukkit.getWorld(worldName);
        Path folder;
        if (world != null) {
            folder = world.getWorldFolder().toPath();
            if (!Files.isRegularFile(folder.resolve(MARKER))) {
                throw new IllegalStateException("Lobby world '" + worldName
                        + "' was not created by Last Stand (no lobby marker); refusing to delete it");
            }
            Location temp = Bukkit.getWorlds().get(0).getSpawnLocation();
            for (Player p : new ArrayList<>(world.getPlayers())) {
                if (!p.teleport(temp)) {
                    throw new IllegalStateException("Could not move " + p.getName()
                            + " out of lobby world '" + worldName + "'");
                }
            }
            if (!Bukkit.unloadWorld(world, false)) {
                throw new IllegalStateException("Could not unload lobby world '" + worldName + "'");
            }
        } else {
            folder = MapWorldSupport.worldFolderOnDisk(worldName);
            if (folder == null) return; // nothing to delete
            if (!Files.isRegularFile(folder.resolve(MARKER))) {
                throw new IllegalStateException("Lobby world '" + worldName
                        + "' was not created by Last Stand (no lobby marker); refusing to delete it");
            }
        }
        try {
            MapWorldSupport.deleteFolder(folder);
        } catch (IOException e) {
            throw new IllegalStateException("Could not delete lobby world folder " + folder + ": " + e.getMessage(), e);
        }
    }
}
