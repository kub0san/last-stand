package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RewardsTest {
    @Test
    void paysOnlyDuringAMatchToParticipants() {
        assertEquals(50, Rewards.forKill(true, true, 50));
        assertEquals(0, Rewards.forKill(false, true, 50));
        assertEquals(0, Rewards.forKill(true, false, 50));
        assertEquals(0, Rewards.forKill(true, true, -5));
    }
}
