package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PerkRules;
import org.junit.jupiter.api.Test;

class PerkRulesTest {

    @Test
    void marksmanBoostsRangedDamageOnly() {
        assertEquals(6.9, PerkRules.rangedDamage(6.0, true), 1e-9);
        assertEquals(6.0, PerkRules.rangedDamage(6.0, false), 1e-9);
    }

    @Test
    void demolitionistBoostsExplosiveDamage() {
        assertEquals(7.5, PerkRules.explosiveDamage(6.0, true), 1e-9);
        assertEquals(6.0, PerkRules.explosiveDamage(6.0, false), 1e-9);
    }

    @Test
    void quickdrawShortensReloadAndNeverReachesZero() {
        assertEquals(23, PerkRules.reloadTicks(30, true));
        assertEquals(30, PerkRules.reloadTicks(30, false));
        assertEquals(1, PerkRules.reloadTicks(1, true));
        assertEquals(1, PerkRules.reloadTicks(0, true));
    }

    @Test
    void reinforcedAddsFourHealth() {
        assertEquals(24.0, PerkRules.maximumHealth(20, true), 1e-9);
        assertEquals(20.0, PerkRules.maximumHealth(20, false), 1e-9);
    }

    @Test
    void medicSpeedsRevives() {
        assertEquals(4, PerkRules.reviveSeconds(5, true));
        assertEquals(5, PerkRules.reviveSeconds(5, false));
        assertEquals(1, PerkRules.reviveSeconds(0, true));
    }

    @Test
    void adrenalineReducesIncomingDamage() {
        assertEquals(8.0, PerkRules.incomingDamage(10.0, true), 1e-9);
        assertEquals(10.0, PerkRules.incomingDamage(10.0, false), 1e-9);
    }

    @Test
    void paydayAddsFlatBonus() {
        assertEquals(200, PerkRules.nightReward(100, true));
        assertEquals(100, PerkRules.nightReward(100, false));
        assertEquals(0, PerkRules.nightReward(0, false));
    }

    @Test
    void scavengerBoostsKillRewardsWithRounding() {
        assertEquals(115, PerkRules.killReward(100, true));
        assertEquals(100, PerkRules.killReward(100, false));
        assertEquals(2, PerkRules.killReward(1, true));
        assertEquals(0, PerkRules.killReward(0, true));
    }

    @Test
    void quartermasterDiscountsAmmoCostRoundingUp() {
        assertEquals(80, PerkRules.ammoRestockCost(100, true));
        assertEquals(1, PerkRules.ammoRestockCost(1, true));
        assertEquals(100, PerkRules.ammoRestockCost(100, false));
        assertEquals(0, PerkRules.ammoRestockCost(0, true));
    }

    @Test
    void quartermasterOverflowStaysInIntRange() {
        // baseCost above Integer.MAX_VALUE; discount applied in long, then clamped
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(3_000_000_000L, true));
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(3_000_000_000L, false));
    }

    @Test
    void quartermasterDiscountExactAtLongBoundary() {
        // 2.4B discounted = 1.92B, fits in int
        assertEquals(1_920_000_000, PerkRules.ammoRestockCost(2_400_000_000L, true));
    }

    @Test
    void quartermasterOverflowAboveIntegerRange() {
        // baseCost * 80 would overflow int; long arithmetic must still discount correctly
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(3_000_000_000L, true));
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(3_000_000_000L, false));
    }

    @Test
    void quartermasterLongMaxDoesNotOverflow() {
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(Long.MAX_VALUE, true));
        assertEquals(Integer.MAX_VALUE, PerkRules.ammoRestockCost(Long.MAX_VALUE, false));
    }

    @Test
    void quartermasterRoundingAtLongValues() {
        // 7L -> ceil(5.6) = 6
        assertEquals(6, PerkRules.ammoRestockCost(7L, true));
        // 1_000_000_000L -> 800_000_000 exactly
        assertEquals(800_000_000, PerkRules.ammoRestockCost(1_000_000_000L, true));
    }
}