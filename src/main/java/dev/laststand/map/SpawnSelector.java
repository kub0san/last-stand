package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Picks a spawn group for a zombie type. Pure selection; surface validation is separate. */
public final class SpawnSelector {
    private SpawnSelector() {}

    /** @return eligible group, or null when no group allows this night/modifier/type. */
    public static SpawnGroup groupFor(MapDefinition map, int night, String modifier, String zombieType) {
        return groupFor(map, night, modifier, zombieType, -1);
    }

    /**
     * @return eligible group respecting night/modifier/type and player-count conditions, or null when
     *         no group matches. Pass {@code players < 0} to ignore player-count conditions.
     */
    public static SpawnGroup groupFor(MapDefinition map, int night, String modifier, String zombieType, int players) {
        List<SpawnGroup> active = new ArrayList<>();
        int total = 0;
        for (SpawnGroup g : map.spawnGroups()) {
            if (!g.active(night, modifier, zombieType)) continue;
            if (!g.eligible(players, 0)) continue;
            active.add(g);
            total += g.weight();
        }
        if (active.isEmpty() || total <= 0) return null;
        int roll = ThreadLocalRandom.current().nextInt(total);
        int sum = 0;
        for (SpawnGroup g : active) {
            sum += g.weight();
            if (roll < sum) return g;
        }
        return active.get(active.size() - 1);
    }

    public static BlockPos location(SpawnGroup group) {
        List<BlockPos> locs = group.locations();
        return locs.get(ThreadLocalRandom.current().nextInt(locs.size()));
    }
}
