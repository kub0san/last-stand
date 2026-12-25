package dev.laststand.core;

/** Hanging-decoration protection policy during a match. */
public final class HangingRules {
    private HangingRules() {}

    /**
     * @param matchRunning         a match is active
     * @param inArena              the hanging entity is in the active arena
     * @param removerIsParticipant the entity removing it is a participant
     * @return true when the break should be cancelled
     */
    public static boolean cancel(boolean matchRunning, boolean inArena, boolean removerIsParticipant) {
        return matchRunning && inArena && removerIsParticipant;
    }
}