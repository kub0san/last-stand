package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PathPolicyTest {
    private static final long WAITED = PathPolicy.FALLBACK_TICKS;

    @Test
    void onlyRepathsWhenNeeded() {
        assertTrue(PathPolicy.shouldRepath(true, false, true, WAITED), "target changed");
        assertTrue(PathPolicy.shouldRepath(false, true, true, WAITED), "goal moved");
        assertTrue(PathPolicy.shouldRepath(false, false, false, WAITED), "path lost");
        assertFalse(PathPolicy.shouldRepath(false, false, true, WAITED), "nothing changed: keep the path");
        assertFalse(PathPolicy.shouldRepath(true, true, false, WAITED - 1), "too soon");
    }

    @Test
    void doesNotRepathOnEveryTick() {
        for (long ticks = 0; ticks < PathPolicy.FALLBACK_TICKS; ticks++) {
            assertFalse(PathPolicy.shouldRepath(true, true, false, ticks), "tick " + ticks);
        }
    }
}
