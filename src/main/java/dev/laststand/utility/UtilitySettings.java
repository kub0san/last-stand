package dev.laststand.utility;

import dev.laststand.core.UtilityRules;
import dev.laststand.core.UtilityType;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;

/** Config-backed tuning for the deployable utility system. */
final class UtilitySettings {
    record Sentry(boolean enabled, int maxActive, double damage, double range, int fireIntervalTicks, int rounds) {}
    record Tripmine(boolean enabled, int maxActive, int armTicks, double triggerRadius, double blastRadius,
                    double damage, double edgeDamage, double knockback) {}
    record Floodlight(boolean enabled, int maxActive, double radius, int slowAmplifier) {}

    final boolean models;
    final Sentry sentry;
    final Tripmine tripmine;
    final Floodlight floodlight;
    private final Map<UtilityType, UtilityRules.Limits> limits = new EnumMap<>(UtilityType.class);

    private UtilitySettings(boolean models, Sentry sentry, Tripmine tripmine, Floodlight floodlight) {
        this.models = models;
        this.sentry = sentry;
        this.tripmine = tripmine;
        this.floodlight = floodlight;
        limits.put(UtilityType.SENTRY_GUN, new UtilityRules.Limits(sentry.enabled, sentry.maxActive));
        limits.put(UtilityType.TRIPMINE, new UtilityRules.Limits(tripmine.enabled, tripmine.maxActive));
        limits.put(UtilityType.FLOODLIGHT, new UtilityRules.Limits(floodlight.enabled, floodlight.maxActive));
    }

    static UtilitySettings load(FileConfiguration cfg) {
        return new UtilitySettings(
                cfg.getBoolean("utilities.models", true),
                new Sentry(
                        cfg.getBoolean("utilities.sentry.enabled", true),
                        cfg.getInt("utilities.sentry.max-active", 3),
                        positive(cfg.getDouble("utilities.sentry.damage", 5.0), 5.0),
                        positive(cfg.getDouble("utilities.sentry.range", 18.0), 18.0),
                        Math.max(1, cfg.getInt("utilities.sentry.fire-interval-ticks", 10)),
                        Math.max(1, cfg.getInt("utilities.sentry.rounds", 80))),
                new Tripmine(
                        cfg.getBoolean("utilities.tripmine.enabled", true),
                        cfg.getInt("utilities.tripmine.max-active", 6),
                        Math.max(0, cfg.getInt("utilities.tripmine.arm-ticks", 20)),
                        positive(cfg.getDouble("utilities.tripmine.trigger-radius", 1.8), 1.8),
                        positive(cfg.getDouble("utilities.tripmine.blast-radius", 4.5), 4.5),
                        positive(cfg.getDouble("utilities.tripmine.damage", 45.0), 45.0),
                        bounded(cfg.getDouble("utilities.tripmine.edge-damage", 0.4), 0.4, 0.0, 1.0),
                        nonNegative(cfg.getDouble("utilities.tripmine.knockback", 0.7), 0.7)),
                new Floodlight(
                        cfg.getBoolean("utilities.floodlight.enabled", true),
                        cfg.getInt("utilities.floodlight.max-active", 3),
                        positive(cfg.getDouble("utilities.floodlight.radius", 12.0), 12.0),
                        Math.clamp(cfg.getInt("utilities.floodlight.slow-amplifier", 0), 0, 4)));
    }

    UtilityRules.Limits limits(UtilityType type) {
        return limits.get(type);
    }

    boolean enabled(UtilityType type) {
        return limits.get(type).enabled();
    }

    private static double positive(double value, double fallback) {
        return Double.isFinite(value) && value > 0 ? value : fallback;
    }

    private static double nonNegative(double value, double fallback) {
        return Double.isFinite(value) && value >= 0 ? value : fallback;
    }

    private static double bounded(double value, double fallback, double min, double max) {
        return Double.isFinite(value) ? Math.clamp(value, min, max) : fallback;
    }
}
