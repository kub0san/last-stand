package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UtilityRulesTest {
    private static final BuildRules RULES = new BuildRules(
            new Cuboid(new BlockPos(0, 64, 0), new BlockPos(20, 80, 20)),
            List.of(new Cuboid(new BlockPos(8, 64, 8), new BlockPos(12, 80, 12))),
            Set.of("OAK_PLANKS"), 75);
    private static final UtilityRules.Limits ENABLED = new UtilityRules.Limits(true, 2);
    private static final BlockPos OPEN = new BlockPos(3, 65, 3);

    @Test
    void acceptsAClearSpotWithSolidGround() {
        assertEquals(UtilityRules.Placement.OK,
                UtilityRules.placement(ENABLED, 0, RULES, OPEN, true, true, true, false));
    }

    @Test
    void rejectsDisabledAndAtCapTypes() {
        assertEquals(UtilityRules.Placement.DISABLED,
                UtilityRules.placement(new UtilityRules.Limits(false, 2), 0, RULES, OPEN,
                        true, true, true, false));
        assertEquals(UtilityRules.Placement.LIMIT_REACHED,
                UtilityRules.placement(ENABLED, 2, RULES, OPEN, true, true, true, false));
        assertEquals(UtilityRules.Placement.LIMIT_REACHED,
                UtilityRules.placement(new UtilityRules.Limits(true, 0), 0, RULES, OPEN,
                        true, true, true, false));
    }

    @Test
    void respectsArenaHeightAndNoBuildZones() {
        assertEquals(UtilityRules.Placement.OUTSIDE_ARENA,
                UtilityRules.placement(ENABLED, 0, RULES, new BlockPos(-1, 65, 3),
                        true, true, true, false));
        assertEquals(UtilityRules.Placement.TOO_HIGH,
                UtilityRules.placement(ENABLED, 0, RULES, new BlockPos(3, 76, 3),
                        true, true, true, false));
        assertEquals(UtilityRules.Placement.NO_BUILD_ZONE,
                UtilityRules.placement(ENABLED, 0, RULES, new BlockPos(9, 65, 9),
                        true, true, true, false));
    }

    @Test
    void rejectsUnsupportedBlockedOrCrowdedSpots() {
        assertEquals(UtilityRules.Placement.BLOCKED,
                UtilityRules.placement(ENABLED, 0, RULES, OPEN, false, true, true, false));
        assertEquals(UtilityRules.Placement.BLOCKED,
                UtilityRules.placement(ENABLED, 0, RULES, OPEN, true, false, true, false));
        assertEquals(UtilityRules.Placement.BLOCKED,
                UtilityRules.placement(ENABLED, 0, RULES, OPEN, true, true, false, false));
        assertEquals(UtilityRules.Placement.BLOCKED,
                UtilityRules.placement(ENABLED, 0, RULES, OPEN, true, true, true, true));
    }

    @Test
    void blastDamageFallsOffToTheConfiguredEdgeValue() {
        assertEquals(45.0, UtilityRules.areaDamage(45, 0, 4.5, 0.4), 1e-9);
        assertEquals(45.0 * 0.7, UtilityRules.areaDamage(45, 2.25, 4.5, 0.4), 1e-9);
        assertEquals(45.0 * 0.4, UtilityRules.areaDamage(45, 4.5, 4.5, 0.4), 1e-9);
        assertEquals(0.0, UtilityRules.areaDamage(45, 4.51, 4.5, 0.4), 1e-9);
        assertEquals(0.0, UtilityRules.areaDamage(0, 0, 4.5, 0.4), 1e-9);
        assertEquals(0.0, UtilityRules.areaDamage(45, 0, 0, 0.4), 1e-9);
    }

    @Test
    void radiusAndEdgeFractionAreClamped() {
        assertTrue(UtilityRules.within(3, 4, 0, 5));
        assertFalse(UtilityRules.within(3.01, 4, 0, 5));
        assertFalse(UtilityRules.within(0, 0, 0, 0));
        assertEquals(45.0, UtilityRules.areaDamage(45, 0, 4.5, 2.0), 1e-9);
        assertEquals(0.0, UtilityRules.areaDamage(45, 4.5, 4.5, -1.0), 1e-9);
    }
}
