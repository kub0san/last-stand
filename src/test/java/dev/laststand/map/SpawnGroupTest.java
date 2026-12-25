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
}
