package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/** Reloaded config timings/health must reach the Match state machine (#118). */
class MatchConfigureTest {

    @Test
    void configureUpdatesNightCurveAndStartingShopHealth() {
        Match match = new Match(15, 300, 1000, 60, 24, 400);

        match.configure(20, 240, 500, 40, 10, 300);

        assertEquals(40, match.nightSeconds(1));
        assertEquals(50, match.nightSeconds(2));
        assertEquals(300, match.nightSeconds(100), "night length stays capped by the new max");

        match.start(); // LOBBY -> DAY copies the configured shop max into current health
        assertEquals(500, match.shop());
    }

    @Test
    void configureIsRefusedOutsideLobby() {
        Match match = new Match(15, 300, 1000, 60, 24, 400);
        match.start();
        assertThrows(IllegalStateException.class,
                () -> match.configure(20, 240, 500, 40, 10, 300),
                "mid-match configure would desync the night curve from the live HUD (#171)");
        assertEquals(60, match.nightSeconds(1));
    }
}
