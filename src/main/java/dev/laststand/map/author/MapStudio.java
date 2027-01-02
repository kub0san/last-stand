package dev.laststand.map.author;

import dev.laststand.arena.Arena;
import dev.laststand.game.Game;
import dev.laststand.game.LobbyService;
import dev.laststand.map.MapCatalog;
import dev.laststand.map.MapConfigStore;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapValidator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.function.UnaryOperator;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Command-facing facade for in-game map authoring ("Map Studio"): the single orchestration point
 * for validated edits, map visits/apply, per-admin sessions and (later) route recording and
 * world snapshots.
 *
 * <p>File safety lives in {@link MapConfigStore}; semantic checks in {@link MapValidator};
 * world activation/rebind in {@link MapLifecycle}. This class keeps only authoring-session state
 * and orchestrates those services.
 */
public final class MapStudio {

    private final JavaPlugin plugin;
    private final MapCatalog catalog;
    private final MapRegistry registry;
    private final MapLifecycle lifecycle;
    private final Game game;
    private final Arena arena;
    private final LobbyService lobby;
    private final MapConfigStore store;
    private final MapValidator validator;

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

    /**
     * Reads the current {@code map.yml}, applies a pure YAML transform, and saves through the
     * validated store. Does not reload the registry — callers invoke {@link #reloadDefinitions()}
     * after a successful save so the legacy edit commands can preserve their exact reporting.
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

    /** Cancels studio tasks and releases session state on plugin disable. */
    public void shutdown() {
        // Session/overlay/sampler tasks are registered here by later tasks and cancelled here.
    }
}
