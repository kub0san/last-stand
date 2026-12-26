package dev.laststand.command;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.game.Game;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapWorldManager;
import dev.laststand.zombie.ZombieSpawner;
import org.bukkit.plugin.java.JavaPlugin;

/** The runtime services command handlers delegate to. */
public record CommandDeps(Game game, Arena arena, ZombieSpawner zombies, MapRegistry maps,
                          MapWorldManager worlds, MapLifecycle lifecycle, AmmoBox ammoBox, JavaPlugin plugin) {}
