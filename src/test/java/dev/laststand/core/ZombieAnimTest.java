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

    @Test void deathAnimationMatchesTheDamageSourceWithAGenericFallback() {
        assertEquals("death_burn", ZombieAnim.deathAnimation("BURN"));
        assertEquals("death_burn", ZombieAnim.deathAnimation("FIRE_TICK"));
        assertEquals("death_burn", ZombieAnim.deathAnimation("lava"));
        assertEquals("death_explode", ZombieAnim.deathAnimation("EXPLODE"));
        assertEquals("death_explode", ZombieAnim.deathAnimation("ENTITY_EXPLOSION"));
        assertEquals("death_explode", ZombieAnim.deathAnimation("block_explosion"));
        assertEquals("death", ZombieAnim.deathAnimation("ENTITY_ATTACK"));
        assertEquals("death", ZombieAnim.deathAnimation("PROJECTILE"));
        assertEquals("death", ZombieAnim.deathAnimation(null));
        assertEquals("death", ZombieAnim.deathAnimation("  "));
    }
}
