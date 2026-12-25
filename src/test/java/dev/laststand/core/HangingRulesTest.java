package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class HangingRulesTest {
    @Test
    void blocksOnlyParticipantRemovalsDuringAMatchInTheArena() {
        assertTrue(HangingRules.cancel(true, true, true));
        assertFalse(HangingRules.cancel(true, true, false), "non-participant removers are allowed");
        assertFalse(HangingRules.cancel(false, true, true), "no match: no protection");
        assertFalse(HangingRules.cancel(true, false, true), "outside the arena: no protection");
    }
}