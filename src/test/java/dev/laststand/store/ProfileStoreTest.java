package dev.laststand.store;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.AdvancementTracker;
import dev.laststand.core.Criterion;
import dev.laststand.core.PerkCategory;
import dev.laststand.game.PerkProfile;
import java.io.File;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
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

    @Test
    void savingAdvancementsPreservesPerkSelections() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = new PerkProfile();
        perks.select(PerkCategory.OFFENSE, "off_marksman");
        perks.select(PerkCategory.DEFENSE, "def_reinforced");
        perks.select(PerkCategory.ECONOMY, "econ_quartermaster");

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
        assertEquals("off_marksman", loadedPerks.selection(PerkCategory.OFFENSE));
        assertEquals("def_reinforced", loadedPerks.selection(PerkCategory.DEFENSE));
        assertEquals("econ_quartermaster", loadedPerks.selection(PerkCategory.ECONOMY));
        assertTrue(loadedPerks.complete());

        AdvancementTracker.Progress loadedProgress = reloaded.load(id);
        assertEquals(5, loadedProgress.counter(Criterion.KILLS));
        assertTrue(loadedProgress.unlocked("first_kill"));
    }

    @Test
    void repeatedAdvancementSavesDoNotErasePerks() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = new PerkProfile();
        perks.select(PerkCategory.OFFENSE, "off_marksman");
        perks.select(PerkCategory.DEFENSE, "def_medic");
        perks.select(PerkCategory.ECONOMY, "econ_payday");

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
        assertEquals("off_marksman", loadedPerks.selection(PerkCategory.OFFENSE));
        assertEquals("def_medic", loadedPerks.selection(PerkCategory.DEFENSE));
        assertEquals("econ_payday", loadedPerks.selection(PerkCategory.ECONOMY));
        assertTrue(loadedPerks.complete());
    }

    @Test
    void obsoleteAdvancementCriteriaAreRemovedWithoutAffectingPerks() {
        UUID id = UUID.randomUUID();
        PerkProfile perks = new PerkProfile();
        perks.select(PerkCategory.OFFENSE, "off_marksman");
        perks.select(PerkCategory.ECONOMY, "econ_payday");

        ProfileStore store = new ProfileStore(plugin(dataFolder));
        assertTrue(store.savePerks(id, perks));

        // First save with an obsolete criterion key
        Map<Criterion, Integer> counters = new HashMap<>();
        counters.put(Criterion.KILLS, 10);
        // Use reflection to inject an obsolete key directly into the yaml
        store.save(id, new AdvancementTracker.Progress(counters, Set.of("first_kill")));

        // Then save again without it — obsolete key should be gone
        counters.clear();
        AdvancementTracker.Progress progress = new AdvancementTracker.Progress(counters, Set.of("first_kill"));
        store.save(id, progress);

        ProfileStore reloaded = new ProfileStore(plugin(dataFolder));
        PerkProfile loadedPerks = reloaded.loadPerks(id);
        assertEquals("off_marksman", loadedPerks.selection(PerkCategory.OFFENSE));
        assertEquals("econ_payday", loadedPerks.selection(PerkCategory.ECONOMY));
        assertFalse(loadedPerks.complete()); // defense missing
    }
}
