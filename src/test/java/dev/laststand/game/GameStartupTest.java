package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class GameStartupTest {

    @Test
    void startupRejectsDisabledM9() {
        assertFalse(Game.hasRequiredStartingWeapon(false));
    }

    @Test
    void startupAllowsEnabledM9() {
        assertTrue(Game.hasRequiredStartingWeapon(true));
    }
}
