package dev.laststand.arena;

import dev.laststand.core.WorldPolicy;
import java.io.File;
import net.kyori.adventure.util.TriState;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * The arena world: finds it, creates the plugin-owned void world when missing and hardens it.
 * Main thread only.
 */
public final class ArenaWorld {
    /** @return the arena world, or null when a configured named world is not loaded */
    public static World ensure(JavaPlugin plugin, FileConfiguration cfg) {
        String configured = cfg.getString("world", "world");
        World existing = plugin.getServer().getWorld(WorldPolicy.worldName(configured));
        switch (WorldPolicy.decide(configured, existing != null)) {
            case USE_EXISTING -> {
                boolean mainWorld = existing.equals(plugin.getServer().getWorlds().get(0));
                if (lockEnabled(cfg) && WorldPolicy.owned(configured, mainWorld)) lockDown(existing);
                return existing;
            }
            case CREATE -> {
                World world = create(plugin, WorldPolicy.worldName(configured));
                lockDown(world);
                return world;
            }
            default -> {
                return null;
            }
        }
    }

    private static boolean lockEnabled(FileConfiguration cfg) {
        return cfg.getBoolean("world-settings.lock-gamerules", true);
    }

    private static World create(JavaPlugin plugin, String name) {
        WorldCreator creator = new WorldCreator(name).keepSpawnLoaded(TriState.FALSE);
        if (new File(plugin.getServer().getWorldContainer(), name + "/level.dat").exists()) {
            // Reuse the existing terrain; never apply the void generator to already-generated chunks.
            plugin.getLogger().info("World " + name + " already exists on disk: reusing it without the void generator");
        } else {
            creator.environment(World.Environment.NORMAL).generator(new VoidGenerator());
        }
        World world = creator.createWorld();
        if (world == null) throw new IllegalStateException("Could not create world " + name);
        return world;
    }

    /**
     * Applies the reviewed gamerule set. Only ever for the plugin-owned world: the server's
     * main world is left alone.
     */
    public static void lockDown(World world) {
        if (world.equals(Bukkit.getWorlds().get(0))) {
            Bukkit.getLogger().warning("Refusing to lock down the main world " + world.getName());
            return;
        }
        // Paper 26.x renamed the gamerules (see org.bukkit.GameRules).
        world.setGameRule(GameRules.ADVANCE_TIME, false);              // the game sets the time
        world.setGameRule(GameRules.ADVANCE_WEATHER, false);           // the game sets the fog storm
        world.setGameRule(GameRules.SPAWN_MOBS, false);                // only the ZombieSpawner spawns
        world.setGameRule(GameRules.FIRE_SPREAD_RADIUS_AROUND_PLAYER, 0); // no fire spread
        world.setGameRule(GameRules.NATURAL_HEALTH_REGENERATION, false); // healing only from dawn/revive
        world.setGameRule(GameRules.FALL_DAMAGE, false);               // falls must not kill in the minigame
        // mobGriefing stays true: a bomber's explosion is gated by it, false would stop bombers
        // breaking player walls. BuildListener already limits explosions to placed blocks.
        world.setGameRule(GameRules.MOB_GRIEFING, true);
        world.setGameRule(GameRules.SPAWN_PHANTOMS, false);
        world.setGameRule(GameRules.SPAWN_PATROLS, false);
        world.setGameRule(GameRules.SPAWN_WANDERING_TRADERS, false);
        world.setGameRule(GameRules.SPAWN_WARDENS, false);
        world.setGameRule(GameRules.RAIDS, false);
        world.setGameRule(GameRules.SHOW_ADVANCEMENT_MESSAGES, false);
        world.setGameRule(GameRules.RANDOM_TICK_SPEED, 0);             // no leaf decay/crop growth on a prebuilt map
        world.setGameRule(GameRules.SHOW_DEATH_MESSAGES, false);
        world.setGameRule(GameRules.KEEP_INVENTORY, true);             // a stray death must not drop kit items
        world.setGameRule(GameRules.RESPAWN_RADIUS, 0);
        world.setGameRule(GameRules.BLOCK_DROPS, false);               // player breaks refund manually
        world.setDifficulty(Difficulty.NORMAL);
        // Deprecated for removal by Paper; the arena's plugin chunk tickets keep it loaded anyway.
        world.setKeepSpawnInMemory(false);
    }

    private ArenaWorld() {}
}
