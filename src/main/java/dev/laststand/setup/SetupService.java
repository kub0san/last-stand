package dev.laststand.setup;

import dev.laststand.core.Match;
import dev.laststand.game.Game;
import dev.laststand.game.LobbyService;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapIds;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapWorldProvider;
import dev.laststand.map.MapWorldSupport;
import dev.laststand.store.ConfigFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * One-command bootstrap: creates the lobby, map worlds and configuration needed to play.
 * Stages are idempotent — they only create what is missing and report what already existed.
 */
public final class SetupService {
    private final JavaPlugin plugin;
    private final LobbyService lobby;
    private final LobbyProvisioner lobbyProvisioner;
    private final MapRegistry maps;
    private final MapWorldProvider worlds;
    private Game game;
    private MapLifecycle lifecycle;
    private BooleanSupplier onReady = () -> true;

    public SetupService(JavaPlugin plugin, LobbyService lobby, MapRegistry maps, MapWorldProvider worlds) {
        this.plugin = plugin;
        this.lobby = lobby;
        this.lobbyProvisioner = new LobbyProvisioner(plugin, lobby);
        this.maps = maps;
        this.worlds = worlds;
    }

    /** Called by the plugin once the game runtime exists. */
    public void bindRuntime(Game game, MapLifecycle lifecycle) {
        this.game = game;
        this.lifecycle = lifecycle;
    }

    /** Called by the plugin after a successful setup run; returns true when the runtime is up. */
    public void onReady(BooleanSupplier callback) { this.onReady = callback; }

    public boolean runtimeRunning() { return game != null; }

    private MapDefinition activeMap() {
        String id = maps.activeId();
        return id == null ? null : maps.get(id);
    }

    /** True when the full game runtime can boot right now. */
    public boolean isReady() {
        if (!lobby.isConfigured()) return false;
        if (!lobby.isWorldLoaded() && !lobbyProvisioner.onDisk()) return false;
        MapDefinition def = activeMap();
        return def != null && worlds.worldExists(def);
    }

    /** What is missing, for the setup-mode boot message. */
    public String missingSummary() {
        List<String> missing = new ArrayList<>();
        if (!lobby.isConfigured()) missing.add("lobby configuration invalid: " + lobby.configProblem());
        else if (!lobby.isWorldLoaded() && !lobbyProvisioner.onDisk()) {
            missing.add("lobby world '" + lobby.worldName() + "' missing");
        }
        MapDefinition def = activeMap();
        if (def == null) missing.add("no active map");
        else if (!worlds.worldExists(def)) missing.add("world for map '" + def.id() + "' missing");
        return missing.isEmpty() ? "ready" : String.join("; ", missing);
    }

    /** Loads an existing lobby world at boot, before the runtime starts. */
    public void loadExistingLobby() {
        if (lobby.isConfigured() && !lobby.isWorldLoaded() && lobbyProvisioner.onDisk()) lobbyProvisioner.load();
    }

    /** Runs the setup pipeline. {@code reset} wipes the plugin-owned lobby and active map world first. */
    public synchronized SetupReport run(boolean reset) {
        List<String> lines = new ArrayList<>();
        boolean running = runtimeRunning();
        if (running && game.match().phase() != Match.Phase.LOBBY) {
            return SetupReport.failed(lines, "Stop the match first");
        }
        try {
            if (reset) {
                resetInternal(lines, running);
            } else {
                lobbyStage(lines);
                mapStage(lines);
                selectionStage(lines);
            }
        } catch (RuntimeException e) {
            return SetupReport.failed(lines, e.getMessage() == null ? e.toString() : e.getMessage());
        }
        MapDefinition def = activeMap();
        if (def == null || !worlds.worldExists(def)) {
            return SetupReport.failed(lines, "no usable active map after setup");
        }
        World world = Bukkit.getWorld(def.worldName());
        if (world != null && !worlds.hasSafePlayerSpawn(def, world)) {
            lines.add("[error] map '" + def.id() + "' has no safe surface for one of its player spawns");
            return SetupReport.failed(lines, "map spawn validation failed");
        }
        if (running) {
            lines.add("[ready] active map '" + def.id() + "' (runtime already running)");
            return SetupReport.ok(lines);
        }
        if (!isReady()) return SetupReport.failed(lines, "setup finished but the server is still not ready");
        if (!onReady.getAsBoolean()) {
            return SetupReport.failed(lines, "worlds are ready but the game runtime failed to start; see the server log");
        }
        lines.add("[ready] lobby world '" + lobby.worldName() + "', active map '" + def.id() + "'");
        return SetupReport.ok(lines);
    }

    // ---- stages ----

    private void lobbyStage(List<String> lines) {
        ensureLobbyConfig(lines);
        String problem = lobby.configProblem();
        if (problem != null) throw new IllegalStateException(problem);
        MapDefinition def = activeMap();
        if (def != null && lobby.worldName().equalsIgnoreCase(def.worldName())) {
            throw new IllegalStateException("lobby.world cannot be the active map world '" + def.worldName() + "'");
        }
        if (lobby.isWorldLoaded()) {
            lines.add("[skipped] lobby world '" + lobby.worldName() + "' already loaded");
            return;
        }
        if (lobbyProvisioner.onDisk()) {
            lobbyProvisioner.load();
            lines.add("[loaded] lobby world '" + lobby.worldName() + "'");
            return;
        }
        lobbyProvisioner.create();
        lines.add("[created] lobby world '" + lobby.worldName() + "' + structure");
    }

    private void mapStage(List<String> lines) {
        MapDefinition def = activeMap();
        if (def == null) throw new IllegalStateException("no map definitions are installed");
        if (Bukkit.getWorld(def.worldName()) != null) {
            lines.add("[skipped] map '" + def.id() + "' world '" + def.worldName() + "' already loaded");
            return;
        }
        boolean existed = worlds.worldExists(def);
        worlds.ensureWorld(def);
        if (existed) {
            lines.add("[loaded] map '" + def.id() + "' world '" + def.worldName() + "'");
        } else {
            int waypoints = def.paths().stream().mapToInt(p -> p.waypoints().size()).sum();
            lines.add("[created] map '" + def.id() + "' (world generated, " + def.spawnGroups().size()
                    + " spawn groups, " + def.paths().size() + " paths, " + waypoints + " waypoints)");
        }
    }

    private void selectionStage(List<String> lines) {
        String configured = MapIds.normalize(plugin.getConfig().getString("active-map"));
        if (configured != null && maps.get(configured) != null && configured.equals(maps.activeId())) {
            lines.add("[skipped] active-map already set to '" + configured + "'");
            return;
        }
        String chosen = maps.activeId();
        if (chosen == null) chosen = maps.get("mine") != null ? "mine"
                : (maps.get("warehouse") != null ? "warehouse" : null);
        if (chosen == null) throw new IllegalStateException("no map is available to select as active-map");
        plugin.getConfig().set("active-map", chosen);
        persistConfig();
        maps.setActiveId(chosen);
        lines.add("[set] active-map: " + chosen);
    }

    private void resetInternal(List<String> lines, boolean running) {
        String oldLobby = lobby.worldName();
        resetConfigDefaults(lines);
        if (oldLobby != null && !oldLobby.isBlank() && lobbyProvisioner.exists(oldLobby)) {
            lobbyProvisioner.delete(oldLobby);
            lines.add("[deleted] lobby world '" + oldLobby + "'");
        }
        if (!running) {
            MapDefinition oldActive = activeMap();
            MapDefinition fallback = maps.get("mine");
            if (fallback != null) maps.setActiveId(fallback.id());
            if (oldActive != null) {
                World loaded = Bukkit.getWorld(oldActive.worldName());
                if (loaded != null) {
                    try {
                        worlds.unloadWorld(loaded, false);
                    } catch (Exception e) {
                        throw new IllegalStateException("Could not unload map world '" + oldActive.worldName()
                                + "': " + e.getMessage(), e);
                    }
                }
                Path folder = MapWorldSupport.worldFolderOnDisk(oldActive.worldName());
                if (folder != null && Files.isRegularFile(folder.resolve(MapWorldSupport.MARKER))) {
                    deleteFolder(folder);
                    lines.add("[deleted] map '" + oldActive.id() + "' world '" + oldActive.worldName() + "'");
                }
            }
            lobbyStage(lines);
            mapStage(lines);
            selectionStage(lines);
            return;
        }
        lobbyProvisioner.create();
        lines.add("[created] lobby world '" + lobby.worldName() + "' + structure");
        for (Player p : Bukkit.getOnlinePlayers()) lobby.teleport(p);
        MapDefinition target = maps.get("mine");
        if (target == null) throw new IllegalStateException("bundled map 'mine' is not installed");
        if (!target.id().equals(maps.activeId())) {
            MapDefinition old = maps.get(maps.activeId());
            Path oldFolder = old == null ? null : MapWorldSupport.worldFolderOnDisk(old.worldName());
            String result = lifecycle.activateSync(target.id());
            if (!result.startsWith("Active map:")) throw new IllegalStateException(result);
            if (old != null && oldFolder != null && Files.isRegularFile(oldFolder.resolve(MapWorldSupport.MARKER))) {
                deleteFolder(oldFolder);
                lines.add("[deleted] map '" + old.id() + "' world '" + old.worldName() + "'");
            }
        } else {
            String result = lifecycle.rebuildActiveWorld();
            if (!result.startsWith("Rebuilt map")) throw new IllegalStateException(result);
        }
        lines.add("[created] map '" + target.id() + "' world '" + target.worldName() + "'");
    }

    // ---- helpers ----

    private void ensureLobbyConfig(List<String> lines) {
        FileConfiguration cfg = plugin.getConfig();
        boolean changed = false;
        String world = cfg.getString("lobby.world");
        if (world == null || world.isBlank()) {
            cfg.set("lobby.world", LobbyProvisioner.DEFAULT_WORLD);
            changed = true;
        }
        changed |= ensureFinite(cfg, "lobby.x", 0.5);
        changed |= ensureFinite(cfg, "lobby.y", 64.0);
        changed |= ensureFinite(cfg, "lobby.z", 0.5);
        changed |= ensureFinite(cfg, "lobby.yaw", 0.0);
        changed |= ensureFinite(cfg, "lobby.pitch", 0.0);
        if (changed) {
            persistConfig();
            lines.add("[set] lobby.* defaults written to config.yml");
        }
    }

    private static boolean ensureFinite(FileConfiguration cfg, String key, double fallback) {
        if (cfg.contains(key) && Double.isFinite(cfg.getDouble(key))) return false;
        cfg.set(key, fallback);
        return true;
    }

    private void resetConfigDefaults(List<String> lines) {
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("lobby.world", LobbyProvisioner.DEFAULT_WORLD);
        cfg.set("lobby.x", 0.5);
        cfg.set("lobby.y", 64.0);
        cfg.set("lobby.z", 0.5);
        cfg.set("lobby.yaw", 0.0);
        cfg.set("lobby.pitch", 0.0);
        cfg.set("active-map", "mine");
        persistConfig();
        lines.add("[set] lobby.* and active-map restored to defaults");
    }

    private void persistConfig() {
        try {
            ConfigFiles.persist(plugin);
        } catch (IOException e) {
            throw new IllegalStateException("Could not persist config.yml: " + e.getMessage(), e);
        }
    }

    private static void deleteFolder(Path folder) {
        try {
            MapWorldSupport.deleteFolder(folder);
        } catch (IOException e) {
            throw new IllegalStateException("Could not delete world folder " + folder + ": " + e.getMessage(), e);
        }
    }
}
