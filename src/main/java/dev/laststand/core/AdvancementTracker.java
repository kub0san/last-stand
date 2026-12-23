package dev.laststand.core;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure advancement progress: lifetime counters plus the ids already unlocked.
 * Advancements are lifetime, so nothing resets between matches.
 */
public final class AdvancementTracker {
    /** Immutable snapshot of one player's advancement progress. */
    public record Progress(Map<Criterion, Integer> counters, Set<String> unlocked) {
        public Progress {
            counters = Map.copyOf(counters);
            unlocked = Set.copyOf(unlocked);
        }

        public static Progress empty() { return new Progress(Map.of(), Set.of()); }
        public int counter(Criterion criterion) { return counters.getOrDefault(criterion, 0); }
        public boolean unlocked(String id) { return unlocked.contains(id); }
    }

    private AdvancementTracker() {}

    /** Adds to one lifetime counter and unlocks every catalog advancement whose goal is met. */
    public static Progress record(Progress progress, Criterion criterion, int amount) {
        if (criterion == null || amount <= 0) return progress;
        Map<Criterion, Integer> counters = new EnumMap<>(Criterion.class);
        counters.putAll(progress.counters());
        counters.merge(criterion, amount, Integer::sum);
        Set<String> unlocked = new HashSet<>(progress.unlocked());
        for (Advancement advancement : AdvancementCatalog.all()) {
            if (advancement.criterion() == criterion && counters.get(criterion) >= advancement.goal()) {
                unlocked.add(advancement.id());
            }
        }
        return new Progress(counters, unlocked);
    }

    /** The catalog advancements that became unlocked between two snapshots. */
    public static List<Advancement> newlyUnlocked(Progress before, Progress after) {
        if (before.unlocked().equals(after.unlocked())) return List.of();
        List<Advancement> fresh = new ArrayList<>();
        for (Advancement advancement : AdvancementCatalog.all()) {
            if (after.unlocked().contains(advancement.id()) && !before.unlocked().contains(advancement.id())) {
                fresh.add(advancement);
            }
        }
        return fresh;
    }
}
