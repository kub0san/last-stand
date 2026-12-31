package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GameStartupTest {

    @Test
    void startupRejectsMissingM9() {
        assertFalse(Game.hasRequiredStartingWeapon(false, false));
    }

    @Test
    void startupRejectsDisabledM9() {
        assertFalse(Game.hasRequiredStartingWeapon(true, false));
    }

    @Test
    void startupAllowsEnabledM9() {
        assertTrue(Game.hasRequiredStartingWeapon(true, true));
    }

    @Test
    void dryStartIsOnlyAllowedWithZeroPlayers() {
        // #147: 'dry' is the zero-player console simulation and must not run for joined players.
        assertTrue(Game.dryStartAllowed(true, 0));
        assertFalse(Game.dryStartAllowed(true, 1));
        assertFalse(Game.dryStartAllowed(true, 4));
        // A normal start is unaffected by player count.
        assertTrue(Game.dryStartAllowed(false, 0));
        assertTrue(Game.dryStartAllowed(false, 8));
    }
}
