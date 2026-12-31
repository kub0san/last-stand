package dev.laststand.core;

/**
 * Range policy for numeric config values. Pure Java (no Bukkit) so the clamping rules are unit
 * tested. The Game layer logs when a value is rejected and substitutes the documented default.
 *
 * <p>The important failure modes these prevent: {@code match.max-alive: 0} makes the spawn loop
 * never call confirm/skip and soft-locks the night, and {@code match.shop-health: 0} makes the
 * core objective dead on the first tick.
 */
public final class ConfigRules {
    private ConfigRules() {}

    /** Values that must be strictly positive (durations in seconds, counts, health). */
    public static int positiveOr(int raw, int fallback) {
        return raw >= 1 ? raw : fallback;
    }

    /** Values that may be zero (e.g. an immediate inter-assault break) but not negative. */
    public static int nonNegativeOr(int raw, int fallback) {
        return raw >= 0 ? raw : fallback;
    }
}
