package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Random;
import org.junit.jupiter.api.Test;

class PlayerSpawnStrategyTest {
    @Test
    void parseAcceptsKnownStrategiesCaseInsensitivelyAndDefaultsToSpread() {
        assertEquals(PlayerSpawnStrategy.SPREAD, PlayerSpawnStrategy.parse(null));
        assertEquals(PlayerSpawnStrategy.SPREAD, PlayerSpawnStrategy.parse("  "));
        assertEquals(PlayerSpawnStrategy.SPREAD, PlayerSpawnStrategy.parse("Spread"));
        assertEquals(PlayerSpawnStrategy.RANDOM, PlayerSpawnStrategy.parse("RANDOM"));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpawnStrategy.parse("clustered"));
    }

    @Test
    void spreadUsesEverySpawnBeforeRepeating() {
        assertArrayEquals(new int[] {0, 1, 2}, PlayerSpawnStrategy.SPREAD.assign(3, 3, null));
        assertArrayEquals(new int[] {0, 1, 2, 0, 1}, PlayerSpawnStrategy.SPREAD.assign(3, 5, null));
        assertArrayEquals(new int[] {0}, PlayerSpawnStrategy.SPREAD.assign(4, 1, null));
        assertArrayEquals(new int[0], PlayerSpawnStrategy.SPREAD.assign(4, 0, null));
    }

    @Test
    void randomStaysInRangeAndIsDeterministicForASeed() {
        int[] first = PlayerSpawnStrategy.RANDOM.assign(4, 10, new Random(42));
        int[] second = PlayerSpawnStrategy.RANDOM.assign(4, 10, new Random(42));
        assertArrayEquals(first, second);
        for (int index : first) {
            assertTrue(index >= 0 && index < 4, "index out of range: " + index);
        }
        assertThrows(IllegalArgumentException.class, () -> PlayerSpawnStrategy.RANDOM.assign(2, 1, null));
    }

    @Test
    void rejectsInvalidCounts() {
        assertThrows(IllegalArgumentException.class, () -> PlayerSpawnStrategy.SPREAD.assign(0, 1, null));
        assertThrows(IllegalArgumentException.class, () -> PlayerSpawnStrategy.SPREAD.assign(1, -1, null));
    }
}
