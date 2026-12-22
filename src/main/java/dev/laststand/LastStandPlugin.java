package dev.laststand;

import dev.laststand.arena.Arena;
import dev.laststand.arena.BuildListener;
import dev.laststand.game.Game;
import dev.laststand.game.GameListener;
import dev.laststand.zombie.ZombieSpawner;
import java.util.Objects;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

public final class LastStandPlugin extends JavaPlugin {
    private Arena arena;
    private ZombieSpawner zombies;
    private Game game;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        World world = getServer().getWorld(getConfig().getString("world", "world"));
        if (world == null) {
            getLogger().severe("Configured world is not loaded");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        arena = new Arena(world, getConfig());
        arena.holdChunks(this);
        zombies = new ZombieSpawner(this, arena);
        game = new Game(this, arena, zombies);
        zombies.hooks(game);
        getServer().getPluginManager().registerEvents(new BuildListener(arena, game::mayEdit), this);
        getServer().getPluginManager().registerEvents(new GameListener(game), this);
        getServer().getPluginManager().registerEvents(zombies, this);
        Objects.requireNonNull(getCommand("laststand"))
                .setExecutor(new DevCommand(arena, zombies, game));
    }

    @Override
    public void onDisable() {
        if (game != null) game.stop();
        if (zombies != null) zombies.clear();
        // Placed blocks are only tracked in memory, so remove them before forgetting them.
        if (arena != null) arena.removePlaced();
    }
}
