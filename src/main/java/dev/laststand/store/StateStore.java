package dev.laststand.store;

import dev.laststand.core.BlockPos;
import dev.laststand.core.PlacedBlocks;
import dev.laststand.core.WorldPolicy;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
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

    private boolean write() {
        File folder = plugin.getDataFolder();
        File tmp = new File(folder, "state.yml.tmp");
        try {
            if (!folder.exists() && !folder.mkdirs()) throw new IOException("cannot create " + folder);
            yaml.save(tmp);
            try {
                Files.move(tmp.toPath(), file.toPath(),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException e) {
            plugin.getLogger().severe("Could not write state.yml: " + e.getMessage());
            return false;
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

    /** Puts a saved inventory back by slot, with its location and game mode. @return false if nothing was applied */
    public static boolean apply(Player player, SavedPlayer saved) {
        World world = saved.world() == null ? null : Bukkit.getWorld(saved.world());
        // Unknown or unloaded world: the entry is incomplete, so leave the player untouched.
        if (world == null) return false;
        // Slot by slot: never rely on getSize(), which could leave armour or offhand behind.
        player.getInventory().clear();
        int size = player.getInventory().getSize();
        saved.items().forEach((slot, item) -> {
            if (slot >= 0 && slot < size) player.getInventory().setItem(slot, item);
        });
        player.teleport(new Location(world, saved.x(), saved.y(), saved.z(), saved.yaw(), saved.pitch()));
        player.setGameMode(saved.mode());
        return true;
    }

    // ---- placed blocks ----

    /** Sets blocks left over from a crash to air. Call once chunks are loaded. */
    public void clearLeftoverBlocks(World world) {
        String stored = yaml.getString("blocks-world");
        if (!WorldPolicy.leftoversBelongTo(stored, world.getName())) {
            plugin.getLogger().warning("Leftover blocks belong to world " + stored + ", not "
                    + world.getName() + ": not clearing them here");
            return;
        }
        List<?> raw = yaml.getList("blocks");
        if (raw == null) return;
        for (Object entry : raw) {
            if (!(entry instanceof List<?> l) || l.size() != 3) continue;
            if (!(l.get(0) instanceof Number x) || !(l.get(1) instanceof Number y)
                    || !(l.get(2) instanceof Number z)) continue;
            world.getBlockAt(x.intValue(), y.intValue(), z.intValue()).setType(Material.AIR);
        }
        yaml.set("blocks", null);
        yaml.set("blocks-world", null);
        write();
    }

    /** Writes placed blocks every 5 s, but only when they changed. */
    public void startFlush(Plugin owner, World world, PlacedBlocks placed) {
        flush = Bukkit.getScheduler().runTaskTimer(owner, () -> flush(world, placed), 100, 100);
    }

    /** Rebind flush to a different active world/map (used on map switch). */
    public void rebind(Plugin owner, World world, PlacedBlocks placed) {
        cancelFlush();
        flushedVersion = -1;
        startFlush(owner, world, placed);
    }

    public void flush(World world, PlacedBlocks placed) {
        if (placed.version() == flushedVersion) return;
        List<List<Integer>> positions = placed.all().stream()
                .map(p -> List.of(p.x(), p.y(), p.z())).toList();
        String stored = yaml.getString("blocks-world");
        if (positions.isEmpty() && !WorldPolicy.leftoversBelongTo(stored, world.getName())) {
            // Keep another world's leftovers for when it is configured again.
            flushedVersion = placed.version();
            return;
        }
        yaml.set("blocks", positions.isEmpty() ? null : positions);
        // Which world these coordinates belong to, so another world's blocks are never cleared.
        yaml.set("blocks-world", positions.isEmpty() ? null : world.getName());
        // Only advance the marker once the file is really on disk, so a failed write is retried.
        if (write()) flushedVersion = placed.version();
    }

    public void cancelFlush() {
        if (flush != null) flush.cancel();
        flush = null;
    }
}
