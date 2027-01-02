package dev.laststand.command;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.game.Game;
import dev.laststand.map.MapCatalog;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.author.MapStudio;
import dev.laststand.setup.SetupService;
import dev.laststand.zombie.ZombieSpawner;
import org.bukkit.plugin.java.JavaPlugin;

/** The runtime services command handlers delegate to. */
public record CommandDeps(Game game, Arena arena, ZombieSpawner zombies, MapRegistry maps,
                          MapCatalog catalog, MapLifecycle lifecycle, AmmoBox ammoBox, JavaPlugin plugin,
                          SetupService setup, MapStudio studio) {
    /** Runtime-less variant used by tests and the setup-only command tree. */
    public CommandDeps(Game game, Arena arena, ZombieSpawner zombies, MapRegistry maps,
                       MapCatalog catalog, MapLifecycle lifecycle, AmmoBox ammoBox, JavaPlugin plugin) {
        this(game, arena, zombies, maps, catalog, lifecycle, ammoBox, plugin, null, null);
    }
}
