package dev.laststand.core;

/** Pure decision for the Thick Fog post-effect, kept free of Bukkit so it can be unit-tested. */
public final class FogRule {
    private FogRule() {}

    /**
     * @return true when Thick Fog should be shown: the fog modifier is active, it is night, and
     *         the participant is not OUT (spectators included). Downed players keep the fog.
     */
    public static boolean desired(boolean fogModifier, boolean night, boolean out) {
        return fogModifier && night && !out;
    }
}
