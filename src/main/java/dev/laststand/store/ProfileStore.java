package dev.laststand.store;

import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.core.PerkCategory;
import dev.laststand.game.PerkProfile;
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
        if (!file.exists()) return;
        YamlConfiguration loaded = new YamlConfiguration();
        try {
            loaded.load(file);
            yaml = loaded;
        } catch (IOException | InvalidConfigurationException e) {
            plugin.getLogger().severe("Could not read profiles.yml: " + e.getMessage());
            // Keep the unreadable file instead of overwriting it with the next write; abort if
            // quarantine itself fails so nothing can clobber the evidence.
            File corrupt = new File(plugin.getDataFolder(), "profiles.yml.corrupt");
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

    public void save(UUID id, AdvancementTracker.Progress progress) {
        String base = "players." + id;
        // Only clear advancement-related keys; preserve perks and any other player data.
        yaml.set(base + ".counters", null);
        yaml.set(base + ".unlocked", null);
        progress.counters().forEach((criterion, count) ->
                yaml.set(base + ".counters." + criterion.name(), count));
        List<String> unlocked = progress.unlocked().stream().sorted().toList();
        if (!unlocked.isEmpty()) yaml.set(base + ".unlocked", unlocked);
        write();
    }

    /** Load the player's perk selections from profiles.yml, discarding invalid/obsolete entries. */
    public PerkProfile loadPerks(UUID id) {
        String base = "players." + id + ".perks";
        var section = yaml.getConfigurationSection(base);
        Map<PerkCategory, String> selections = new EnumMap<>(PerkCategory.class);
        if (section != null) {
            for (String key : section.getKeys(false)) {
                try {
                    PerkCategory cat = PerkCategory.valueOf(key);
                    String perkId = section.getString(key);
                    if (perkId != null) selections.put(cat, perkId);
                } catch (IllegalArgumentException ignored) {
                    // Unknown category, drop it
                }
            }
        }
        return new PerkProfile(selections).sanitized();
    }

    /** Save the player's perk selections to profiles.yml. @return true when persisted */
    public boolean savePerks(UUID id, PerkProfile profile) {
        PerkProfile sanitized = profile.sanitized();
        String base = "players." + id + ".perks";
        yaml.set(base, null);
        for (Map.Entry<PerkCategory, String> entry : sanitized.selections().entrySet()) {
            yaml.set(base + "." + entry.getKey().name(), entry.getValue());
        }
        return write();
    }

    /** Whether a one-off flag was already shown for this player. */
    public boolean seen(UUID id, String key) {
        return yaml.getBoolean("seen." + id + "." + key);
    }

    /** Records a one-off flag so it is not shown again. */
    public void markSeen(UUID id, String key) {
        yaml.set("seen." + id + "." + key, true);
        write();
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