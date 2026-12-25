package dev.laststand.map;

import dev.laststand.arena.Arena;
import dev.laststand.arena.BuildPieces;
import dev.laststand.game.AdvancementLockout;
import dev.laststand.game.Game;
import dev.laststand.store.StateStore;
import dev.laststand.zombie.ZombieSpawner;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Central map activation/switch. Owns the runtime transition; commands only call it. */
public final class MapLifecycle {
    private final JavaPlugin plugin;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final Game game;
    private final StateStore store;
    private final MapRegistry registry;
    private final MapWorldManager worlds;
    private final AdvancementLockout lockout;
    private final BuildPieces buildPieces;

    public MapLifecycle(JavaPlugin plugin, Arena arena, ZombieSpawner zombies, Game game, StateStore store,
                        MapRegistry registry, MapWorldManager worlds, AdvancementLockout lockout,
                        BuildPieces buildPieces) {
        this.plugin = plugin;
        this.arena = arena;
        this.zombies = zombies;
        this.game = game;
        this.store = store;
        this.registry = registry;
        this.worlds = worlds;
        this.lockout = lockout;
        this.buildPieces = buildPieces;
    }

    public synchronized String activate(String requestedId) {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return "Stop the match first";
        }
        MapDefinition next = registry.get(requestedId);
        if (next == null) return "Unknown map: " + requestedId;

        MapDefinition oldDef = arena.definition();
        World oldWorld = arena.world();
        if (oldDef.id().equals(next.id()) && oldWorld != null && oldWorld.equals(Bukkit.getWorld(next.worldName()))) {
            return "Map already active: " + next.id();
        }

        // Ensure/load destination first (fail before touching active state).
        World nextWorld;
        try {
            nextWorld = worlds.ensureWorld(next);
        } catch (Exception e) {
            return "Could not load world for " + next.id() + ": " + e.getMessage();
        }
        if (!worlds.hasSafePlayerSpawn(next, nextWorld)) {
            return "Map " + next.id() + " has no safe player spawn near " + next.playerSpawn() + "; fix player-spawns in map.yml or import a valid world";
        }

        // Stop/clear runtime state bound to the old map.
        game.stop();
        zombies.clear();
        arena.removePlaced();
        buildPieces.clearAll();
        store.flush(oldWorld, arena.placed());
        arena.releaseChunks(plugin);

        // Evacuate players from old world to the new map spawn (checked).
        org.bukkit.Location destination = worlds.resolvePlayerSpawn(next, nextWorld);
        for (Player p : new java.util.ArrayList<>(oldWorld.getPlayers())) {
            if (!p.teleport(destination)) {
                return "Map switch aborted: could not evacuate player " + p.getName() + " from " + oldWorld.getName();
            }
        }
        for (Player p : oldWorld.getPlayers()) {
            if (!p.getWorld().equals(nextWorld)) {
                return "Map switch aborted: player " + p.getName() + " is still in old world " + oldWorld.getName();
            }
        }

        // Rebind active state.
        arena.bind(next, nextWorld);
        arena.holdChunks(plugin);
        store.rebind(plugin, nextWorld, arena.placed());
        store.clearLeftoverBlocks(nextWorld);
        lockout.rebind(nextWorld);
        registry.setActiveId(next.id());
        plugin.getConfig().set("active-map", next.id());
        plugin.saveConfig();

        // Unload old world only when safe and different.
        if (oldWorld != null && !oldWorld.equals(nextWorld) && !oldWorld.equals(Bukkit.getWorlds().get(0))) {
            boolean unloaded = Bukkit.unloadWorld(oldWorld, true);
            if (!unloaded) {
                plugin.getLogger().warning("Could not unload old map world " + oldWorld.getName() + " (still in use); continuing on " + nextWorld.getName());
            }
        }
        return "Active map: " + next.id() + " (world " + nextWorld.getName() + ")";
    }

    public synchronized String reloadDefinitions() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return "Stop the match first";
        }
        plugin.reloadConfig();
        String current = arena.definition().id();
        String kept = registry.reloadKeepingActive(plugin.getConfig(), current);
        if (kept == null) {
            return "Reload rejected: active runtime map '" + current + "' is no longer valid; fix maps and try again";
        }
        plugin.getConfig().set("active-map", kept);
        plugin.saveConfig();
        return "Reloaded maps: " + registry.all().size() + " (active runtime map: " + arena.definition().id() + ")";
    }

    /** Restores active map to pristine source when available; otherwise performs soft reset. */
    public synchronized String regenerateActive() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) {
            return "Stop the match first";
        }
        MapDefinition def = arena.definition();
        World oldWorld = arena.world();
        game.stop();
        zombies.clear();
        arena.removePlaced();
        buildPieces.clearAll();
        store.flush(oldWorld, arena.placed());

        if (!worlds.hasPristine(def)) {
            // No pristine copy: soft reset only.
            sweepEntities(oldWorld, def);
            return "Soft reset complete (no pristine world source found for " + def.id() + "; add maps/" + def.id() + "/world or pristine.zip for full restoration)";
        }

        // Full restore from pristine: unload, replace folder, reload, rebind.
        org.bukkit.Location evac = Bukkit.getWorlds().get(0).getSpawnLocation().add(0.5, 1, 0.5);
        for (Player p : new java.util.ArrayList<>(oldWorld.getPlayers())) {
            if (!p.teleport(evac) || p.getWorld().equals(oldWorld)) {
                return "Regeneration aborted: could not evacuate player " + p.getName();
            }
        }
        arena.releaseChunks(plugin);
        String name = oldWorld.getName();
        boolean unloaded = Bukkit.unloadWorld(oldWorld, false);
        if (!unloaded) {
            return "Could not unload world " + name + " for regeneration (players/entities may still be present)";
        }
        try {
            worlds.restoreFromPristine(def);
        } catch (Exception e) {
            // Try to load back current world folder; fail clearly.
            try { worlds.ensureWorld(def); } catch (Exception ignored) {}
            return "Restore failed: " + e.getMessage();
        }
        World restored = worlds.ensureWorld(def);
        arena.bind(def, restored);
        arena.holdChunks(plugin);
        store.rebind(plugin, restored, arena.placed());
        store.clearLeftoverBlocks(restored);
        lockout.rebind(restored);
        return "Regenerated map " + def.id() + " from pristine source (players were evacuated to main world spawn)";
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
}
