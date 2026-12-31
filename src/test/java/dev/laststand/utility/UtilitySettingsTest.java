package dev.laststand.utility;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.UtilityType;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class UtilitySettingsTest {
    @Test
    void defaultsMatchTheDocumentedConfig() {
        UtilitySettings settings = UtilitySettings.load(new YamlConfiguration());
        assertTrue(settings.models);
        assertTrue(settings.enabled(UtilityType.SENTRY_GUN));
        assertEquals(3, settings.limits(UtilityType.SENTRY_GUN).maxActive());
        assertEquals(45.0, settings.tripmine.damage());
        assertEquals(6, settings.limits(UtilityType.TRIPMINE).maxActive());
        assertEquals(12.0, settings.floodlight.radius());
        assertEquals(3, settings.limits(UtilityType.FLOODLIGHT).maxActive());
    }

    @Test
    void configOverridesAndDisablesIndividualTypes() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("utilities.models", false);
        cfg.set("utilities.sentry.enabled", false);
        cfg.set("utilities.sentry.max-active", 5);
        cfg.set("utilities.tripmine.damage", 60.0);
        cfg.set("utilities.tripmine.edge-damage", 0.25);
        cfg.set("utilities.floodlight.radius", 20.0);

        UtilitySettings settings = UtilitySettings.load(cfg);
        assertFalse(settings.models);
        assertFalse(settings.enabled(UtilityType.SENTRY_GUN));
        assertEquals(5, settings.limits(UtilityType.SENTRY_GUN).maxActive());
        assertTrue(settings.enabled(UtilityType.TRIPMINE));
        assertEquals(60.0, settings.tripmine.damage());
        assertEquals(0.25, settings.tripmine.edgeDamage());
        assertEquals(20.0, settings.floodlight.radius());
    }

    @Test
    void unsafeValuesAreClampedOrFallBack() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("utilities.sentry.damage", -5.0);
        cfg.set("utilities.sentry.range", 0.0);
        cfg.set("utilities.sentry.fire-interval-ticks", 0);
        cfg.set("utilities.sentry.max-active", 0);
        cfg.set("utilities.tripmine.arm-ticks", -20);
        cfg.set("utilities.tripmine.edge-damage", 3.0);
        cfg.set("utilities.floodlight.slow-amplifier", 99);

        UtilitySettings settings = UtilitySettings.load(cfg);
        assertEquals(5.0, settings.sentry.damage());
        assertEquals(18.0, settings.sentry.range());
        assertEquals(1, settings.sentry.fireIntervalTicks());
        assertEquals(0, settings.limits(UtilityType.SENTRY_GUN).maxActive());
        assertEquals(0, settings.tripmine.armTicks());
        assertEquals(1.0, settings.tripmine.edgeDamage());
        assertEquals(4, settings.floodlight.slowAmplifier());
    }

    @Test
    void nanAndInfinityFallBackInsteadOfPoisoningTripmineBlasts() {
        YamlConfiguration cfg = new YamlConfiguration();
        cfg.set("utilities.tripmine.edge-damage", Double.NaN);
        cfg.set("utilities.tripmine.knockback", Double.POSITIVE_INFINITY);

        UtilitySettings settings = UtilitySettings.load(cfg);
        assertEquals(0.4, settings.tripmine.edgeDamage());
        assertEquals(0.7, settings.tripmine.knockback());

        cfg.set("utilities.tripmine.edge-damage", Double.NEGATIVE_INFINITY);
        cfg.set("utilities.tripmine.knockback", Double.NaN);
        settings = UtilitySettings.load(cfg);
        assertEquals(0.4, settings.tripmine.edgeDamage());
        assertEquals(0.7, settings.tripmine.knockback());
    }
}
