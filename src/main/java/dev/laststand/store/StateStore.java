package dev.laststand.store;

import dev.laststand.core.BlockPos;
import dev.laststand.core.PlacedBlocks;
import dev.laststand.core.WorldPolicy;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.ArrayList;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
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
public class StateStore {
    /** Vanilla attribute baselines used when a backup predates persisted baselines. */
    public static final double DEFAULT_MAX_HEALTH_BASE = 20.0;
    public static final float DEFAULT_WALK_SPEED = 0.2f;

    /** A player's pre-match state. Item slots keep their exact inventory index. */
    public record SavedPlayer(Map<Integer, ItemStack> items, String world,
                              double x, double y, double z, float yaw, float pitch, GameMode mode,
                              double maxHealthBase, float walkSpeed) {}

    /** A batch of pre-match states written in one atomic state.yml update. */
    public record PlayerSave(UUID id, ItemStack[] contents, Location location, GameMode mode,
                            double maxHealthBase, float walkSpeed) {
        public PlayerSave {
            contents = contents.clone();
        }

        /** Backwards-compatible capture without explicit attribute baselines (tests/old callers). */
        public PlayerSave(UUID id, ItemStack[] contents, Location location, GameMode mode) {
            this(id, contents, location, mode, DEFAULT_MAX_HEALTH_BASE, DEFAULT_WALK_SPEED);
        }
    }

    private static final String PENDING_RECOVERY = "recovery-pending";

    private final Logger logger;
    private final File file;
    private final WorldResolver worlds;
    private YamlConfiguration yaml = new YamlConfiguration();
    private BukkitTask flush;
    private long flushedVersion = -1;

    public StateStore(JavaPlugin plugin) {
        this(new File(plugin.getDataFolder(), "state.yml"), plugin.getLogger(), Bukkit::getWorld);
    }

    public StateStore(File file, Logger logger, WorldResolver worlds) {
        this.file = file;
        this.logger = logger;
        this.worlds = worlds;
        deleteStaleTmp();
        if (!file.exists()) return;
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
            yaml = loaded;
        } catch (IOException | InvalidConfigurationException e) {
            logger.severe("Could not read state.yml: " + e.getMessage());
            // Keep the unreadable file instead of overwriting it with the next write; abort if
            // quarantine itself fails so nothing can clobber the crash evidence. A unique suffix
            // keeps prior quarantines intact across repeated corrupt boots (#158): on Windows a
            // rename onto an existing file fails (bricking enable) and on Linux it silently
            // replaces the previous evidence.
            File corrupt = new File(file.getParentFile(), file.getName() + ".corrupt."
                    + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8));
            if (!file.renameTo(corrupt)) {
                throw new IllegalStateException("Could not quarantine unreadable state.yml to "
                        + corrupt + "; refusing to start with a file we cannot protect");
            }
        }
    }

    /** Removes a partial write left behind by a crash or disk-full mid-save (#201). */
    private void deleteStaleTmp() {
        File tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        if (tmp.exists() && !tmp.delete()) {
            logger.warning("Could not delete stale " + tmp.getName());
        }
    }

    protected boolean write() {
        File folder = file.getParentFile();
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
            logger.severe("Could not write state.yml: " + e.getMessage());
            return false;
        }
    }

    // ---- saved players ----

    private static YamlConfiguration snapshot(YamlConfiguration source) {
        try {
            YamlConfiguration copy = new YamlConfiguration();
            copy.loadFromString(source.saveToString());
            return copy;
        } catch (InvalidConfigurationException e) {
            throw new IllegalStateException("Could not snapshot state.yml", e);
        }
    }

    /**
     * Writes one entry immediately, before the caller clears the live inventory.
     *
     * @return true only when the new entry is on disk. On failure the previous entry is left
     *         both on disk and in memory, so the caller must not clear the live inventory.
     */
    public boolean savePlayer(UUID id, ItemStack[] contents, Location location, GameMode mode) {
        return savePlayers(List.of(new PlayerSave(id, contents, location, mode)));
    }

    /**
     * Writes all supplied entries in one atomic state.yml update.
     *
     * @return true only when every entry is on disk. On any failure the previous file and
     *         in-memory state are restored, so a batch can never leave partial backups.
     */
    public boolean savePlayers(List<PlayerSave> saves) {
        if (saves.isEmpty()) return true;
        return mutatingWrite(() -> {
            for (PlayerSave save : saves) setEntry(save);
        });
    }

    private void setEntry(PlayerSave save) {
        UUID id = save.id();
        ItemStack[] contents = save.contents();
        Location location = save.location();
        GameMode mode = save.mode();
        String world = location.getWorld().getName();
        double x = location.getX();
        double y = location.getY();
        double z = location.getZ();
        float yaw = location.getYaw();
        float pitch = location.getPitch();
        String base = "players." + id;
        yaml.set(base, null);
        yaml.set(base + ".world", world);
        yaml.set(base + ".x", x);
        yaml.set(base + ".y", y);
        yaml.set(base + ".z", z);
        yaml.set(base + ".yaw", yaw);
        yaml.set(base + ".pitch", pitch);
        yaml.set(base + ".mode", mode.name());
        yaml.set(base + ".attr.max-health-base", save.maxHealthBase());
        yaml.set(base + ".attr.walk-speed", save.walkSpeed());
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.isEmpty()) continue;
            yaml.set(base + ".items." + slot, item);
        }
    }

    /** Runs a mutation and writes it atomically, restoring the previous state on any failure. */
    private boolean mutatingWrite(Runnable mutation) {
        YamlConfiguration backup = snapshot(yaml);
        try {
            mutation.run();
        } catch (RuntimeException e) {
            yaml = backup;
            logger.severe("Could not update state.yml: " + e.getMessage());
            return false;
        }
        if (!write()) {
            yaml = backup;
            return false;
        }
        return true;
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
        double maxHealthBase = section.getDouble("attr.max-health-base", DEFAULT_MAX_HEALTH_BASE);
        float walkSpeed = (float) section.getDouble("attr.walk-speed", DEFAULT_WALK_SPEED);
        return new SavedPlayer(items, section.getString("world"),
                section.getDouble("x"), section.getDouble("y"), section.getDouble("z"),
                (float) section.getDouble("yaw"), (float) section.getDouble("pitch"), mode,
                maxHealthBase, walkSpeed);
    }

    /** @return true when the entry is gone (or was already absent) and the file is written */
    public boolean removePlayer(UUID id) {
        String base = "players." + id;
        if (yaml.get(base) == null) return true;
        YamlConfiguration backup = snapshot(yaml);
        yaml.set(base, null);
        if (!write()) {
            yaml = backup;
            return false;
        }
        return true;
    }

    public enum RecoveryStage { PREPARED, APPLIED, LEGACY }

    public record RecoveryMarker(RecoveryStage stage, String bootId) {
        String encode() { return stage.name() + ":" + bootId; }

        static RecoveryMarker decode(String raw) {
            if (raw == null || raw.isBlank()) return null;
            int sep = raw.indexOf(':');
            if (sep < 0) return new RecoveryMarker(RecoveryStage.LEGACY, raw); // legacy plain boot id
            String stageName = raw.substring(0, sep);
            String boot = raw.substring(sep + 1);
            try {
                RecoveryStage stage = RecoveryStage.valueOf(stageName);
                if (stage == RecoveryStage.LEGACY) {
                    // Explicit LEGACY: prefixes are never accepted as a valid stage; treat as PREPARED.
                    return new RecoveryMarker(RecoveryStage.PREPARED, boot.isEmpty() ? raw : boot);
                }
                if ((stage == RecoveryStage.PREPARED || stage == RecoveryStage.APPLIED) && !isCanonicalUuid(boot)) {
                    // Malformed explicit marker: never treat as APPLIED.
                    return new RecoveryMarker(RecoveryStage.PREPARED, boot);
                }
                return new RecoveryMarker(stage, boot);
            } catch (IllegalArgumentException e) {
                // Unknown/malformed: never treat as APPLIED. Resume safely.
                return new RecoveryMarker(RecoveryStage.PREPARED, boot.isEmpty() ? raw : boot);
            }
        }

        private static boolean isCanonicalUuid(String value) {
            if (value == null || value.isBlank()) return false;
            try {
                return UUID.fromString(value).toString().equals(value);
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
    }

    /** Marks the recovery stage durably before/after the live player state is mutated. */
    public boolean markRecovery(UUID id, RecoveryStage stage, String bootId) {
        return mutatingWrite(() -> yaml.set(PENDING_RECOVERY + "." + id,
                new RecoveryMarker(stage, bootId).encode()));
    }

    /** @return the pending recovery marker, or null when no recovery is pending. */
    public RecoveryMarker recoveryMarker(UUID id) {
        return RecoveryMarker.decode(yaml.getString(PENDING_RECOVERY + "." + id));
    }

    public boolean clearRecoveryPending(UUID id) {
        String base = PENDING_RECOVERY + "." + id;
        if (yaml.get(base) == null) return true;
        return mutatingWrite(() -> yaml.set(base, null));
    }

    /** @return the boot id that pending recovery belongs to, or null */
    public String pendingBootId(UUID id) {
        RecoveryMarker marker = recoveryMarker(id);
        return marker == null ? null : marker.bootId();
    }

    public boolean apply(Player player, SavedPlayer saved) {
        World world = saved.world() == null ? null : worlds.resolve(saved.world());
        Location target = world == null ? null : new Location(world, saved.x(), saved.y(), saved.z(), saved.yaw(), saved.pitch());
        return applyTo(player, saved, target);
    }

    /** Puts a saved inventory back by slot, restores mode, and teleports to the given destination.
     *
     * <p>A null destination uses the saved location. Returns false when the destination is
     * unavailable or the teleport fails, so the caller keeps the backup. On a teleport failure the
     * inventory has already been restored; retrying will re-apply it and then remove the backup only
     * once the teleport succeeds.
     */
    public boolean apply(Player player, SavedPlayer saved, Location destination) {
        return destination == null ? apply(player, saved) : applyTo(player, saved, destination);
    }

    private boolean applyTo(Player player, SavedPlayer saved, Location destination) {
        if (destination == null || destination.getWorld() == null) return false;
        int size = player.getInventory().getSize();
        for (Integer slot : saved.items().keySet()) {
            if (slot == null || slot < 0 || slot >= size) return false;
        }
        // Slot by slot: never rely on getSize(), which could leave armour or offhand behind.
        player.getInventory().clear();
        saved.items().forEach((slot, item) -> {
            if (slot >= 0 && slot < size) player.getInventory().setItem(slot, item);
        });
        if (!player.teleport(destination)) return false;
        player.setGameMode(saved.mode());
        // Match-modified attributes are restored by the caller (RecoveryCoordinator), keeping this
        // persistence layer free of registry-backed Bukkit attribute types.
        return true;
    }

    // ---- placed blocks ----

    /**
     * Sets blocks left over from a crash to air. Call once chunks are loaded.
     *
     * @return true when the leftover record is cleared on disk (or there was nothing to clear).
     *         On failure the original in-memory and on-disk record is preserved so a later boot can
     *         retry; world changes are idempotent (air -&gt; air).
     */
    public boolean clearLeftoverBlocks(World world) {
        String stored = yaml.getString("blocks-world");
        if (!WorldPolicy.leftoversBelongTo(stored, world.getName())) {
            logger.warning("Leftover blocks belong to world " + stored + ", not "
                    + world.getName() + ": not clearing them here");
            return true;
        }
        List<?> raw = yaml.getList("blocks");
        if (raw == null || raw.isEmpty()) {
            if (stored == null) return true;
            return mutatingWrite(() -> {
                yaml.set("blocks", null);
                yaml.set("blocks-world", null);
            });
        }
        for (Object entry : raw) {
            if (!(entry instanceof List<?> l) || l.size() != 3) {
                logger.warning("Skipping malformed leftover block entry: " + entry);
                continue;
            }
            if (!(l.get(0) instanceof Number x) || !(l.get(1) instanceof Number y)
                    || !(l.get(2) instanceof Number z)) {
                logger.warning("Skipping malformed leftover block entry: " + entry);
                continue;
            }
            world.getBlockAt(x.intValue(), y.intValue(), z.intValue()).setType(Material.AIR);
        }
        // Clear the record only after valid blocks were aired. On write failure the original
        // coordinate triples remain on disk/in memory so the next attempt can retry safely.
        return mutatingWrite(() -> {
            yaml.set("blocks", null);
            yaml.set("blocks-world", null);
        });
    }

    /**
     * Drops the leftover-block record without touching any world block. For a world that was
     * just restored from pristine: the recorded coordinates refer to blocks in the discarded
     * world and airing them would delete pristine terrain.
     */
    public boolean forgetLeftoverBlocks() {
        return mutatingWrite(() -> {
            yaml.set("blocks", null);
            yaml.set("blocks-world", null);
        });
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
