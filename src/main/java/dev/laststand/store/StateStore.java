package dev.laststand.store;

import dev.laststand.core.BlockPos;
import dev.laststand.core.PlacedBlocks;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * Survives crashes: saved player state and placed blocks live in state.yml.
 * Main thread only; every write rewrites the small file.
 */
public final class StateStore {
    /** A player's pre-match state. Item slots keep their exact inventory index. */
    public record SavedPlayer(Map<Integer, ItemStack> items, String world,
                              double x, double y, double z, float yaw, float pitch, GameMode mode) {}

    private final JavaPlugin plugin;
    private final File file;
    private YamlConfiguration yaml = new YamlConfiguration();
    private BukkitTask flush;
    private long flushedVersion = -1;

    public StateStore(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "state.yml");
        if (!file.exists()) return;
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
            yaml = loaded;
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().severe("Could not read state.yml: " + e.getMessage());
            // Keep the unreadable file instead of overwriting it with the next write.
            file.renameTo(new File(plugin.getDataFolder(), "state.yml.corrupt"));
        }
    }

    private void write() {
        try {
            File folder = plugin.getDataFolder();
            if (!folder.exists() && !folder.mkdirs()) throw new IOException("cannot create " + folder);
            yaml.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Could not write state.yml: " + e.getMessage());
        }
    }

    // ---- saved players ----

    /** Writes the entry immediately, before the inventory is cleared. */
    public void savePlayer(UUID id, ItemStack[] contents, Location location, GameMode mode) {
        String base = "players." + id;
        yaml.set(base, null);
        yaml.set(base + ".world", location.getWorld().getName());
        yaml.set(base + ".x", location.getX());
        yaml.set(base + ".y", location.getY());
        yaml.set(base + ".z", location.getZ());
        yaml.set(base + ".yaw", location.getYaw());
        yaml.set(base + ".pitch", location.getPitch());
        yaml.set(base + ".mode", mode.name());
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.isEmpty()) continue;
            yaml.set(base + ".items." + slot, item);
        }
        write();
    }

    /** @return the saved entry, or null */
    public SavedPlayer player(UUID id) {
        var section = yaml.getConfigurationSection("players." + id);
        if (section == null) return null;
        Map<Integer, ItemStack> items = new HashMap<>();
        var saved = section.getConfigurationSection("items");
        if (saved != null) {
            for (String key : saved.getKeys(false)) {
                ItemStack item = saved.getItemStack(key);
                if (item == null || item.isEmpty()) continue;
                try {
                    items.put(Integer.parseInt(key), item);
                } catch (NumberFormatException ignored) {
                    // Not a slot: drop it rather than restoring to the wrong place.
                }
            }
        }
        GameMode mode;
        try {
            mode = GameMode.valueOf(section.getString("mode", GameMode.SURVIVAL.name()));
        } catch (IllegalArgumentException e) {
            mode = GameMode.SURVIVAL;
        }
        return new SavedPlayer(items, section.getString("world"),
                section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"), mode);
    }

    public void removePlayer(UUID id) {
        if (yaml.get("players." + id) == null) return;
        yaml.set("players." + id, null);
        write();
    }

    /** Puts a saved inventory back by slot, with its location and game mode. */
    public static void apply(Player player, SavedPlayer saved) {
        ItemStack[] contents = new ItemStack[player.getInventory().getSize()];
        Arrays.fill(contents, new ItemStack(Material.AIR));
        saved.items().forEach((slot, item) -> {
            if (slot >= 0 && slot < contents.length) contents[slot] = item;
        });
        player.getInventory().setContents(contents);
        World world = saved.world() == null ? null : Bukkit.getWorld(saved.world());
        if (world != null) {
            player.teleport(new Location(world, saved.x(), saved.y(), saved.z(), saved.yaw(), saved.pitch()));
        }
        player.setGameMode(saved.mode());
    }

    // ---- placed blocks ----

    /** Sets blocks left over from a crash to air. Call once chunks are loaded. */
    public void clearLeftoverBlocks(World world) {
        List<?> raw = yaml.getList("blocks");
        if (raw == null) return;
        for (Object entry : raw) {
            if (!(entry instanceof List<?> l) || l.size() != 3) continue;
            world.getBlockAt(number(l.get(0)), number(l.get(1)), number(l.get(2))).setType(Material.AIR);
        }
        yaml.set("blocks", null);
        write();
    }

    private static int number(Object o) { return ((Number) o).intValue(); }

    /** Writes placed blocks every 5 s, but only when they changed. */
    public void startFlush(Plugin owner, PlacedBlocks placed) {
        flush = Bukkit.getScheduler().runTaskTimer(owner, () -> flush(placed), 100, 100);
    }

    public void flush(PlacedBlocks placed) {
        if (placed.version() == flushedVersion) return;
        flushedVersion = placed.version();
        List<List<Integer>> positions = placed.all().stream()
                .map(p -> List.of(p.x(), p.y(), p.z())).toList();
        yaml.set("blocks", positions.isEmpty() ? null : positions);
        write();
    }

    public void cancelFlush() {
        if (flush != null) flush.cancel();
        flush = null;
    }
}
