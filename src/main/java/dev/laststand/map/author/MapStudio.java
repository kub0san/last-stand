package dev.laststand.map.author;

import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.Match;
import dev.laststand.game.Game;
import dev.laststand.game.LobbyService;
import dev.laststand.map.MapCatalog;
import dev.laststand.map.MapConfigStore;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapValidator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Command-facing facade for in-game map authoring ("Map Studio"): the single orchestration point
 * for validated edits, map visits/apply, per-admin sessions, the selection wand overlay and
 * (later) route recording and world snapshots.
 *
 * <p>File safety lives in {@link MapConfigStore}; semantic checks in {@link MapValidator};
 * world activation/rebind in {@link MapLifecycle}. Session state is the pure {@link AuthorSessions}.
 */
public final class MapStudio {

    /** Particle/phase tick interval in server ticks. */
    private static final long OVERLAY_PERIOD_TICKS = 4L;
    /** Route sampling interval in server ticks (≈2 ticks, per design §6.3). */
    private static final long SAMPLER_PERIOD_TICKS = 2L;

    private final JavaPlugin plugin;
    private final MapCatalog catalog;
    private final MapRegistry registry;
    private final MapLifecycle lifecycle;
    private final Game game;
    private final Arena arena;
    private final LobbyService lobby;
    private final MapConfigStore store;
    private final MapValidator validator;
    private final AuthorSessions sessions = new AuthorSessions();
    private BukkitTask overlayTask;
    private BukkitTask samplerTask;

    public MapStudio(JavaPlugin plugin, MapCatalog catalog, MapRegistry registry,
                     MapLifecycle lifecycle, Game game, Arena arena, LobbyService lobby,
                     MapConfigStore store, MapValidator validator) {
        this.plugin = plugin;
        this.catalog = catalog;
        this.registry = registry;
        this.lifecycle = lifecycle;
        this.game = game;
        this.arena = arena;
        this.lobby = lobby;
        this.store = store;
        this.validator = validator;
    }

    public JavaPlugin plugin() { return plugin; }
    public MapCatalog catalog() { return catalog; }
    public MapRegistry registry() { return registry; }
    public MapLifecycle lifecycle() { return lifecycle; }
    public Game game() { return game; }
    public Arena arena() { return arena; }
    public LobbyService lobby() { return lobby; }
    public MapConfigStore store() { return store; }
    public MapValidator validator() { return validator; }
    public AuthorSessions sessions() { return sessions; }

    public AuthorSession session(UUID player) {
        return sessions.get(player);
    }

    /**
     * Opens/replaces the admin's session for a map.
     *
     * @return null on success, or a user-facing conflict message when another online admin owns it
     */
    public String startSession(Player player, String mapId) {
        MapDefinition def = registry.get(mapId);
        if (def == null) return "Unknown map: " + mapId;
        // Session locations are read from the player's world, so the session may only be opened
        // for the active map while standing in that map's world (otherwise coordinates from the
        // lobby or another map would be written into this map's map.yml).
        if (!arena.definition().id().equalsIgnoreCase(mapId)) {
            return "Map '" + mapId + "' is not active; run /laststand maps visit " + mapId + " first.";
        }
        World expected = Bukkit.getWorld(def.worldName());
        if (expected == null || !player.getWorld().equals(expected)) {
            return "You must be inside '" + def.worldName() + "' to author '" + mapId
                    + "'; run /laststand maps visit " + mapId + " first.";
        }
        UUID id = player.getUniqueId();
        if (sessions.lockedByOtherOnline(mapId, id, owner -> {
            Player ownerPlayer = Bukkit.getPlayer(owner);
            return ownerPlayer != null && ownerPlayer.isOnline();
        })) {
            UUID owner = sessions.lockOwner(mapId);
            Player ownerPlayer = owner == null ? null : Bukkit.getPlayer(owner);
            String name = ownerPlayer == null ? "another admin" : ownerPlayer.getName();
            return "Map '" + mapId + "' is currently being authored by " + name
                    + ". Wait for them to run studio off, or coordinate.";
        }
        sessions.start(id, mapId);
        ensureOverlayTask();
        return null;
    }

    /** Ends the session and removes any studio wand from the player's inventory. */
    public void endSession(Player player) {
        sessions.end(player.getUniqueId());
        removeWands(player);
    }

    /** Quit cleanup: end the session and remove the wand before the inventory is saved. */
    public void endForQuit(Player player) {
        sessions.end(player.getUniqueId());
        removeWands(player);
    }

    /** Stores a wand corner for the player's active session. */
    public boolean setCorner(Player player, int corner, BlockPos pos) {
        AuthorSession session = sessions.get(player.getUniqueId());
        if (session == null) return false;
        if (corner == 1) session.setCorner1(pos);
        else session.setCorner2(pos);
        return true;
    }

    public void giveWandIfMissing(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (WandItems.isWand(item)) return;
        }
        player.getInventory().addItem(WandItems.create());
    }

    private static void removeWands(Player player) {
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getSize(); i++) {
            if (WandItems.isWand(inventory.getItem(i))) inventory.setItem(i, null);
        }
        if (WandItems.isWand(inventory.getItemInOffHand())) inventory.setItemInOffHand(null);
    }

    private void ensureOverlayTask() {
        if (overlayTask != null) return;
        overlayTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            // A match start closes every authoring session and reclaims its wand.
            if (game != null && game.match() != null && game.match().phase() != Match.Phase.LOBBY) {
                for (AuthorSession s : new ArrayList<>(sessions.all())) {
                    Player p = Bukkit.getPlayer(s.player());
                    if (p != null) {
                        p.sendMessage(net.kyori.adventure.text.Component.text(
                                "Map studio closed because a match started.")
                                .color(net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                        endSession(p);
                    } else {
                        sessions.end(s.player());
                    }
                }
            }
            if (sessions.all().isEmpty()) {
                overlayTask.cancel();
                overlayTask = null;
                return;
            }
            StudioOverlay.draw(this);
        }, 0L, OVERLAY_PERIOD_TICKS);
    }

    /** Starts walk-to-record sampling for the session and ensures the 2-tick sampler is running. */
    public void startRecording(AuthorSession session, String pathId) {
        session.startRecording(pathId);
        ensureSamplerTask();
    }

    private void ensureSamplerTask() {
        if (samplerTask != null) return;
        samplerTask = Bukkit.getScheduler().runTaskTimer(plugin, this::sampleRecordings,
                SAMPLER_PERIOD_TICKS, SAMPLER_PERIOD_TICKS);
    }

    /**
     * Main-thread sampler: iterates recording sessions and stores each online player's block
     * position when the {@link WaypointRecorder} rule accepts it. Samples are only taken in the
     * session map's own loaded world so a portal/dimension change can never poison a route with
     * foreign coordinates; the stop command still runs the authoritative bounds validation.
     */
    private void sampleRecordings() {
        boolean anyRecording = false;
        for (AuthorSession session : sessions.all()) {
            if (!session.recording()) continue;
            anyRecording = true;

            Player player = Bukkit.getPlayer(session.player());
            if (player == null || !player.isOnline()) continue;

            MapDefinition def = registry.get(session.mapId());
            World mapWorld = def == null ? null : Bukkit.getWorld(def.worldName());
            if (mapWorld == null || !player.getWorld().equals(mapWorld)) continue;

            var location = player.getLocation();
            BlockPos now = new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());
            List<BlockPos> samples = session.recordingSamples();
            BlockPos last = samples.isEmpty() ? null : samples.get(samples.size() - 1);
            if (!WaypointRecorder.shouldSample(last, now)) continue;

            if (samples.size() >= WaypointRecorder.SAMPLE_CAP) {
                if (!session.recordingCapNotified()) {
                    session.setRecordingCapNotified(true);
                    player.sendMessage(net.kyori.adventure.text.Component.text(
                                    "Route recording reached the sample cap (" + WaypointRecorder.SAMPLE_CAP
                                            + "). No more points will be sampled; run /laststand maps studio path stop "
                                            + "to simplify and save what was recorded, or path cancel to discard.")
                            .color(net.kyori.adventure.text.format.NamedTextColor.YELLOW));
                }
                continue;
            }
            session.addSample(now, WaypointRecorder.SAMPLE_CAP);
        }

        // Self-cancel when no session is recording; the next path record starts a fresh task.
        if (!anyRecording && samplerTask != null) {
            samplerTask.cancel();
            samplerTask = null;
        }
    }

    /**
     * Reads the current {@code map.yml}, applies a pure YAML transform, and saves through the
     * validated store. Does not reload the registry — callers invoke {@link #reloadDefinitions()}
     * after a successful save so command reporting stays explicit.
     */
    public MapConfigStore.SaveResult applyEdit(String id, UnaryOperator<String> transform) {
        java.io.File target = store.mapFile(id);
        if (!target.isFile()) {
            return MapConfigStore.SaveResult.failure("Map config not found: " + target);
        }
        String current;
        try {
            current = Files.readString(target.toPath(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return MapConfigStore.SaveResult.failure("Could not read map.yml: " + e.getMessage());
        }
        String edited;
        try {
            edited = transform.apply(current);
        } catch (IllegalArgumentException e) {
            return MapConfigStore.SaveResult.failure(e.getMessage() == null ? "Invalid edit" : e.getMessage());
        }
        return store.save(id, edited);
    }

    /** Reloads map definitions/config and refreshes gameplay services; returns the lifecycle status. */
    public String reloadDefinitions() {
        return lifecycle.reloadDefinitions();
    }

    /** A validated edit plus the registry reload status (null reload when the save was rejected). */
    public record WriteResult(MapConfigStore.SaveResult save, String reload) {
        public boolean saved() { return save != null && save.ok(); }
        public boolean activated() {
            return reload != null && reload.startsWith("Reloaded maps:");
        }
    }

    /** Applies an edit through the store and, on success, reloads definitions in one step. */
    public WriteResult write(String id, UnaryOperator<String> transform) {
        MapConfigStore.SaveResult result = applyEdit(id, transform);
        String reload = result.ok() ? reloadDefinitions() : null;
        return new WriteResult(result, reload);
    }

    /** Cancels studio tasks on plugin disable. */
    public void shutdown() {
        cancelTask(overlayTask);
        overlayTask = null;
        cancelTask(samplerTask);
        samplerTask = null;
        // Sessions are in-memory only and are discarded with the plugin instance.
    }

    private static void cancelTask(BukkitTask task) {
        if (task == null) return;
        try {
            task.cancel();
        } catch (RuntimeException ignored) {
            // Scheduler already gone during disable.
        }
    }
}
