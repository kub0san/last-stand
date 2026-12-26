package dev.laststand.command;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.command.argument.CommandArgs;
import dev.laststand.game.Game;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapWorldManager;
import dev.laststand.zombie.ZombieSpawner;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Sender, parsed arguments, plugin dependencies and messaging helpers for one command execution. */
public final class CommandContext {
    private final CommandSender sender;
    private final CommandArgs args;
    private final Game game;
    private final Arena arena;
    private final ZombieSpawner zombies;
    private final MapRegistry maps;
    private final MapWorldManager worlds;
    private final MapLifecycle lifecycle;
    private final AmmoBox ammoBox;
    private final JavaPlugin plugin;
    private Component usage;
    private List<String> raw;

    CommandContext(CommandSender sender, CommandArgs args, Game game, Arena arena, ZombieSpawner zombies,
                   MapRegistry maps, MapWorldManager worlds, MapLifecycle lifecycle, AmmoBox ammoBox,
                   JavaPlugin plugin) {
        this.sender = sender;
        this.args = args;
        this.game = game;
        this.arena = arena;
        this.zombies = zombies;
        this.maps = maps;
        this.worlds = worlds;
        this.lifecycle = lifecycle;
        this.ammoBox = ammoBox;
        this.plugin = plugin;
    }

    void usage(Component usage) { this.usage = usage; }
    void raw(List<String> raw) { this.raw = raw; }

    public Component usage() { return usage; }
    /** Raw tokens after the command path, for nodes that consume all remaining input. */
    public List<String> raw() { return raw; }

    public CommandSender sender() { return sender; }
    public Player player() { return sender instanceof Player p ? p : null; }

    /** @throws CommandException when the sender is not a player */
    public Player requirePlayer() {
        if (!(sender instanceof Player player)) throw new CommandException("Players only");
        return player;
    }

    public CommandArgs args() { return args; }

    public Game game() { return game; }
    public Arena arena() { return arena; }
    public ZombieSpawner zombies() { return zombies; }
    public MapRegistry mapRegistry() { return maps; }
    public MapWorldManager mapWorlds() { return worlds; }
    public MapLifecycle mapLifecycle() { return lifecycle; }
    public AmmoBox ammoBox() { return ammoBox; }
    public JavaPlugin plugin() { return plugin; }

    public boolean isPlayer() { return sender instanceof Player; }

    // ---- messaging helpers ----

    public void send(Component message) { sender.sendMessage(message); }
    public void success(String text) { sender.sendMessage(CommandMessages.success(text)); }
    public void error(String text) { sender.sendMessage(CommandMessages.error(text)); }
    public void usage(String text) { sender.sendMessage(CommandMessages.usage(text)); }
    public void info(String text) { sender.sendMessage(CommandMessages.info(text)); }
}
