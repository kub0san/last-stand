package dev.laststand.game;

import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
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

    public double x() { return coordinate("x", 0.5); }
    public double y() { return coordinate("y", 64.0); }
    public double z() { return coordinate("z", 0.5); }

    /** @return null when lobby.* is usable, otherwise the configuration problem. */
    public String configProblem() {
        String name = worldName();
        if (name.isBlank()) return "Missing lobby.world in config.yml (configure a dedicated lobby world)";
        if (PRIMARY_WORLDS.contains(name.toLowerCase(Locale.ROOT))) {
            return "lobby.world '" + name + "' is a primary server world; configure a dedicated lobby world instead";
        }
        if (!Double.isFinite(coordinate("x", 0.5)) || !Double.isFinite(coordinate("y", 64.0))
                || !Double.isFinite(coordinate("z", 0.5)) || !Double.isFinite(coordinate("yaw", 0.0))
                || !Double.isFinite(coordinate("pitch", 0.0))) {
            return "Lobby spawn coordinates in config.yml must be finite numbers";
        }
        return null;
    }

    /** True when lobby.* is fully configured (the world itself may still need to be created). */
    public boolean isConfigured() { return configProblem() == null; }

    /** True when the configured lobby world is currently loaded. */
    public boolean isWorldLoaded() { return Bukkit.getWorld(worldName()) != null; }

    /** Fail fast on a missing, primary, or unloaded lobby world; there is no fallback. */
    public void validate() {
        String problem = configProblem();
        if (problem != null) throw new IllegalStateException(problem);
        World world = Bukkit.getWorld(worldName());
        if (world == null) {
            throw new IllegalStateException("Lobby world '" + worldName()
                    + "' is not loaded. Run /laststand setup to create the lobby");
        }
        applySafeRules(world);
    }

    /**
     * The lobby is a safe staging area, so natural mob spawning and phantom/patrol/trader spawns
     * are switched off. Player damage is cancelled by GameListener regardless; these rules stop
     * the world itself populating. Operator customisations to other rules are left untouched.
     */
    public void applySafeRules(World world) {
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
        return new Location(world, coordinate("x", 0.5), coordinate("y", 64.0), coordinate("z", 0.5),
                (float) coordinate("yaw", 0.0), (float) coordinate("pitch", 0.0));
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
        return String.format(Locale.ROOT, "%s %.1f %.1f %.1f", worldName(), x(), y(), z());
    }
}
