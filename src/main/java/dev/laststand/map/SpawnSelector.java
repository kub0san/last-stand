package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Picks a spawn group/location for a zombie type. Pure selection; surface validation is separate. */
public final class SpawnSelector {
    private SpawnSelector() {}

    public static BlockPos pick(MapDefinition map, int night, String modifier, String zombieType) {
        List<SpawnGroup> active = new ArrayList<>();
        int total = 0;
        for (SpawnGroup g : map.spawnGroups()) {
            if (!g.active(night, modifier, zombieType)) continue;
            active.add(g);
            total += g.weight();
        }
        List<SpawnGroup> pool = active.isEmpty() ? map.spawnGroups() : active;
        if (active.isEmpty()) {
            total = 0;
            for (SpawnGroup g : pool) total += g.weight();
        }
        int roll = ThreadLocalRandom.current().nextInt(Math.max(1, total));
        SpawnGroup chosen = pool.get(0);
        int sum = 0;
        for (SpawnGroup g : pool) {
            sum += g.weight();
            if (roll < sum) { chosen = g; break; }
        }
        List<BlockPos> locs = chosen.locations();
        return locs.get(ThreadLocalRandom.current().nextInt(locs.size()));
    }

    public static SpawnGroup groupFor(MapDefinition map, int night, String modifier, String zombieType) {
        List<SpawnGroup> active = new ArrayList<>();
        int total = 0;
        for (SpawnGroup g : map.spawnGroups()) {
            if (!g.active(night, modifier, zombieType)) continue;
            active.add(g);
            total += g.weight();
        }
        List<SpawnGroup> pool = active.isEmpty() ? map.spawnGroups() : active;
        if (active.isEmpty()) {
            total = 0;
            for (SpawnGroup g : pool) total += g.weight();
        }
        int roll = ThreadLocalRandom.current().nextInt(Math.max(1, total));
        int sum = 0;
        for (SpawnGroup g : pool) {
            sum += g.weight();
            if (roll < sum) return g;
        }
        return pool.get(pool.size() - 1);
    }
}
