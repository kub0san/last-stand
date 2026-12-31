package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Lobby protection policy (#124). */
class LobbyRulesTest {

    @Test
    void damageInLobbyWorldIsCancelled() {
        assertTrue(LobbyRules.cancelDamage(true));
        assertFalse(LobbyRules.cancelDamage(false));
    }

    @Test
    void respawnRoutingCoversJoinedWaitingPlayersAndLobbyDeaths() {
        // Non-participant always goes to lobby.
        assertTrue(LobbyRules.routeRespawn(false, false, false));
        // Joined participant waiting in LOBBY phase (the old code excluded them via inMatch).
        assertTrue(LobbyRules.routeRespawn(true, true, false));
        // Participant who physically died in the lobby world.
        assertTrue(LobbyRules.routeRespawn(true, false, true));
        // Active-match participant dying in the arena keeps default respawn.
        assertFalse(LobbyRules.routeRespawn(true, false, false));
    }

    @Test
    void naturalSpawnsBlockedOnlyInLobby() {
        assertTrue(LobbyRules.blockNaturalSpawn(true, true));
        assertFalse(LobbyRules.blockNaturalSpawn(false, true));
        assertFalse(LobbyRules.blockNaturalSpawn(true, false));
    }
}
