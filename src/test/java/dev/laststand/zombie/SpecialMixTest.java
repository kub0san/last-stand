package dev.laststand.zombie;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SpecialMixTest {
    @Test
    void keepsTheWaveSizeAndUnlocksByNight() {
        for (int night = 1; night <= 15; night++) {
            for (int walkers : new int[]{0, 1, 5, 40}) {
                List<ZombieType> mix = SpecialMix.apply(night, walkers, Set.of(), new Random(night));
                assertEquals(walkers, mix.size());
                int n = night;
                assertTrue(mix.stream().allMatch(t -> SpecialMix.firstNight(t) <= n));
                assertTrue(Collections.frequency(mix, ZombieType.GUARDIAN) <= 2);
            }
        }
    }

    @Test
    void debutsShowUpAndDisabledTypesNeverDo() {
        assertTrue(SpecialMix.apply(6, 20, Set.of(), new Random(1)).contains(ZombieType.BOOMER));
        assertFalse(SpecialMix.apply(15, 60, Set.of(ZombieType.BOOMER), new Random(1)).contains(ZombieType.BOOMER));
    }
}
