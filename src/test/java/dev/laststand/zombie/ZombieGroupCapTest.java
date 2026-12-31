package dev.laststand.zombie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import dev.laststand.map.SpawnGroup;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * The max-alive spawn-group cap must count live zombies, not every zombie ever spawned into the
 * group. Before #123 the groupOf association survived death, so a capped group stayed full for
 * the whole match after its first maxAlive kills.
 */
class ZombieGroupCapTest {
    private static final String GROUP = "lane";

    private SpawnGroup cappedGroup(int maxAlive) {
        return new SpawnGroup(GROUP, List.of(new BlockPos(0, 64, 0)), 0, 1, false,
                1, 99, Set.of(), Set.of(), 3, 4, 4, 4, 0, 99, maxAlive);
    }

    @Test
    void deadZombiesDoNotConsumeTheGroupCap() {
        SpawnGroup group = cappedGroup(2);
        Map<UUID, String> groupOf = new HashMap<>();
        Set<UUID> alive = new LinkedHashSet<>();

        UUID a = UUID.randomUUID();
        UUID b = UUID.randomUUID();
        groupOf.put(a, GROUP);
        groupOf.put(b, GROUP);
        alive.add(a);
        alive.add(b);

        int players = 1;
        assertEquals(2, ZombieSpawner.countGroupAlive(alive, groupOf, GROUP));
        assertFalse(group.eligible(players, ZombieSpawner.countGroupAlive(alive, groupOf, GROUP)));

        // Both zombies are killed: onDeath removes them from the live map and their association.
        alive.remove(a);
        alive.remove(b);
        groupOf.remove(a);
        groupOf.remove(b);

        int afterDeaths = ZombieSpawner.countGroupAlive(alive, groupOf, GROUP);
        assertEquals(0, afterDeaths);
        assertTrue(group.eligible(players, afterDeaths),
                "group must accept spawns again once its zombies are dead");
    }

    @Test
    void staleAssociationsForDeadIdsAreIgnoredEvenIfNotCleaned() {
        // Defense in depth: even if a death path ever leaves a stale groupOf entry behind,
        // counting through the live id set must not let it consume cap room.
        SpawnGroup group = cappedGroup(1);
        Map<UUID, String> groupOf = new HashMap<>();
        Set<UUID> alive = new LinkedHashSet<>();

        UUID dead = UUID.randomUUID();
        UUID live = UUID.randomUUID();
        groupOf.put(dead, GROUP); // leaked association from an older lifecycle path
        groupOf.put(live, GROUP);
        alive.add(live);

        assertEquals(1, ZombieSpawner.countGroupAlive(alive, groupOf, GROUP));
        assertFalse(group.eligible(1, ZombieSpawner.countGroupAlive(alive, groupOf, GROUP)));

        alive.remove(live); // live zombie dies but its groupOf entry is somehow retained
        int count = ZombieSpawner.countGroupAlive(alive, groupOf, GROUP);
        assertEquals(0, count, "stale groupOf entries for non-live ids must not be counted");
        assertTrue(group.eligible(1, count));
    }

    @Test
    void countsOnlyTheRequestedGroup() {
        Map<UUID, String> groupOf = new HashMap<>();
        Set<UUID> alive = new LinkedHashSet<>();
        UUID inLane = UUID.randomUUID();
        UUID inYard = UUID.randomUUID();
        groupOf.put(inLane, "lane");
        groupOf.put(inYard, "yard");
        alive.add(inLane);
        alive.add(inYard);

        assertEquals(1, ZombieSpawner.countGroupAlive(alive, groupOf, "lane"));
        assertEquals(1, ZombieSpawner.countGroupAlive(alive, groupOf, "yard"));
        assertEquals(0, ZombieSpawner.countGroupAlive(alive, groupOf, "missing"));
    }
}
