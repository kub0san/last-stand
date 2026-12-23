package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ReviveRuleTest {
    @Test
    void helperCountsUpAndFreezesTheBleed() {
        ReviveRule.Outcome o = ReviveRule.second(true, 2, 5, 12);
        assertEquals(3, o.progress());
        assertEquals(12, o.bleedLeft());
        assertFalse(o.revived());
        assertFalse(o.out());
    }

    @Test
    void revivedExactlyAtNeeded() {
        assertTrue(ReviveRule.second(true, 4, 5, 3).revived());
        assertFalse(ReviveRule.second(true, 3, 5, 3).revived());
    }

    @Test
    void noHelperResetsProgressAndBleeds() {
        ReviveRule.Outcome o = ReviveRule.second(false, 3, 5, 12);
        assertEquals(0, o.progress());
        assertEquals(11, o.bleedLeft());
        assertFalse(o.revived());
        assertFalse(o.out());
    }

    @Test
    void outAtZeroAndNeverNegative() {
        ReviveRule.Outcome o = ReviveRule.second(false, 0, 5, 1);
        assertEquals(0, o.bleedLeft());
        assertTrue(o.out());
        o = ReviveRule.second(false, 0, 5, 0);
        assertEquals(0, o.bleedLeft());
        assertTrue(o.out());
    }

    @Test
    void bleedPausesWhenItDoesNotCount() {
        ReviveRule.Outcome o = ReviveRule.second(false, 3, 5, 1, false);
        assertEquals(0, o.progress());
        assertEquals(1, o.bleedLeft());
        assertFalse(o.out());
        // a helper still revives while the bleed is paused
        assertTrue(ReviveRule.second(true, 4, 5, 1, false).revived());
    }

    @Test
    void sequenceMatchesTheOldLoop() {
        // helper, helper, none, none with bleed 2: revive wins before the bleed can.
        boolean[] helper = {true, true, false, false};
        int progress = 0, bleed = 2;
        boolean revived = false, out = false;
        for (boolean h : helper) {
            ReviveRule.Outcome o = ReviveRule.second(h, progress, 2, bleed);
            progress = o.progress();
            bleed = o.bleedLeft();
            revived |= o.revived();
            out |= o.out();
            if (revived || out) break; // the participant leaves DOWNED, later seconds never run
        }
        assertTrue(revived);
        assertFalse(out);
        assertEquals(2, bleed);
    }

    @Test
    void heartbeatSpeedsUpAndStaysInRange() {
        int previous = Integer.MAX_VALUE;
        for (int left = 30; left >= 0; left--) {
            int ticks = ReviveRule.heartbeatTicks(left, 30);
            assertTrue(ticks >= 10 && ticks <= 40, "ticks " + ticks);
            assertTrue(ticks <= previous, "not slower at " + left);
            previous = ticks;
        }
        assertEquals(40, ReviveRule.heartbeatTicks(30, 30));
        assertEquals(10, ReviveRule.heartbeatTicks(0, 30));
    }

    @Test
    void heartbeatPitchRisesAsTheBleedFalls() {
        float previous = 0f;
        for (int left = 30; left >= 0; left--) {
            float pitch = ReviveRule.heartbeatPitch(left, 30);
            assertTrue(pitch >= previous, "not higher at " + left);
            previous = pitch;
        }
        assertEquals(1.5f, ReviveRule.heartbeatPitch(0, 30), 0.0001f);
    }
}
