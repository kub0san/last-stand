package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpawnGroupTest {
    @Test
    void rejectsEmptyLocations() {
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(), 1, 1, true, 1, 99,
                Set.of(), Set.of(), 3, 4, 4, 4));
    }

    @Test
    void rejectsBadRadiusOrWeight() {
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)), -1, 1, true, 1, 99,
                Set.of(), Set.of(), 3, 4, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)), 1, 0, true, 1, 99,
                Set.of(), Set.of(), 3, 4, 4, 4));
    }

    @Test
    void rejectsOverflowSizedRadiusAndWeight() {
        // #133: Integer.MAX_VALUE radius overflowed nextInt(-r, r+1); #139: huge weights overflowed the sum.
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)),
                Integer.MAX_VALUE, 1, true, 1, 99, Set.of(), Set.of(), 3, 4, 4, 4));
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)),
                4, Integer.MAX_VALUE, true, 1, 99, Set.of(), Set.of(), 3, 4, 4, 4));
        // Values just over the documented caps are rejected; normal values pass.
        assertThrows(IllegalArgumentException.class, () -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)),
                SpawnGroup.MAX_RADIUS + 1, 1, true, 1, 99, Set.of(), Set.of(), 3, 4, 4, 4));
        assertDoesNotThrow(() -> new SpawnGroup("g", List.of(new BlockPos(0,0,0)),
                SpawnGroup.MAX_RADIUS, SpawnGroup.MAX_WEIGHT, true, 1, 99, Set.of(), Set.of(), 3, 4, 4, 4));
    }
}
