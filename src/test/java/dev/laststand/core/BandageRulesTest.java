package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class BandageRulesTest {

    @Test
    void healsTenPercentOfMaxHealth() {
        assertEquals(2.0, BandageRules.healAmount(10.0, 20.0), 1e-9);
        assertEquals(4.0, BandageRules.healAmount(5.0, 40.0), 1e-9);
    }

    @Test
    void clampsToMissingHealth() {
        assertEquals(0.5, BandageRules.healAmount(19.5, 20.0), 1e-9);
        assertEquals(0.0, BandageRules.healAmount(20.0, 20.0), 1e-9);
        assertEquals(0.0, BandageRules.healAmount(10.0, 0.0), 1e-9);
    }

    @Test
    void needsHealChecksFullHealth() {
        assertFalse(BandageRules.needsHeal(20.0, 20.0));
        assertTrue(BandageRules.needsHeal(19.9, 20.0));
        assertFalse(BandageRules.needsHeal(5.0, 0.0));
    }

    @Test
    void progressBarFillsAcrossTheChannel() {
        assertEquals("Bandaging... [------]", BandageRules.progressBar(0));
        assertEquals("Bandaging... [######]", BandageRules.progressBar(30));
        assertEquals("Bandaging... [###---]", BandageRules.progressBar(15));
        // Clamps out-of-range tick counts.
        assertEquals("Bandaging... [------]", BandageRules.progressBar(-5));
        assertEquals("Bandaging... [######]", BandageRules.progressBar(999));
    }
}
