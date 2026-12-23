package dev.laststand.core;

/** Kill payout decisions, kept free of Bukkit so they can be unit-tested. */
public final class Rewards {
    private Rewards() {}

    /** @return the cash a kill pays; 0 when the match is idle, the killer is no participant, or the reward is not positive */
    public static int forKill(boolean matchRunning, boolean killerIsParticipant, int reward) {
        if (!matchRunning || !killerIsParticipant) return 0;
        return Math.max(0, reward);
    }
}
