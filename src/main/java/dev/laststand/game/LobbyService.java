package dev.laststand.game;

import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Dedicated lobby world and spawn. Never falls back to the survival overworld. */
public final class LobbyService {
    private static final Set<String> PRIMARY_WORLDS = Set.of("world", "world_nether", "world_the_end");

    private final JavaPlugin plugin;

    public LobbyService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection section() {
        return plugin.getConfig().getConfigurationSection("lobby");
    }

    public String worldName() {
        ConfigurationSection lobby = section();
        String name = lobby == null ? null : lobby.getString("world");
        return name == null ? "" : name;
    }

    private double coordinate(String key, double fallback) {
        ConfigurationSection lobby = section();
        return lobby == null ? fallback : lobby.getDouble(key, fallback);
    }

    /** Fail fast on a missing, primary, or unloaded lobby world; there is no fallback. */
    public void validate() {
        String name = worldName();
        if (name.isBlank()) {
            throw new IllegalStateException("Missing lobby.world in config.yml (configure a dedicated lobby world)");
        }
        if (PRIMARY_WORLDS.contains(name.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException("lobby.world '" + name
                    + "' is a primary server world; configure a dedicated lobby world instead");
        }
        World world = Bukkit.getWorld(name);
        if (world == null) {
            // Ensure Last Stand's configured lobby world is loaded regardless of plugin
            // enable order (e.g. another plugin that creates it may enable after us).
            world = Bukkit.createWorld(new WorldCreator(name));
            if (world == null) {
                throw new IllegalStateException("Lobby world '" + name
                        + "' is not loaded. Create/load a dedicated lobby world and set lobby.world/x/y/z/yaw/pitch in config.yml");
            }
        }
        applySafeRules(world);
        if (!Double.isFinite(coordinate("x", 0)) || !Double.isFinite(coordinate("y", 64))
                || !Double.isFinite(coordinate("z", 0)) || !Double.isFinite(coordinate("yaw", 0))
                || !Double.isFinite(coordinate("pitch", 0))) {
            throw new IllegalStateException("Lobby spawn coordinates in config.yml must be finite numbers");
        }
    }

    /**
     * The lobby is a safe staging area, so natural mob spawning and phantom/patrol/trader spawns
     * are switched off. Player damage is cancelled by GameListener regardless; these rules stop
     * the world itself populating. Operator customisations to other rules are left untouched.
     */
    private void applySafeRules(World world) {
        try {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_PATROL_SPAWNING, false);
            world.setGameRule(GameRule.DO_TRADER_SPAWNING, false);
            world.setGameRule(GameRule.DO_INSOMNIA, false);
        } catch (RuntimeException ignored) {
            // A gamerule write failure must not block lobby setup; damage protection still applies.
        }
    }

    public Location spawn() {
        World world = Bukkit.getWorld(worldName());
        if (world == null) {
            throw new IllegalStateException("Lobby world '" + worldName() + "' is not loaded");
        }
        return new Location(world, coordinate("x", 0), coordinate("y", 64), coordinate("z", 0),
                (float) coordinate("yaw", 0), (float) coordinate("pitch", 0));
    }

    /** @return true only when the player actually arrived in the lobby world */
    public boolean teleport(Player player) {
        Location destination = spawn();
        return player.teleport(destination) && player.getWorld().equals(destination.getWorld());
    }

    public boolean isLobbyWorld(String name) {
        return name != null && name.equalsIgnoreCase(worldName());
    }

    public String describe() {
        return String.format(Locale.ROOT, "%s %.1f %.1f %.1f", worldName(),
                coordinate("x", 0), coordinate("y", 64), coordinate("z", 0));
    }
}
