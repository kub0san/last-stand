package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class CombatRulesTest {
    @Test
    void inactiveMatchesAllowEverything() {
        assertFalse(CombatRules.cancel(false, true, true, true, true, true, false));
        assertFalse(CombatRules.cancel(false, false, false, false, false, false, true));
    }

    @Test
    void hangingEntitiesAreProtectedWhileAMatchRuns() {
        assertTrue(CombatRules.cancel(true, false, false, false, false, false, true));
        assertTrue(CombatRules.cancel(true, true, true, true, true, true, true));
    }

    @Test
    void activePlayersAreProtectedFromNonParticipantPlayers() {
        assertTrue(CombatRules.cancel(true, true, true, true, false, false, false));
    }

    @Test
    void mobsStillDamageParticipants() {
        assertFalse(CombatRules.cancel(true, true, true, false, false, false, false));
    }

    @Test
    void participantsCannotHurtOtherPlayers() {
        assertTrue(CombatRules.cancel(true, true, false, true, true, true, false));
        assertTrue(CombatRules.cancel(true, true, true, true, false, false, false));
    }

    @Test
    void nonParticipantsMayFightEachOther() {
        assertFalse(CombatRules.cancel(true, true, false, true, false, true, false));
        assertFalse(CombatRules.cancel(true, true, false, false, false, false, false));
    }

    @Test
    void downedParticipantsCannotDamageEntities() {
        assertTrue(CombatRules.cancel(true, false, false, true, true, false, false));
        assertFalse(CombatRules.cancel(true, false, false, true, true, true, false));
        assertFalse(CombatRules.cancel(true, false, false, false, false, false, false));
    }
}