package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class AmbientRulesTest {
    private static final BlockPos EMIT = new BlockPos(0, 100, 0);
    private static final List<String> SOUNDS = List.of("amb.cave", "amb.wind");

    @Test void nullOrEmptyInputsPickNothing() {
        assertNull(AmbientRules.pick(List.of(), List.of(EMIT), 32, EMIT, new Random()));
        assertNull(AmbientRules.pick(SOUNDS, List.of(), 32, EMIT, new Random()));
        assertNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 0, EMIT, new Random()));
        assertNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 32, null, new Random()));
        assertNull(AmbientRules.pick(null, List.of(EMIT), 32, EMIT, new Random()));
    }

    @Test void listenerInRangeHearsASound() {
        Random random = new Random(42);
        String heard = AmbientRules.pick(SOUNDS, List.of(EMIT), 32, new BlockPos(10, 101, 10), random);
        assertNotNull(heard);
        assertTrue(SOUNDS.contains(heard));
    }

    @Test void listenerOutOfRangeHearsNothing() {
        assertNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 32, new BlockPos(40, 100, 0), new Random()));
        assertNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 32, new BlockPos(0, 200, 0), new Random()));
    }

    @Test void rangeIsExactAtTheBoundary() {
        // 32 blocks along x: exactly on the boundary square, still audible.
        assertNotNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 32, new BlockPos(32, 100, 0), new Random()));
        // 33 blocks along x: out.
        assertNull(AmbientRules.pick(SOUNDS, List.of(EMIT), 32, new BlockPos(33, 100, 0), new Random()));
    }

    @Test void anyEmitPointInRangeIsEnough() {
        List<BlockPos> points = List.of(new BlockPos(-100, 100, -100), new BlockPos(5, 100, 5));
        assertNotNull(AmbientRules.pick(SOUNDS, points, 16, new BlockPos(10, 100, 10), new Random()));
    }
}
