package dev.laststand.map;

import dev.laststand.arena.Arena;
import dev.laststand.arena.BuildPieces;
import dev.laststand.game.AdvancementLockout;
import dev.laststand.game.Game;
import dev.laststand.game.LobbyService;
import dev.laststand.store.ConfigFiles;
import dev.laststand.store.StateStore;
import dev.laststand.zombie.ZombieSpawner;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Central map activation/reload/regeneration. All destructive steps happen after checked preparation. */
public final class MapLifecycle {
    private final JavaPlugin plugin;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final Game game;
    private final StateStore store;
    private final MapRegistry registry;
    private final MapWorldProvider worlds;
    private final AdvancementLockout lockout;
    private final BuildPieces buildPieces;
    private final LobbyService lobby;
    /** Runs pure filesystem staging work off the server thread; injectable for tests. */
    private final Executor fsExecutor;
    /** Runs Bukkit API work on the server main thread; injectable for tests. */
    private final Executor mainExecutor;
    /** Guards one map activation/regeneration at a time without holding a monitor across async hops. */
    private final AtomicBoolean operationInFlight = new AtomicBoolean();

    public MapLifecycle(JavaPlugin plugin, Arena arena, ZombieSpawner zombies, Game game, StateStore store,
                        MapRegistry registry, MapWorldProvider worlds, AdvancementLockout lockout,
                        BuildPieces buildPieces, LobbyService lobby) {
        this(plugin, arena, zombies, game, store, registry, worlds, lockout, buildPieces, lobby,
                task -> Bukkit.getScheduler().runTaskAsynchronously(plugin, task),
                task -> Bukkit.getScheduler().runTask(plugin, task));
    }

    /** Test/alternative-scheduler constructor: {@code fsExecutor} must run work off the main thread. */
    public MapLifecycle(JavaPlugin plugin, Arena arena, ZombieSpawner zombies, Game game, StateStore store,
                        MapRegistry registry, MapWorldProvider worlds, AdvancementLockout lockout,
                        BuildPieces buildPieces, LobbyService lobby, Executor fsExecutor, Executor mainExecutor) {
        this.plugin = plugin;
        this.arena = arena;
        this.zombies = zombies;
        this.game = game;
        this.store = store;
        this.registry = registry;
        this.worlds = worlds;
        this.lockout = lockout;
        this.buildPieces = buildPieces;
        this.lobby = lobby;
        this.fsExecutor = fsExecutor;
        this.mainExecutor = mainExecutor;
    }

    /** Whether a map activation/regeneration is currently running in the background. */
    public boolean isMapOperationInProgress() { return operationInFlight.get(); }

    /**
     * Activates a map without running filesystem staging on the server thread (#132).
     * Validation runs synchronously; when validation rejects the request its message is
     * delivered through {@code callback} immediately (on the current main thread) and the
     * return value is {@code null}. Otherwise the pristine-source staging runs on the
     * filesystem executor, everything Bukkit-facing (world creation, evacuation, teardown,
     * rebinds, config persist) runs on the main thread, and the final result string is
     * delivered through {@code callback} on the main thread. Returns an immediate
     * acknowledgement to send now, or {@code null} when the callback already reported the
     * outcome synchronously.
     */
    public String activate(String requestedId, Consumer<String> callback) {
        if (!operationInFlight.compareAndSet(false, true)) {
            return "Map switch already in progress; wait for it to finish";
        }
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return reportNow(callback, "Stop the match first");
        }
        MapDefinition next = registry.get(requestedId);
        if (next == null) return reportNow(callback, "Unknown map: " + requestedId);
        if (lobby.isLobbyWorld(next.worldName())) {
            return reportNow(callback, "Lobby world cannot be activated as an arena map");
        }
        MapDefinition oldDef = arena.definition();
        World oldWorld = arena.world();
        if (oldDef.id().equals(next.id()) && oldWorld != null && oldWorld.equals(Bukkit.getWorld(next.worldName()))) {
            return reportNow(callback, "Map already active: " + next.id());
        }

        fsExecutor.execute(() -> {
            long stagingStart = System.currentTimeMillis();
            try {
                worlds.stagePristine(next);
            } catch (Exception e) {
                plugin.getLogger().warning("Could not stage world source for map " + next.id()
                        + ": " + e.getMessage());
                mainExecutor.execute(() -> {
                    report(callback, "Could not activate " + next.id() + ": " + e.getMessage());
                });
                return;
            }
            stageLog("activate " + next.id(), "stage-pristine-source", stagingStart);
            mainExecutor.execute(() -> finishActivation(next, oldDef, oldWorld, callback));
        });
        return "Map switch to " + next.id() + " started; a follow-up message reports the result";
    }

    /**
     * Synchronous activation for setup flows that already run on the main thread and need the
     * outcome inline: pre-stages the pristine source on the calling thread, then runs the same
     * main-thread activation path as {@link #activate(String, Consumer)}.
     */
    public String activateSync(String requestedId) {
        if (!operationInFlight.compareAndSet(false, true)) {
            return "Map switch already in progress; wait for it to finish";
        }
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            operationInFlight.set(false);
            return "Stop the match first";
        }
        MapDefinition next = registry.get(requestedId);
        if (next == null) {
            operationInFlight.set(false);
            return "Unknown map: " + requestedId;
        }
        if (lobby.isLobbyWorld(next.worldName())) {
            operationInFlight.set(false);
            return "Lobby world cannot be activated as an arena map";
        }
        MapDefinition oldDef = arena.definition();
        World oldWorld = arena.world();
        if (oldDef.id().equals(next.id()) && oldWorld != null && oldWorld.equals(Bukkit.getWorld(next.worldName()))) {
            operationInFlight.set(false);
            return "Map already active: " + next.id();
        }
        try {
            worlds.stagePristine(next);
        } catch (Exception e) {
            operationInFlight.set(false);
            return "Could not activate " + next.id() + ": " + e.getMessage();
        }
        String[] outcome = new String[1];
        finishActivation(next, oldDef, oldWorld, result -> outcome[0] = result);
        return outcome[0];
    }

    /**
     * Admin authoring visit: activates the map when needed (normal activation already evacuates
     * players standing in the old arena world to the new spawn) and ensures the requesting admin
     * reaches a safe spawn in the target world — including when they started in the lobby and were
     * not part of that evacuation. Lobby-phase only. The terminal activation result is forwarded to
     * {@code callback}; returns an immediate acknowledgement, or null when the callback already
     * carries a synchronous rejection (mirrors {@link #activate}).
     */
    public String visit(Player player, String requestedId, Consumer<String> callback) {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return "Stop the match first";
        }
        MapDefinition def = registry.get(requestedId);
        if (def == null) return "Unknown map: " + requestedId;
        World loaded = Bukkit.getWorld(def.worldName());
        if (arena.definition().id().equals(def.id()) && loaded != null) {
            teleportToAuthorSpawn(player, def, loaded);
            return "Visiting map " + def.id() + " (" + loaded.getName() + ")";
        }
        return activate(def.id(), result -> {
            if (result.startsWith("Active map:") || result.startsWith("Map already active:")) {
                World w = Bukkit.getWorld(def.worldName());
                if (w != null && player.isOnline()) teleportToAuthorSpawn(player, def, w);
            }
            if (callback != null) callback.accept(result);
        });
    }

    /** Teleports an authoring admin to the first resolved player spawn, with a core-vantage fallback. */
    private void teleportToAuthorSpawn(Player player, MapDefinition def, World world) {
        try {
            Location loc = null;
            try {
                var spawns = MapWorldSupport.resolvePlayerSpawns(def, world);
                if (!spawns.isEmpty()) loc = spawns.get(0);
            } catch (RuntimeException ignored) {
                // No safe surface yet (e.g. pre-starter world): fall through to the core vantage point.
            }
            if (loc == null) {
                loc = new Location(world, def.core().x() + 0.5, def.core().y() + 2.0, def.core().z() + 0.5);
            }
            world.getChunkAt(loc);
            player.teleport(loc);
        } catch (RuntimeException e) {
            // Runs on the scheduler outside the command dispatcher's catch; log instead of failing the callback.
            plugin.getLogger().warning("Could not teleport authoring player " + player.getName()
                    + " into " + def.id() + ": " + e.getMessage());
        }
    }

    /** Main-thread continuation of {@link #activate}: world creation, evacuation, teardown, commit. */
    private void finishActivation(MapDefinition next, MapDefinition oldDef, World oldWorld, Consumer<String> callback) {
        World nextWorld;
        Location destination;
        try {
            long createStart = System.currentTimeMillis();
            nextWorld = worlds.ensureWorld(next);
            destination = worlds.resolvePlayerSpawn(next, nextWorld);
            stageLog("activate " + next.id(), "world-create", createStart);
        } catch (Exception e) {
            report(callback, "Could not activate " + next.id() + ": " + e.getMessage());
            return;
        }

        long evacStart = System.currentTimeMillis();
        EvacResult evac = evacuate(new ArrayList<>(oldWorld.getPlayers()), destination);
        stageLog("activate " + next.id(), "evacuate", evacStart);
        if (!evac.ok()) {
            report(callback, "Map switch aborted: " + evac.error() + " (old map intact)");
            return;
        }

        // Destructive teardown only after evacuation succeeded.
        try {
            long teardownStart = System.currentTimeMillis();
            teardownRuntime(oldWorld);
            // Sweep loot/entity debris before unloading with save=true: otherwise dropped items
            // reappear (frozen until chunk load) the next time this map is activated (#192).
            sweepEntities(oldWorld, oldDef);
            arena.bind(next, nextWorld);
            arena.holdChunks(plugin);
            store.rebind(plugin, nextWorld, arena.placed());
            if (!store.clearLeftoverBlocks(nextWorld)) {
                throw new IOException("Could not persist leftover-block cleanup for " + nextWorld.getName());
            }
            lockout.rebind(nextWorld);
            String oldActive = plugin.getConfig().getString("active-map");
            registry.setActiveId(next.id());
            plugin.getConfig().set("active-map", next.id());
            try {
                persistConfig();
            } catch (IOException saveErr) {
                // Paper's JavaPlugin.saveConfig() swallows IOException internally; we write
                // explicitly so a config write failure really rolls the activation back.
                registry.setActiveId(oldDef.id());
                plugin.getConfig().set("active-map", oldActive);
                throw saveErr;
            }
            stageLog("activate " + next.id(), "teardown+rebind+commit", teardownStart);
        } catch (Exception e) {
            // Teardown already happened; full old runtime (match/zombies/placed blocks) cannot be restored.
            String recovery = "";
            // Release the half-activated target's chunk tickets while the arena is still bound to
            // it (bind happens before holdChunks). Without this every failed switch leaked permanent
            // tickets on the target world (#135). Safe if the failure preceded bind: release is an
            // idempotent remove of the same ticket set, and rebindRuntime re-holds the old world.
            try {
                arena.releaseChunks(plugin);
            } catch (Exception releaseErr) {
                plugin.getLogger().warning("Could not release chunk tickets after failed activation: "
                        + releaseErr.getMessage());
            }
            try {
                rebindRuntime(oldDef);
                recovery = " Runtime rebound to old world " + oldDef.id() + " (match/placed state was reset).";
            } catch (Exception rebindErr) {
                recovery = " Runtime rebind also failed: " + rebindErr.getMessage();
            }
            report(callback, "Map switch failed after evacuation: " + e.getMessage()
                    + ". Players were moved to " + nextWorld.getName() + "." + recovery);
            return;
        }

        long unloadStart = System.currentTimeMillis();
        if (oldWorld != null && !oldWorld.equals(nextWorld) && !worlds.isProtected(oldWorld.getName())) {
            try {
                worlds.unloadWorld(oldWorld, true);
            } catch (Exception unloadError) {
                plugin.getLogger().warning("Could not unload old map world " + oldWorld.getName() + "; continuing on "
                        + nextWorld.getName() + ": " + unloadError.getMessage());
            }
        }
        stageLog("activate " + next.id(), "unload-old-world", unloadStart);
        report(callback, "Active map: " + next.id() + " (world " + nextWorld.getName() + ")");
    }

    public synchronized String reloadDefinitions() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        String current = arena.definition().id();
        YamlConfiguration disk = YamlConfiguration.loadConfiguration(new File(plugin.getDataFolder(), "config.yml"));
        String kept = registry.reloadKeepingActive(disk, current);
        if (kept == null) {
            return "Reload rejected: active runtime map '" + current + "' is no longer valid; fix maps and try again";
        }
        plugin.reloadConfig();
        // Propagate the reloaded values to the gameplay/HUD/perk/utility services; constructor-time
        // snapshots otherwise stayed stale until restart (#118). Lobby-gated, so no match is running.
        game.reloadConfig();
        // Respect an admin's active-map edit in config.yml: only adopt the running map id when
        // disk names nothing or an unknown map. (Used to unconditionally overwrite disk with
        // the running id, silently discarding edits between reloads.)
        String diskActive = disk.getString("active-map");
        String active = (diskActive != null && !diskActive.isBlank() && registry.get(diskActive) != null)
                ? MapIds.normalize(diskActive)
                : kept;
        plugin.getConfig().set("active-map", active);
        try {
            persistConfig();
        } catch (IOException saveErr) {
            return "Reload failed: active-map could not be persisted: " + saveErr.getMessage();
        }
        return "Reloaded maps: " + registry.all().size()
                + "; gameplay, HUD, perk, utility and spawn settings refreshed"
                + " (resource-pack/model hosting changes still need a restart). Active runtime map: " + current;
    }

    /**
     * Explicit edit → test step for Map Studio: reloads definitions/config from disk, then rebinds
     * the live lobby {@link Arena} to the freshly loaded definition of the currently active map
     * <em>without</em> unloading its world. {@link #reloadDefinitions()} alone only refreshes the
     * registry; the arena keeps its bound definition until this rebind. Lobby-phase only.
     */
    public synchronized String applyDefinition() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        if (operationInFlight.get()) return "Map switch or regeneration in progress; wait for it to finish";
        // Capture the bound def BEFORE reload: reloadDefinitions intentionally adopts a disk-edited
        // active-map, and apply must rebind the world the players are physically standing in (S1).
        MapDefinition oldDef = arena.definition();
        String boundId = oldDef.id();
        String reload = reloadDefinitions();
        if (!reload.startsWith("Reloaded maps:")) return reload;
        MapDefinition fresh = registry.get(boundId);
        if (fresh == null) {
            return "Reloaded maps but the bound map '" + boundId + "' is missing; select a valid map";
        }
        try {
            // Release tickets around the OLD def coordinates while it is still bound, then rebind
            // (which holds tickets at the new coordinates); otherwise moved core/group chunks leak.
            arena.releaseChunks(plugin);
            rebindRuntime(fresh);
        } catch (RuntimeException e) {
            // Roll back to the previously bound definition and its chunk tickets, mirroring
            // finishActivation's recovery path so a failed apply never leaves a half-bound arena.
            String recovery;
            try {
                arena.releaseChunks(plugin);
                rebindRuntime(oldDef);
                recovery = " Runtime rebound to " + oldDef.id() + ".";
            } catch (RuntimeException rollbackError) {
                plugin.getLogger().warning("applyDefinition rollback failed: " + rollbackError.getMessage());
                recovery = " Rebind to the old definition also failed: " + rollbackError.getMessage();
            }
            plugin.getLogger().warning("applyDefinition rebind failed: " + e.getMessage());
            return "Definition reloaded but rebinding the arena failed: " + e.getMessage() + recovery;
        }
        return "Applied map definition: " + fresh.id() + " — the test world now uses the edited map.yml";
    }

    /**
     * Restores active map to pristine source when available; otherwise performs soft reset.
     * Runs as a three-phase choreography off the server thread (#132): MAIN (evacuate, flush,
     * unload) → filesystem executor ({@link MapWorldProvider#restoreFromPristine}, pure FS) →
     * MAIN (world creation, rebinds, commit). The soft reset path needs no filesystem work and
     * completes synchronously. Validation rejects are delivered through {@code callback}
     * immediately; otherwise the final result is delivered through {@code callback} on the main
     * thread and the return value is an immediate acknowledgement, or {@code null} when the
     * callback already reported the outcome synchronously.
     */
    public String regenerateActive(Consumer<String> callback) {
        if (!operationInFlight.compareAndSet(false, true)) {
            return "Map regeneration already in progress; wait for it to finish";
        }
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return reportNow(callback, "Stop the match first");
        }
        MapDefinition def = arena.definition();

        if (!worlds.hasPristine(def)) {
            teardownRuntime(arena.world());
            sweepEntities(arena.world(), def);
            // Soft reset keeps the same world/placed objects, so the flush stays bound; the
            // chunk tickets were released by teardownRuntime and must be re-acquired.
            arena.holdChunks(plugin);
            return reportNow(callback, "Soft reset complete (no pristine world source found for " + def.id()
                    + "; add maps/" + def.id() + "/world or pristine.zip for full restoration)");
        }

        Location evac;
        try {
            evac = lobby.spawn();
        } catch (IllegalStateException e) {
            return reportNow(callback, "Regeneration aborted: configured lobby world is not loaded");
        }
        World lobbyWorld = evac.getWorld();
        World oldWorld = arena.world();
        if (lobbyWorld.equals(oldWorld)) {
            return reportNow(callback, "Regeneration aborted: lobby world cannot be the active map world");
        }

        mainExecutor.execute(() -> {
            RegenerationContext state = beginRegeneration(def, oldWorld, evac, callback);
            if (state == null) return; // failed before any disk mutation; callback already reported
            fsExecutor.execute(() -> restorePristine(def, state, callback));
        });
        return "Regeneration of map " + def.id() + " started; a follow-up message reports the result";
    }

    /**
     * Main phase 1: evacuate players, flush state, unload the world, snapshot the placed-block
     * record and clear in-memory runtime. Returns the context for the async phases, or
     * {@code null} after reporting an abort (old map intact).
     */
    private RegenerationContext beginRegeneration(MapDefinition def, World oldWorld, Location evacDestination,
                                                  Consumer<String> callback) {
        long evacStart = System.currentTimeMillis();
        EvacResult evacResult = evacuate(new ArrayList<>(oldWorld.getPlayers()), evacDestination);
        stageLog("regenerate " + def.id(), "evacuate", evacStart);
        if (!evacResult.ok()) {
            report(callback, "Regeneration aborted: " + evacResult.error() + " (old map intact)");
            return null;
        }

        // Unload before mutating runtime state. If unload fails, keep runtime intact.
        long unloadStart = System.currentTimeMillis();
        store.flush(oldWorld, arena.placed()); // disk snapshot only
        arena.releaseChunks(plugin);
        String name = oldWorld.getName();
        try {
            worlds.unloadWorld(oldWorld, false);
        } catch (Exception unloadError) {
            arena.holdChunks(plugin);
            report(callback, "Could not unload world " + name + " for regeneration (old map intact)");
            return null;
        }
        stageLog("regenerate " + def.id(), "flush+unload", unloadStart);

        // World is unloaded: clear in-memory runtime only (no world block operations).
        // Snapshot the placed-block record first: on a failed restore the old world still has
        // those blocks, so we must rebind with them tracked rather than erasing the evidence (#165).
        java.util.List<dev.laststand.core.BlockPos> placedBefore = arena.placed().all();
        clearRuntimeMemory();
        return new RegenerationContext(evacDestination.getWorld().getName(), placedBefore);
    }

    /**
     * Async phase: the pristine restore transaction (stage/copy/unzip/move/backup/promote), pure
     * filesystem work. Refusals hop straight back to main (nothing on disk changed); other
     * failures roll back on this executor before the main-thread runtime restore.
     */
    private void restorePristine(MapDefinition def, RegenerationContext state, Consumer<String> callback) {
        long restoreStart = System.currentTimeMillis();
        try {
            worlds.restoreFromPristine(def);
        } catch (PristineRestore.RestoreRefusedException refused) {
            // Nothing on disk was modified: the old world is intact, so rebind runtime to it.
            mainExecutor.execute(() -> finishRefusedRegeneration(def, state, refused, callback));
            return;
        } catch (Exception e) {
            runRollbackThenReport(def, state, e.getMessage(), callback);
            return;
        }
        stageLog("regenerate " + def.id(), "stage/copy/promote", restoreStart);
        mainExecutor.execute(() -> finishRegeneration(def, state, callback));
    }

    /** Runs {@link MapWorldProvider#rollbackRestore} (pure FS) on this executor, then hops to main to report. */
    private void runRollbackThenReport(MapDefinition def, RegenerationContext state, String detail,
                                       Consumer<String> callback) {
        long rollbackStart = System.currentTimeMillis();
        String rollbackError = null;
        try {
            worlds.rollbackRestore(def);
        } catch (Exception rb) {
            rollbackError = rb.getMessage();
        }
        if (rollbackError == null) {
            stageLog("regenerate " + def.id(), "rollback", rollbackStart);
        } else {
            plugin.getLogger().severe("Regeneration rollback failed for " + def.id() + ": " + rollbackError);
        }
        String rollbackDetail = rollbackError;
        mainExecutor.execute(() -> finishRolledBackRegeneration(def, state, detail, rollbackDetail, callback));
    }

    /** Main phase 3 after a successful restore: world creation, rebinds and backup commit. */
    private void finishRegeneration(MapDefinition def, RegenerationContext state, Consumer<String> callback) {
        try {
            long createStart = System.currentTimeMillis();
            World restored = worlds.ensureWorld(def);
            if (!worlds.hasSafePlayerSpawn(def, restored)) {
                throw new IllegalStateException("restored world has no safe surface for one of the configured player spawns near " + def.playerSpawn());
            }
            stageLog("regenerate " + def.id(), "world-create", createStart);
            long rebindStart = System.currentTimeMillis();
            arena.bind(def, restored);
            arena.holdChunks(plugin);
            store.rebind(plugin, restored, arena.placed());
            // The world was replaced from pristine: airing the flushed placed-block coordinates
            // here would delete pristine terrain. Drop the leftover record without touching blocks.
            if (!store.forgetLeftoverBlocks()) {
                throw new IOException("Could not clear stale leftover-block record for " + restored.getName());
            }
            lockout.rebind(restored);
            stageLog("regenerate " + def.id(), "rebind", rebindStart);
            long commitStart = System.currentTimeMillis();
            worlds.commitRestore(def); // delete backup only after successful load/rebind (best effort)
            stageLog("regenerate " + def.id(), "commit", commitStart);
            report(callback, "Regenerated map " + def.id() + " from pristine source (players were evacuated to "
                    + state.lobbyWorldName() + ")");
        } catch (Exception e) {
            runRollbackThenReport(def, state, e.getMessage(), callback);
        }
    }

    /** Main-thread continuation after a refused restore: rebind the intact old world. */
    private void finishRefusedRegeneration(MapDefinition def, RegenerationContext state,
                                           PristineRestore.RestoreRefusedException refused, Consumer<String> callback) {
        try {
            restoreOldRuntime(def, state.placedBefore());
            report(callback, "Regeneration refused: " + refused.getMessage()
                    + " Players were evacuated to " + state.lobbyWorldName()
                    + "; the old map is active again.");
        } catch (Exception restoreErr) {
            plugin.getLogger().severe("Runtime restore failed after refused regeneration for "
                    + def.id() + ": " + restoreErr.getMessage());
            report(callback, "Regeneration refused and runtime restore failed: " + refused.getMessage()
                    + " / runtime: " + restoreErr.getMessage());
        }
    }

    /** Main-thread continuation after a failed-and-rolled-back restore: rebind the old world. */
    private void finishRolledBackRegeneration(MapDefinition def, RegenerationContext state, String detail,
                                              String rollbackError, Consumer<String> callback) {
        if (rollbackError != null) {
            report(callback, "Regeneration failed and filesystem rollback failed: " + detail
                    + " / rollback: " + rollbackError + " (backup kept at " + def.worldName() + ".restore_bak)");
            return;
        }
        try {
            restoreOldRuntime(def, state.placedBefore());
            report(callback, "Regeneration failed, rolled back to previous world: " + detail);
        } catch (Exception restoreErr) {
            plugin.getLogger().severe("Runtime restore failed after rollback for " + def.id() + ": " + restoreErr.getMessage());
            report(callback, "Regeneration failed; filesystem rolled back but runtime restore failed: " + detail
                    + " / runtime: " + restoreErr.getMessage());
        }
    }

    private void teardownRuntime(World world) {
        game.stop();
        zombies.clear();
        arena.removePlaced();
        buildPieces.clearAll();
        store.flush(world, arena.placed());
        arena.releaseChunks(plugin);
    }

    private void clearRuntimeMemory() {
        // World already unloaded: avoid any block/entity operations against it (#169).
        arena.discardPlaced(); // placed AND bypass-restore records: Game.stop()/removePlaced() must touch no world blocks
        // Drop zombie bookkeeping and cancel tasks without calling Entity#remove or BetterModel
        // despawns against the unloaded world.
        zombies.clearMemoryOnly();
        // Isolate each remaining stage: one BetterModel/service throw must not abort regeneration.
        try {
            game.stop();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Match runtime reset during world-unloaded regeneration failed: " + e);
        }
        try {
            buildPieces.clearAll();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("Build preview cleanup during world-unloaded regeneration failed: " + e);
        }
    }

    private void rebindRuntime(MapDefinition def) {
        World old = worlds.ensureWorld(def);
        arena.bind(def, old);
        arena.holdChunks(plugin);
        store.rebind(plugin, old, arena.placed());
        lockout.rebind(old);
    }

    private void restoreOldRuntime(MapDefinition def, java.util.List<dev.laststand.core.BlockPos> placedBefore) {
        World old = worlds.ensureWorld(def);
        arena.bind(def, old);
        // The old world was unloaded with save=false, so its placed blocks are still physically
        // there; re-track them so break/removePlaced and the periodic flush stay consistent (#165).
        placedBefore.forEach(arena.placed()::add);
        arena.holdChunks(plugin);
        store.rebind(plugin, old, arena.placed());
        lockout.rebind(old);
    }

    /** Checks every teleport and verifies destination world/position; rolls back all moved players on failure. */
    private EvacResult evacuate(java.util.List<Player> players, Location destination) {
        Map<Player, Location> moved = new LinkedHashMap<>();
        for (Player p : players) {
            try {
                Location before = p.getLocation().clone();
                moved.put(p, before); // track before teleport so a partial transfer can be rolled back
                boolean teleported = p.teleport(destination);
                if (!arrived(p, destination)) {
                    String actual = safeDescribe(p);
                    String rollbackDetail = rollbackEvac(moved);
                    return EvacResult.fail("could not evacuate player " + p.getName()
                            + " (teleport=" + teleported + ", expected=" + describe(destination)
                            + ", actual=" + actual + ")" + rollbackDetail);
                }
            } catch (Exception e) {
                plugin.getLogger().warning("Evacuation failed for " + p.getName() + ": " + e.getMessage());
                String rollbackDetail = rollbackEvac(moved);
                return EvacResult.fail("could not evacuate player " + p.getName()
                        + ": " + e.getMessage() + rollbackDetail);
            }
        }
        return EvacResult.success();
    }

    private String rollbackEvac(Map<Player, Location> moved) {
        java.util.List<Map.Entry<Player, Location>> entries = new ArrayList<>(moved.entrySet());
        java.util.Collections.reverse(entries);
        java.util.List<String> failures = new ArrayList<>();
        for (Map.Entry<Player, Location> e : entries) {
            Player p = e.getKey();
            Location target = e.getValue();
            try {
                boolean ok = p.teleport(target);
                if (!arrived(p, target)) {
                    String msg = p.getName() + " expected=" + describe(target) + " actual=" + safeDescribe(p)
                            + " teleport=" + ok;
                    plugin.getLogger().warning("Could not roll back evacuation for " + msg);
                    failures.add(msg);
                }
            } catch (Exception ex) {
                String msg = p.getName() + " expected=" + describe(target) + " actual=" + safeDescribe(p)
                        + " err=" + ex.getMessage();
                plugin.getLogger().warning("Could not roll back evacuation for " + msg);
                failures.add(msg);
            }
        }
        return failures.isEmpty() ? "" : "; rollback incomplete: " + String.join(", ", failures);
    }

    private static String safeDescribe(Player p) {
        try {
            return describe(p.getLocation());
        } catch (Exception e) {
            return "<unknown:" + e.getMessage() + ">";
        }
    }

    private static boolean arrived(Player p, Location expected) {
        if (expected == null || expected.getWorld() == null) return false;
        Location now = p.getLocation();
        if (now.getWorld() == null || !now.getWorld().equals(expected.getWorld())) return false;
        return now.distanceSquared(expected) < 1.0E-4;
    }

    private static String describe(Location loc) {
        if (loc == null) return "null";
        String world = loc.getWorld() == null ? "null" : loc.getWorld().getName();
        return world + "(" + loc.getX() + "," + loc.getY() + "," + loc.getZ() + ")";
    }

    private void sweepEntities(World world, MapDefinition def) {
        var b = def.bounds();
        var box = new org.bukkit.util.BoundingBox(b.min().x(), b.min().y(), b.min().z(), b.max().x() + 1, b.max().y() + 1, b.max().z() + 1);
        for (var e : world.getNearbyEntities(box)) {
            if (e instanceof Player) continue;
            if (e instanceof org.bukkit.entity.Item || e instanceof org.bukkit.entity.ExperienceOrb
                    || e instanceof org.bukkit.entity.Projectile || e instanceof org.bukkit.entity.TNTPrimed
                    || e instanceof org.bukkit.entity.FallingBlock || e instanceof org.bukkit.entity.AreaEffectCloud
                    || e instanceof org.bukkit.entity.EvokerFangs) e.remove();
        }
    }

    /**
     * Writes config.yml explicitly so an IOException surfaces instead of being swallowed by
     * JavaPlugin.saveConfig() (which logs internally and returns normally).
     */
    private void persistConfig() throws IOException {
        ConfigFiles.persist(plugin);
    }

    /**
     * Unloads, deletes and freshly regenerates the active map world (generated maps rebuild their
     * structure). Used by /laststand setup --reset while the runtime is running. Mirrors the
     * regeneration rebind path: the old world is only deleted after every player was evacuated.
     */
    public synchronized String rebuildActiveWorld() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition def = arena.definition();
        World oldWorld = arena.world();
        Location evac;
        try {
            evac = lobby.spawn();
        } catch (IllegalStateException e) {
            return "Rebuild aborted: configured lobby world is not loaded";
        }
        if (evac.getWorld().equals(oldWorld)) return "Rebuild aborted: lobby world cannot be the active map world";

        EvacResult evacResult = evacuate(new ArrayList<>(oldWorld.getPlayers()), evac);
        if (!evacResult.ok()) return "Rebuild aborted: " + evacResult.error() + " (old map intact)";

        store.flush(oldWorld, arena.placed()); // disk snapshot only
        arena.releaseChunks(plugin);
        String name = oldWorld.getName();
        Path folder = oldWorld.getWorldFolder().toPath().toAbsolutePath().normalize();
        try {
            worlds.unloadWorld(oldWorld, false);
        } catch (Exception unloadError) {
            arena.holdChunks(plugin);
            return "Could not unload world " + name + " for rebuild (old map intact)";
        }
        try {
            if (!MapWorldSupport.hasMarker(folder)) {
                throw new IllegalStateException("world folder has no Last Stand ownership marker");
            }
            MapWorldSupport.deleteFolder(folder);
        } catch (Exception deleteErr) {
            // World is unloaded but still on disk: reload and rebind so the server stays playable.
            try {
                rebindRuntime(def);
                return "Rebuild aborted: could not delete world folder " + folder + ": " + deleteErr.getMessage();
            } catch (Exception rebindErr) {
                plugin.getLogger().severe("Rebuild abort failed for " + def.id() + ": " + rebindErr.getMessage());
                return "Rebuild aborted and runtime rebind failed: " + deleteErr.getMessage()
                        + " / runtime: " + rebindErr.getMessage();
            }
        }
        clearRuntimeMemory();
        try {
            World restored = worlds.ensureWorld(def); // folder gone: fresh void world with the map structure
            if (!worlds.hasSafePlayerSpawn(def, restored)) {
                throw new IllegalStateException("rebuilt world has no safe surface for one of the configured player spawns near "
                        + def.playerSpawn());
            }
            arena.bind(def, restored);
            arena.holdChunks(plugin);
            store.rebind(plugin, restored, arena.placed());
            if (!store.forgetLeftoverBlocks()) {
                throw new IOException("Could not clear stale leftover-block record for " + restored.getName());
            }
            lockout.rebind(restored);
            return "Rebuilt map " + def.id() + " (fresh world generated, players were evacuated to " + evac.getWorld().getName() + ")";
        } catch (Exception e) {
            plugin.getLogger().severe("Map rebuild failed for " + def.id() + " after deleting the old world: " + e.getMessage());
            return "Map rebuild failed after deleting the old world: " + e.getMessage()
                    + ". Run /laststand setup to recover.";
        }
    }

    private record EvacResult(boolean ok, String error) {
        static EvacResult success() { return new EvacResult(true, null); }
        static EvacResult fail(String error) { return new EvacResult(false, error); }
    }

    /** State captured on the main thread before the async pristine-restore phases run. */
    private record RegenerationContext(String lobbyWorldName,
                                       java.util.List<dev.laststand.core.BlockPos> placedBefore) {}

    /**
     * Delivers a synchronous outcome: releases the in-flight flag and reports the message
     * through {@code callback} on the current (main) thread. Returns {@code null} so callers
     * can return it as "no immediate acknowledgement" to the command layer.
     */
    private String reportNow(Consumer<String> callback, String message) {
        operationInFlight.set(false);
        callback.accept(message);
        return null;
    }

    /** Terminal async outcome: releases the in-flight flag on the thread that finished the operation. */
    private void report(Consumer<String> callback, String message) {
        operationInFlight.set(false);
        callback.accept(message);
    }

    /** Logs the elapsed milliseconds of one named choreography stage (watchdog diagnosis, #132). */
    private void stageLog(String operation, String stage, long stageStartMs) {
        plugin.getLogger().info(operation + " stage '" + stage + "' took "
                + (System.currentTimeMillis() - stageStartMs) + " ms");
    }
}
