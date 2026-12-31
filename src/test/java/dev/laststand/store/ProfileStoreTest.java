package dev.laststand.store;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.core.PerkProgression;
import dev.laststand.game.PerkProfile;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProfileStoreTest {

    @TempDir File dataFolder;

    private static Plugin plugin(File dataFolder) {
        return (Plugin) Proxy.newProxyInstance(Plugin.class.getClassLoader(),
                new Class<?>[]{Plugin.class},
                new PluginHandler(dataFolder));
    }

    private static final class PluginHandler implements InvocationHandler {
        private final File dataFolder;

        PluginHandler(File dataFolder) {
            this.dataFolder = dataFolder;
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "getDataFolder": return dataFolder;
                case "getLogger": return Logger.getLogger("profile-store-test");
                case "isEnabled": return true;
                case "getName": return "laststand-test";
                case "onLoad": case "onEnable": case "onDisable": return null;
                default: return defaultValue(method.getReturnType());
            }
        }

        private static Object defaultValue(Class<?> type) {
            if (type.isPrimitive()) {
                if (type == boolean.class) return false;
                if (type == int.class) return 0;
                if (type == long.class) return 0L;
                if (type == double.class) return 0.0;
                if (type == float.class) return 0.0f;
            }
            return null;
        }
    }

    /** Builds a profile with three one-level perks equipped in slots 0, 1 and 2. */
    private PerkProfile equippedProfile() {
        PerkProfile perks = new PerkProfile();
        perks.setXp(PerkProgression.xpForLevel(15)); // level 15: slots 0..2 unlocked, 14 points
        perks.putLevel("off_marksman", 1);
        perks.putLevel("def_reinforced", 1);
        perks.putLevel("util_resupply", 1);
        perks.putSlot(0, "off_marksman");
        perks.putSlot(1, "def_reinforced");
        perks.putSlot(2, "util_resupply");
        return perks;
    }

    @Test
    void savingAdvancementsPreservesPerkSelections() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = equippedProfile();

        ProfileStore store = new ProfileStore(plugin(dataFolder));
        assertTrue(store.savePerks(id, perks), "perk save should succeed");

        // Now save advancement progress — this must not erase the perks.
        Map<Criterion, Integer> counters = new HashMap<>();
        counters.put(Criterion.KILLS, 5);
        AdvancementTracker.Progress progress = new AdvancementTracker.Progress(counters, Set.of("first_kill"));
        store.save(id, progress);

        // Reload from disk and verify both survive.
        ProfileStore reloaded = new ProfileStore(plugin(dataFolder));
        PerkProfile loadedPerks = reloaded.loadPerks(id);
        assertEquals(1, loadedPerks.perkLevel("off_marksman"));
        assertEquals(1, loadedPerks.perkLevel("def_reinforced"));
        assertEquals(1, loadedPerks.perkLevel("util_resupply"));
        assertEquals("off_marksman", loadedPerks.slot(0));
        assertEquals("def_reinforced", loadedPerks.slot(1));
        assertEquals("util_resupply", loadedPerks.slot(2));
        assertTrue(loadedPerks.isEquipped("off_marksman"));
        assertTrue(loadedPerks.isEquipped("def_reinforced"));
        assertTrue(loadedPerks.isEquipped("util_resupply"));

        AdvancementTracker.Progress loadedProgress = reloaded.load(id);
        assertEquals(5, loadedProgress.counter(Criterion.KILLS));
        assertTrue(loadedProgress.unlocked("first_kill"));
    }

    @Test
    void repeatedAdvancementSavesDoNotErasePerks() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = new PerkProfile();
        perks.setXp(PerkProgression.xpForLevel(5)); // level 5: slots 0..1 unlocked
        perks.putLevel("off_marksman", 1);
        perks.putLevel("def_medic", 1);
        perks.putSlot(0, "off_marksman");
        perks.putSlot(1, "def_medic");

        ProfileStore store = new ProfileStore(plugin(dataFolder));
        assertTrue(store.savePerks(id, perks));

        // Save advancement progress multiple times (as happens during a match)
        for (int i = 0; i < 3; i++) {
            Map<Criterion, Integer> counters = new HashMap<>();
            counters.put(Criterion.KILLS, i + 1);
            AdvancementTracker.Progress progress = new AdvancementTracker.Progress(counters, Set.of());
            store.save(id, progress);
        }

        ProfileStore reloaded = new ProfileStore(plugin(dataFolder));
        PerkProfile loadedPerks = reloaded.loadPerks(id);
        assertEquals(1, loadedPerks.perkLevel("off_marksman"));
        assertEquals(1, loadedPerks.perkLevel("def_medic"));
        assertEquals("off_marksman", loadedPerks.slot(0));
        assertEquals("def_medic", loadedPerks.slot(1));
        assertTrue(loadedPerks.isEquipped("off_marksman"));
        assertTrue(loadedPerks.isEquipped("def_medic"));
    }

    @Test
    void legacyPerkSelectionsMigrateToLevelsAndSlots() throws Exception {
        UUID id = UUID.randomUUID();
        String yaml = "players:\n  " + id + ":\n    perks:\n      OFFENSE: off_marksman\n"
                + "      DEFENSE: def_reinforced\n      UTILITY: util_resupply\n      ECONOMY: econ_quartermaster\n";
        Files.writeString(new File(dataFolder, "profiles.yml").toPath(), yaml);
        ProfileStore store = new ProfileStore(plugin(dataFolder));
        PerkProfile loaded = store.loadPerks(id);
        assertEquals(1, loaded.perkLevel("off_marksman"));
        assertEquals(1, loaded.perkLevel("def_reinforced"));
        assertEquals(1, loaded.perkLevel("util_resupply"));
        assertEquals(1, loaded.perkLevel("econ_quartermaster"));
        assertEquals("off_marksman", loaded.slot(0));
        assertEquals("def_reinforced", loaded.slot(1));
        assertEquals("util_resupply", loaded.slot(2));
        assertEquals("econ_quartermaster", loaded.slot(3));
        assertTrue(loaded.isSlotUnlocked(0));
        assertTrue(loaded.isSlotUnlocked(1));
        assertTrue(loaded.isSlotUnlocked(2));
        assertTrue(loaded.isSlotUnlocked(3));
        assertTrue(loaded.isEquipped("econ_quartermaster"));
    }

    @Test
    void obsoleteAdvancementCriteriaAreRemovedWithoutAffectingPerks() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = new PerkProfile();
        perks.setXp(PerkProgression.xpForLevel(2)); // level 2: slot 0 unlocked, 1 point
        perks.putLevel("off_marksman", 1);
        perks.putSlot(0, "off_marksman");

        ProfileStore store = new ProfileStore(plugin(dataFolder));
        assertTrue(store.savePerks(id, perks));

        // First save with an obsolete criterion key
        Map<Criterion, Integer> counters = new HashMap<>();
        counters.put(Criterion.KILLS, 10);
        store.save(id, new AdvancementTracker.Progress(counters, Set.of("first_kill")));

        // Then save again without it — obsolete key should be gone
        counters.clear();
        store.save(id, new AdvancementTracker.Progress(counters, Set.of("first_kill")));

        ProfileStore reloaded = new ProfileStore(plugin(dataFolder));
        PerkProfile loadedPerks = reloaded.loadPerks(id);
        assertEquals("off_marksman", loadedPerks.slot(0));
        assertNull(loadedPerks.slot(1)); // defense missing
    }

    @Test
    void corruptProfileIsQuarantinedWithUniqueNamesAcrossRepeatedBoots() throws Exception {
        File profiles = new File(dataFolder, "profiles.yml");
        for (int i = 0; i < 2; i++) {
            Files.writeString(profiles.toPath(), "players:\n  - [unclosed");
            new ProfileStore(plugin(dataFolder));
            assertFalse(profiles.exists(), "corrupt profiles.yml must be moved aside");
        }
        String[] quarantined = dataFolder.list((d, name) -> name.startsWith("profiles.yml.corrupt."));
        assertNotNull(quarantined);
        assertEquals(2, quarantined.length, "each corrupt boot must preserve its own evidence (#158)");
    }

    @Test
    void staleTmpIsCleanedOnBoot() throws Exception {
        File tmp = new File(dataFolder, "profiles.yml.tmp");
        Files.writeString(tmp.toPath(), "half-written");
        new ProfileStore(plugin(dataFolder));
        assertFalse(tmp.exists(), "a crash-left .tmp must be removed on boot (#201)");
    }
}
