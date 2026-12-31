package dev.laststand.core;

/**
 * Pure policy for the dedicated lobby world: it is a safe staging area, never the survival
 * overworld. Bukkit event wiring lives in the game/arena listeners; these predicates are unit tested.
 */
public final class LobbyRules {
    private LobbyRules() {}

    /** Every form of player damage in the lobby world is cancelled (PvP, mobs, fall, void). */
    public static boolean cancelDamage(boolean victimInLobbyWorld) {
        return victimInLobbyWorld;
    }

    /**
     * Where a death should respawn into the lobby spawn. True for non-participants, for anyone who
     * dies while the match is in LOBBY phase (joined-but-waiting players included), and for a death
     * that physically happened in the lobby world.
     */
    public static boolean routeRespawn(boolean inMatch, boolean lobbyPhase, boolean deathInLobbyWorld) {
        return deathInLobbyWorld || lobbyPhase || !inMatch;
    }

    /** Natural mob spawning is blocked in the lobby world (the plugin also sets the gamerule). */
    public static boolean blockNaturalSpawn(boolean lobbyWorld, boolean naturalOrReinforcement) {
        return lobbyWorld && naturalOrReinforcement;
    }
}
