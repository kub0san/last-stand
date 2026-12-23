package dev.laststand.core;

/** The downed/bleed/revive clocks, kept free of Bukkit so they can be unit-tested. */
public final class ReviveRule {
    /** One second of the downed loop: where the two clocks land and what that triggers. */
    public record Outcome(int progress, int bleedLeft, boolean revived, boolean out) {}

    private ReviveRule() {}

    /**
     * @param helper a standing sneaking player is reviving
     * @param progress revive seconds accumulated so far
     * @param needed revive seconds required
     * @param bleedLeft bleed seconds left
     */
    public static Outcome second(boolean helper, int progress, int needed, int bleedLeft) {
        return second(helper, progress, needed, bleedLeft, true);
    }

    /**
     * @param bleedCounts whether the bleed clock runs this second; it pauses by day
     */
    public static Outcome second(boolean helper, int progress, int needed, int bleedLeft, boolean bleedCounts) {
        if (helper) {
            int next = progress + 1;
            return new Outcome(next, bleedLeft, next >= needed, false);
        }
        if (!bleedCounts) return new Outcome(0, bleedLeft, false, false);
        int left = Math.max(0, bleedLeft - 1);
        return new Outcome(0, left, false, left == 0);
    }

    /** Ticks between heartbeats: 40 far from bleed-out, down to 10 when it is close. */
    public static int heartbeatTicks(int bleedLeft, int bleedSeconds) {
        if (bleedSeconds <= 0) return 10;
        int left = Math.clamp(bleedLeft, 0, bleedSeconds);
        return 10 + 30 * left / bleedSeconds;
    }

    /** Heartbeat pitch: low while the bleed is long, rising as it runs out. */
    public static float heartbeatPitch(int bleedLeft, int bleedSeconds) {
        if (bleedSeconds <= 0) return 1.5f;
        float left = Math.clamp(bleedLeft / (float) bleedSeconds, 0f, 1f);
        return 1.5f - 0.7f * left;
    }
}
