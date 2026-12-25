package dev.laststand.packet.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.resources.ResourceLocation;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdvancementPacketFilterTest {
    private static final ResourceLocation VANILLA = new ResourceLocation(
            "minecraft", "adventure/_kill_three_armed_zombies");
    private static final ResourceLocation LAST_STAND = new ResourceLocation("laststand", "first_kill");
    private static final ResourceLocation LOOKALIKE = new ResourceLocation("laststand2", "first_kill");

    @Test
    void identifiesOnlyTheLastStandNamespace() {
        assertTrue(AdvancementPacketFilter.isLastStand(LAST_STAND));
        assertFalse(AdvancementPacketFilter.isLastStand(VANILLA));
        assertFalse(AdvancementPacketFilter.isLastStand(LOOKALIKE));
        assertFalse(AdvancementPacketFilter.isLastStand(null));
    }

    @Test
    void vanillaOnlyHidesToast() {
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of(VANILLA)));
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of(VANILLA, LOOKALIKE)));
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of()));
    }

    @Test
    void syntheticOnlyPassesThrough() {
        assertEquals(AdvancementPacketFilter.Decision.PASS,
                AdvancementPacketFilter.decide(List.of(LAST_STAND)));
    }

    @Test
    void mixedPassesThroughAndIsFlaggedForDiagnostics() {
        assertEquals(AdvancementPacketFilter.Decision.PASS_MIXED,
                AdvancementPacketFilter.decide(List.of(VANILLA, LAST_STAND)));
        assertTrue(AdvancementPacketFilter.isMixed(List.of(VANILLA, LAST_STAND)));
        assertFalse(AdvancementPacketFilter.isMixed(List.of(LAST_STAND)));
        assertFalse(AdvancementPacketFilter.isMixed(List.of(VANILLA)));
    }
}
