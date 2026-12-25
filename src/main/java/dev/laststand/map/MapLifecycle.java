package dev.laststand.map;

import dev.laststand.arena.Arena;
import dev.laststand.arena.BuildPieces;
import dev.laststand.game.AdvancementLockout;
import dev.laststand.game.Game;
import dev.laststand.store.StateStore;
import dev.laststand.zombie.ZombieSpawner;
import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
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
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition next = registry.get(requestedId);
        if (next == null) return "Unknown map: " + requestedId;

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

        String evacError = evacuate(oldWorld.getPlayers(), destination);
        if (evacError != null) return "Map switch aborted: " + evacError + " (old map intact)";

        // Destructive teardown only after evacuation succeeded.
        game.stop();
        zombies.clear();
        arena.removePlaced();
        buildPieces.clearAll();
        store.flush(oldWorld, arena.placed());
        arena.releaseChunks(plugin);

        arena.bind(next, nextWorld);
        arena.holdChunks(plugin);
        store.rebind(plugin, nextWorld, arena.placed());
        store.clearLeftoverBlocks(nextWorld);
        lockout.rebind(nextWorld);
        registry.setActiveId(next.id());
        plugin.getConfig().set("active-map", next.id());
        plugin.saveConfig();

        if (oldWorld != null && !oldWorld.equals(nextWorld) && !worlds.isProtected(oldWorld.getName())) {
            if (!Bukkit.unloadWorld(oldWorld, true)) {
                plugin.getLogger().warning("Could not unload old map world " + oldWorld.getName() + "; continuing on " + nextWorld.getName());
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
        plugin.getConfig().set("active-map", kept);
        plugin.saveConfig();
        return "Reloaded maps: " + registry.all().size() + " (active runtime map: " + current + ")";
    }

    /** Restores active map to pristine source when available; otherwise performs soft reset. */
    public synchronized String regenerateActive() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition def = arena.definition();
        World oldWorld = arena.world();

        if (!worlds.hasPristine(def)) {
            game.stop();
            zombies.clear();
            arena.removePlaced();
            buildPieces.clearAll();
            store.flush(oldWorld, arena.placed());
            sweepEntities(oldWorld, def);
            return "Soft reset complete (no pristine world source found for " + def.id() + "; add maps/" + def.id() + "/world or pristine.zip for full restoration)";
        }

        World hub = hubWorld();
        Location evac = hub.getSpawnLocation().add(0.5, 1, 0.5);
        String evacError = evacuate(oldWorld.getPlayers(), evac);
        if (evacError != null) return "Regeneration aborted: " + evacError + " (old map intact)";

        game.stop();
        zombies.clear();
        arena.removePlaced();
        buildPieces.clearAll();
        store.flush(oldWorld, arena.placed());
        arena.releaseChunks(plugin);

        String name = oldWorld.getName();
        if (!Bukkit.unloadWorld(oldWorld, false)) {
            arena.holdChunks(plugin); // old runtime stays usable
            return "Could not unload world " + name + " for regeneration (old map intact)";
        }

        try {
            worlds.restoreFromPristine(def);
            World restored = worlds.ensureWorld(def);
            if (!worlds.hasSafePlayerSpawn(def, restored)) {
                throw new IllegalStateException("restored world has no safe player spawn near " + def.playerSpawn());
            }
            arena.bind(def, restored);
            arena.holdChunks(plugin);
            store.rebind(plugin, restored, arena.placed());
            store.clearLeftoverBlocks(restored);
            lockout.rebind(restored);
            worlds.commitRestore(def); // delete backup only after successful load/rebind
            return "Regenerated map " + def.id() + " from pristine source (players were evacuated to " + hub.getName() + ")";
        } catch (Exception e) {
            worlds.rollbackRestore(def);
            restoreOldRuntime(def);
            return "Regeneration failed, rolled back: " + e.getMessage();
        }
    }

    private World hubWorld() {
        String name = plugin.getConfig().getString("hub.world", "world");
        World hub = Bukkit.getWorld(name);
        return hub == null ? Bukkit.getWorlds().get(0) : hub;
    }

    private void restoreOldRuntime(MapDefinition def) {
        try {
            World old = worlds.ensureWorld(def);
            arena.bind(def, old);
            arena.holdChunks(plugin);
            store.rebind(plugin, old, arena.placed());
            lockout.rebind(old);
        } catch (Exception e) {
            plugin.getLogger().severe("Could not restore old map runtime after failed regeneration: " + e.getMessage());
        }
    }

    /** Checks every teleport and verifies destination world; rolls back already-moved players on failure. */
    private String evacuate(java.util.Collection<? extends Player> players, Location destination) {
        Map<Player, Location> moved = new LinkedHashMap<>();
        for (Player p : new ArrayList<>(players)) {
            Location before = p.getLocation().clone();
            if (!p.teleport(destination) || !p.getWorld().equals(destination.getWorld())) {
                moved.forEach((q, loc) -> q.teleport(loc));
                return "could not evacuate player " + p.getName();
            }
            moved.put(p, before);
        }
        return null;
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
