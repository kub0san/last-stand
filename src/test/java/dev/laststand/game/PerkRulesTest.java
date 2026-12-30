package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PerkRules;
import org.junit.jupiter.api.Test;

class PerkRulesTest {

    @Test
    void reducedTicksHonoursCutAndFloor() {
        assertEquals(15, PerkRules.reducedTicks(30, 0.5));
        assertEquals(3, PerkRules.reducedTicks(30, 5.0)); // cut is capped at 0.9
        assertEquals(1, PerkRules.reducedTicks(1, 0.5));
        assertEquals(1, PerkRules.reducedTicks(0, 0.5));
    }

    @Test
    void reducedTicksNeverReachesZero() {
        assertTrue(PerkRules.reducedTicks(40, 5.0) >= 1);
    }

    @Test
    void reviveSecondsIsAReducedTicks() {
        assertEquals(PerkRules.reducedTicks(5, 0.5), PerkRules.reviveSeconds(5, 0.5));
        assertEquals(5, PerkRules.reviveSeconds(5, 0.0));
    }

    @Test
    void refillTicksDividesByTheSpeedMultiplier() {
        assertEquals(20.0, PerkRules.refillTicks(40, 1.0), 1e-9);
        assertEquals(40.0, PerkRules.refillTicks(40, 0.0), 1e-9);
    }

    @Test
    void maximumHealthAddsTheBonus() {
        assertEquals(24.0, PerkRules.maximumHealth(20, 4.0), 1e-9);
        assertEquals(20.0, PerkRules.maximumHealth(20, -1.0), 1e-9);
    }

    @Test
    void walkSpeedMultiplies() {
        assertEquals(0.2 * 1.5, PerkRules.walkSpeed(0.2, 0.5), 1e-9);
        assertEquals(0.2, PerkRules.walkSpeed(0.2, -1.0), 1e-9);
    }

    @Test
    void incomingDamageAppliesTheCut() {
        assertEquals(5.0, PerkRules.incomingDamage(10.0, 0.5), 1e-9);
        assertEquals(1.0, PerkRules.incomingDamage(10.0, 5.0), 1e-9); // cut capped at 0.9
    }

    @Test
    void nightRewardAddsFlatBonus() {
        assertEquals(150, PerkRules.nightReward(100, 50));
        assertEquals(100, PerkRules.nightReward(100, 0));
        assertEquals(0, PerkRules.nightReward(0, 0));
    }

    @Test
    void killRewardRoundsUp() {
        assertEquals(150, PerkRules.killReward(100, 0.5));
        assertEquals(2, PerkRules.killReward(1, 0.5));
        assertEquals(0, PerkRules.killReward(0, 0.5));
    }

    @Test
    void bandageHealClampsToMissingHealth() {
        assertEquals(3.0, PerkRules.bandageHeal(5.0, 0.5, 3.0), 1e-9);
        assertEquals(0.0, PerkRules.bandageHeal(5.0, 0.0, 0.0), 1e-9);
    }

    @Test
    void ammoRestockCostDiscountsFloorAndNeverRoundsDownToZero() {
        assertEquals(80, PerkRules.ammoRestockCost(100, 0.2));
        assertEquals(1, PerkRules.ammoRestockCost(1, 0.9));
        assertEquals(100, PerkRules.ammoRestockCost(100, -0.5));
        assertEquals(0, PerkRules.ammoRestockCost(0, 0.5));
    }
}
