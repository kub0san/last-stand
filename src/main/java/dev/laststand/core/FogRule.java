package dev.laststand.core;

/** What the fog modifier does each second, kept free of Bukkit so it can be unit-tested. */
public final class FogRule {
    public enum Action { NONE, APPLY, CLEAR }

    private FogRule() {}

    /** @return APPLY at night while fog is active, CLEAR for players who are out, NONE otherwise */
    public static Action eachSecond(boolean fogModifier, boolean night, boolean out) {
        if (!fogModifier || !night) return Action.NONE;
        return out ? Action.CLEAR : Action.APPLY;
    }
}
