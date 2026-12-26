package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ZombieAnimTest {
    @Test void modelNamesMatchFiles() {
        assertEquals("zombie_walker", ZombieAnim.modelName("WALKER"));
        assertEquals("zombie_longarm", ZombieAnim.modelName("LONGARM"));
    }

    @Test void locomotionPicksWalkIdleAndClimb() {
        assertEquals("walk", ZombieAnim.locomotion(0.4, 0, false));
        assertEquals("idle", ZombieAnim.locomotion(0.01, 0, false));
        assertEquals("climb", ZombieAnim.locomotion(0.01, 0.3, true));
        assertEquals("idle", ZombieAnim.locomotion(0.01, 0.3, false), "only climbers climb");
    }

    @Test void onlyLocomotionLoops() {
        assertTrue(ZombieAnim.loops("idle"));
        assertFalse(ZombieAnim.loops("attack"));
    }
}
