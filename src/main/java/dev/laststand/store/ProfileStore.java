package dev.laststand.store;

import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import dev.laststand.core.PerkProgression;
import dev.laststand.game.PerkProfile;
import dev.laststand.game.PerkCatalogue;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;

/**
 * Lifetime advancement progress and perk selections per player, in profiles.yml.
 * Survives crashes: the unreadable file is kept aside instead of being overwritten.
 * Main thread only.
 */
public final class ProfileStore {
    private final Plugin plugin;
    private final File file;
    private YamlConfiguration yaml = new YamlConfiguration();

    public ProfileStore(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "profiles.yml");
        // Crash or disk-full mid-save leaves a partial tmp file behind; clean it on boot (#201).
        File staleTmp = new File(plugin.getDataFolder(), "profiles.yml.tmp");
        if (staleTmp.exists() && !staleTmp.delete()) {
            plugin.getLogger().warning("Could not delete stale profiles.yml.tmp");
        }
        if (!file.exists()) return;
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
            yaml = loaded;
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().severe("Could not read profiles.yml: " + e.getMessage());
            // Keep the unreadable file instead of overwriting it with the next write; abort if
            // quarantine itself fails so nothing can clobber the evidence. A unique suffix keeps
            // prior quarantines intact across repeated corrupt boots (#158).
            File corrupt = new File(plugin.getDataFolder(), "profiles.yml.corrupt."
                    + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 8));
            if (!file.renameTo(corrupt)) {
                throw new IllegalStateException("Could not quarantine unreadable profiles.yml to "
                        + corrupt + "; refusing to start with a file we cannot protect");
            }
        }
    }

    public AdvancementTracker.Progress load(UUID id) {
        String base = "players." + id;
        Map<Criterion, Integer> counters = new EnumMap<>(Criterion.class);
        var section = yaml.getConfigurationSection(base + ".counters");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    counters.put(Criterion.valueOf(key), Math.max(0, section.getInt(key)));
                } catch (IllegalArgumentException ignored) {
                    // A criterion no longer in the code is dropped, not restored as a ghost.
                }
            }
        }
        Set<String> unlocked = new HashSet<>(yaml.getStringList(base + ".unlocked"));
        return new AdvancementTracker.Progress(counters, unlocked);
    }

    /**
     * Persists one player's advancement progress.
     *
     * @return true when the file was written; false on an IO failure (already logged). Callers
     *         that can reach the player should surface the failure, matching perk-XP saves.
     */
    public boolean save(UUID id, AdvancementTracker.Progress progress) {
        writeProgress(id, progress);
        return write();
    }

    /**
     * Persists advancement progress for many players in a single file rewrite. The shared
     * profiles.yml contains every player, so calling {@link #save} per player used to rewrite the
     * whole O(N) file N times (O(N²) disk work) at every dawn and match stop.
     *
     * @return true when the single write succeeded.
     */
    public boolean saveAll(Map<UUID, AdvancementTracker.Progress> all) {
        all.forEach(this::writeProgress);
        return write();
    }

    private void writeProgress(UUID id, AdvancementTracker.Progress progress) {
        String base = "players." + id;
        // Only clear advancement-related keys; preserve perks and any other player data.
        yaml.set(base + ".counters", null);
        yaml.set(base + ".unlocked", null);
        progress.counters().forEach((criterion, count) ->
                yaml.set(base + ".counters." + criterion.name(), count));
        List<String> unlocked = progress.unlocked().stream().sorted().toList();
        if (!unlocked.isEmpty()) yaml.set(base + ".unlocked", unlocked);
    }

    public PerkProfile loadPerks(UUID id) {
        String base = "players." + id;
        PerkProfile profile = new PerkProfile();
        profile.setXp(yaml.getLong(base + ".progression.xp", 0));
        ConfigurationSection levels = yaml.getConfigurationSection(base + ".perks.levels");
        ConfigurationSection slots = yaml.getConfigurationSection(base + ".perks.slots");
        if (levels != null) {
            for (String key : levels.getKeys(false)) profile.putLevel(key, levels.getInt(key));
        }
        if (slots != null) {
            for (String key : slots.getKeys(false)) {
                try {
                    profile.putSlot(Integer.parseInt(key), slots.getString(key));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (levels == null && slots == null) migrateLegacy(base, profile);
        profile.repair();
        return profile;
    }

    public boolean savePerks(UUID id, PerkProfile profile) {
        PerkProfile clean = profile.copy();
        clean.repair();
        String base = "players." + id;
        yaml.set(base + ".progression.xp", clean.xp());
        yaml.set(base + ".perks", null);
        for (Map.Entry<String, Integer> entry : clean.levels().entrySet()) {
            yaml.set(base + ".perks.levels." + entry.getKey(), entry.getValue());
        }
        for (int i = 0; i < PerkProgression.SLOT_COUNT; i++) {
            if (clean.slot(i) != null) yaml.set(base + ".perks.slots." + i, clean.slot(i));
        }
        return write();
    }

    private void migrateLegacy(String base, PerkProfile profile) {
        ConfigurationSection legacy = yaml.getConfigurationSection(base + ".perks");
        if (legacy == null) return;
        int migrated = 0;
        for (String key : legacy.getKeys(false)) {
            PerkCategory category = PerkCategory.parse(key);
            String perkId = legacy.getString(key);
            if (category == null || perkId == null) continue;
            PerkDef def = PerkCatalogue.byId(perkId).orElse(null);
            if (def == null || def.category() != category || profile.perkLevel(perkId) > 0) continue;
            profile.putLevel(perkId, 1);
            profile.putSlot(category.ordinal(), perkId);
            migrated++;
        }
        if (migrated > 0) {
            // The migrated perks sit in their category's slot, so the profile level must reach
            // that slot's unlock level (repair() drops slots that are not unlocked yet).
            int maxSlotUnlock = 0;
            for (int i = 0; i < PerkProgression.SLOT_COUNT; i++) {
                if (profile.slot(i) != null) maxSlotUnlock = Math.max(maxSlotUnlock,
                        PerkProgression.slotUnlockLevel(i));
            }
            int targetLevel = Math.max(migrated + 1, maxSlotUnlock);
            profile.setXp(Math.max(profile.xp(), PerkProgression.xpForLevel(targetLevel)));
        }
    }
    /** Whether a one-off flag was already shown for this player. */
    public boolean seen(UUID id, String key) {
        return yaml.getBoolean("seen." + id + "." + key);
    }

    /**
     * Records a one-off flag so it is not shown again.
     *
     * @return true when persisted; false on an IO failure (already logged) — the caller can log,
     *         but the flag is intentionally not rolled back: unlike {@link StateStore}'s
     *         snapshot-restore policy, the next successful write converges anyway.
     */
    public boolean markSeen(UUID id, String key) {
        yaml.set("seen." + id + "." + key, true);
        return write();
    }

    private boolean write() {
        File folder = plugin.getDataFolder();
        File tmp = new File(folder, "profiles.yml.tmp");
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
            plugin.getLogger().severe("Could not write profiles.yml: " + e.getMessage());
            return false;
        }
    }
}
