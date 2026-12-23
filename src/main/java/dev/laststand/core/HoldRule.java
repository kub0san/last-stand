package dev.laststand.core;

/** Pure hold-to-fire timing. No server state. */
public final class HoldRule {
    private HoldRule() {}

    /**
     * Whether a use seen at {@code lastUse} is still a hold at {@code now}. The grace covers
     * the client's repeat while the button stays down; 0 means no use was ever seen.
     */
    public static boolean holding(long lastUse, long now, long grace) {
        return lastUse != 0 && now - lastUse <= grace;
    }
}
