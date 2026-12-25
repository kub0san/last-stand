package dev.laststand.core;

/** Match combat decisions, kept free of Bukkit so they can be unit-tested. */
public final class CombatRules {
    private CombatRules() {}

    /**
     * @param matchRunning        a match is active
     * @param victimIsPlayer      the victim is a player
     * @param victimIsParticipant the victim is a participant in the match
     * @param attackerIsPlayer    the damager is a player (projectiles resolved to their shooter)
     * @param attackerIsParticipant the attacker is a participant
     * @param attackerStanding    the attacker is a standing participant
     * @param hangingInArena      the victim is a hanging entity in the arena
     * @return true when the damage should be cancelled
     */
    public static boolean cancel(boolean matchRunning, boolean victimIsPlayer, boolean victimIsParticipant,
                          boolean attackerIsPlayer, boolean attackerIsParticipant,
                          boolean attackerStanding, boolean hangingInArena) {
        if (!matchRunning) return false;
        if (hangingInArena) return true;
        // Only players are restricted: mobs such as zombies must still damage participants.
        if (!attackerIsPlayer) return false;
        if (victimIsPlayer && victimIsParticipant) return true;
        if (victimIsPlayer) return attackerIsParticipant;
        return attackerIsParticipant && !attackerStanding;
    }
}