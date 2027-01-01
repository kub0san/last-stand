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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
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

    public MapLifecycle(JavaPlugin plugin, Arena arena, ZombieSpawner zombies, Game game, StateStore store,
                        MapRegistry registry, MapWorldProvider worlds, AdvancementLockout lockout,
                        BuildPieces buildPieces, LobbyService lobby) {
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
    }

    public synchronized String activate(String requestedId) {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition next = registry.get(requestedId);
        if (next == null) return "Unknown map: " + requestedId;
        if (lobby.isLobbyWorld(next.worldName())) return "Lobby world cannot be activated as an arena map";

        MapDefinition oldDef = arena.definition();
        World oldWorld = arena.world();
        if (oldDef.id().equals(next.id()) && oldWorld != null && oldWorld.equals(Bukkit.getWorld(next.worldName()))) {
            return "Map already active: " + next.id();
        }

        // Preparation (no active runtime mutated yet).
        World nextWorld;
        Location destination;
        try {
            nextWorld = worlds.ensureWorld(next);
            destination = worlds.resolvePlayerSpawn(next, nextWorld);
        } catch (Exception e) {
            return "Could not activate " + next.id() + ": " + e.getMessage();
        }

        EvacResult evac = evacuate(new ArrayList<>(oldWorld.getPlayers()), destination);
        if (!evac.ok()) return "Map switch aborted: " + evac.error() + " (old map intact)";

        // Destructive teardown only after evacuation succeeded.
        try {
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
            return "Map switch failed after evacuation: " + e.getMessage()
                    + ". Players were moved to " + nextWorld.getName() + "." + recovery;
        }

        if (oldWorld != null && !oldWorld.equals(nextWorld) && !worlds.isProtected(oldWorld.getName())) {
            try {
                worlds.unloadWorld(oldWorld, true);
            } catch (Exception unloadError) {
                plugin.getLogger().warning("Could not unload old map world " + oldWorld.getName() + "; continuing on "
                        + nextWorld.getName() + ": " + unloadError.getMessage());
            }
        }
        return "Active map: " + next.id() + " (world " + nextWorld.getName() + ")";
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

    /** Restores active map to pristine source when available; otherwise performs soft reset. */
    public synchronized String regenerateActive() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition def = arena.definition();
        World oldWorld = arena.world();

        if (!worlds.hasPristine(def)) {
            teardownRuntime(oldWorld);
            sweepEntities(oldWorld, def);
            // Soft reset keeps the same world/placed objects, so the flush stays bound; the
            // chunk tickets were released by teardownRuntime and must be re-acquired.
            arena.holdChunks(plugin);
            return "Soft reset complete (no pristine world source found for " + def.id() + "; add maps/" + def.id() + "/world or pristine.zip for full restoration)";
        }

        Location evac;
        try {
            evac = lobby.spawn();
        } catch (IllegalStateException e) {
            return "Regeneration aborted: configured lobby world is not loaded";
        }
        World lobbyWorld = evac.getWorld();
        if (lobbyWorld.equals(oldWorld)) return "Regeneration aborted: lobby world cannot be the active map world";

        EvacResult evacResult = evacuate(new ArrayList<>(oldWorld.getPlayers()), evac);
        if (!evacResult.ok()) return "Regeneration aborted: " + evacResult.error() + " (old map intact)";

        // Unload before mutating runtime state. If unload fails, keep runtime intact.
        store.flush(oldWorld, arena.placed()); // disk snapshot only
        arena.releaseChunks(plugin);
        String name = oldWorld.getName();
        try {
            worlds.unloadWorld(oldWorld, false);
        } catch (Exception unloadError) {
            arena.holdChunks(plugin);
            return "Could not unload world " + name + " for regeneration (old map intact)";
        }

        // World is unloaded: clear in-memory runtime only (no world block operations).
        // Snapshot the placed-block record first: on a failed restore the old world still has
        // those blocks, so we must rebind with them tracked rather than erasing the evidence (#165).
        java.util.List<dev.laststand.core.BlockPos> placedBefore = arena.placed().all();
        clearRuntimeMemory();

        try {
            worlds.restoreFromPristine(def);
            World restored = worlds.ensureWorld(def);
            if (!worlds.hasSafePlayerSpawn(def, restored)) {
                throw new IllegalStateException("restored world has no safe surface for one of the configured player spawns near " + def.playerSpawn());
            }
            arena.bind(def, restored);
            arena.holdChunks(plugin);
            store.rebind(plugin, restored, arena.placed());
            // The world was replaced from pristine: airing the flushed placed-block coordinates
            // here would delete pristine terrain. Drop the leftover record without touching blocks.
            if (!store.forgetLeftoverBlocks()) {
                throw new IOException("Could not clear stale leftover-block record for " + restored.getName());
            }
            lockout.rebind(restored);
            worlds.commitRestore(def); // delete backup only after successful load/rebind (best effort)
            return "Regenerated map " + def.id() + " from pristine source (players were evacuated to " + lobbyWorld.getName() + ")";
        } catch (PristineRestore.RestoreRefusedException refused) {
            // Nothing on disk was modified: the old world is intact, so rebind runtime to it.
            try {
                restoreOldRuntime(def, placedBefore);
                return "Regeneration refused: " + refused.getMessage()
                        + " Players were evacuated to " + lobbyWorld.getName()
                        + "; the old map is active again.";
            } catch (Exception restoreErr) {
                plugin.getLogger().severe("Runtime restore failed after refused regeneration for "
                        + def.id() + ": " + restoreErr.getMessage());
                return "Regeneration refused and runtime restore failed: " + refused.getMessage()
                        + " / runtime: " + restoreErr.getMessage();
            }
        } catch (Exception e) {
            String detail = e.getMessage();
            try {
                worlds.rollbackRestore(def);
            } catch (Exception rb) {
                plugin.getLogger().severe("Regeneration rollback failed for " + def.id() + ": " + rb.getMessage());
                return "Regeneration failed and filesystem rollback failed: " + detail
                        + " / rollback: " + rb.getMessage() + " (backup kept at " + def.worldName() + ".restore_bak)";
            }
            try {
                restoreOldRuntime(def, placedBefore);
                return "Regeneration failed, rolled back to previous world: " + detail;
            } catch (Exception restoreErr) {
                plugin.getLogger().severe("Runtime restore failed after rollback for " + def.id() + ": " + restoreErr.getMessage());
                return "Regeneration failed; filesystem rolled back but runtime restore failed: " + detail
                        + " / runtime: " + restoreErr.getMessage();
            }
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
}
