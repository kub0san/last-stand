package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class PerkProgressionTest {
    @Test
    void levelOneAtZeroXp() {
        assertEquals(1, PerkProgression.levelFor(0));
    }

    @Test
    void xpCurveIsMonotonic() {
        for (int l = 1; l < PerkProgression.MAX_LEVEL; l++) {
            assertTrue(PerkProgression.xpForLevel(l + 1) > PerkProgression.xpForLevel(l));
        }
    }

    @Test
    void levelForRoundTrips() {
        for (int l = 1; l <= PerkProgression.MAX_LEVEL; l++) {
            assertEquals(l, PerkProgression.levelFor(PerkProgression.xpForLevel(l)));
        }
    }

    @Test
    void threeLevelPerkCostsSixPointsInTotal() {
        assertEquals(6, PerkProgression.pointsSpentOn(3));
        assertEquals(3, PerkProgression.pointsCost(3));
    }

    @Test
    void matchXpCountsWinAndNights() {
        var rates = new PerkProgression.XpRates(40, 20, 2, 15, 100);
        assertEquals(40 + 20 * 3 + 2 * 5 + 15 * 1, PerkProgression.matchXp(rates, false, 3, 5, 1));
        assertEquals(40 + 20 * 15 + 100, PerkProgression.matchXp(rates, true, 15, 0, 0));
    }

    @Test
    void rulesNeverMakeADurationFree() {
        assertTrue(PerkRules.reducedTicks(40, 5.0) >= 1);
        assertTrue(PerkRules.ammoRestockCost(1, 0.9) >= 1);
    }

    @Test
    void slotAccessorsRejectInvalidIndex() {
        assertThrows(IllegalArgumentException.class, () -> PerkProgression.slotCategory(PerkProgression.SLOT_COUNT));
        assertThrows(IllegalArgumentException.class, () -> PerkProgression.slotUnlockLevel(-1));
    }
}
