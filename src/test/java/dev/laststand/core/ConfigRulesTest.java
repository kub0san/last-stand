package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** Range policy for numeric config values (#134). */
class ConfigRulesTest {

    @Test
    void positiveValuesPassThrough() {
        assertEquals(30, ConfigRules.positiveOr(30, 100));
        assertEquals(1, ConfigRules.positiveOr(1, 100));
    }

    @Test
    void zeroAndNegativeFallBackForPositiveSettings() {
        // max-alive 0 used to soft-lock the spawn loop; shop-health 0 caused instant defeat.
        assertEquals(30, ConfigRules.positiveOr(0, 30));
        assertEquals(1000, ConfigRules.positiveOr(-5, 1000));
        assertEquals(5, ConfigRules.positiveOr(Integer.MIN_VALUE, 5));
    }

    @Test
    void nonNegativeAllowsZeroButNotNegatives() {
        assertEquals(0, ConfigRules.nonNegativeOr(0, 15)); // immediate inter-assault break
        assertEquals(15, ConfigRules.nonNegativeOr(-1, 15));
        assertEquals(3, ConfigRules.nonNegativeOr(3, 15));
    }
}
