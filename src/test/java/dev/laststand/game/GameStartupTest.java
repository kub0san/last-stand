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
}
