package dev.laststand.packet.listener;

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
    void suppressesVanillaOnlyPackets() {
        assertTrue(AdvancementPacketFilter.suppressToast(List.of(VANILLA)));
        assertTrue(AdvancementPacketFilter.suppressToast(List.of(VANILLA, LOOKALIKE)));
        assertTrue(AdvancementPacketFilter.suppressToast(List.of()));
    }

    @Test
    void passesSyntheticOnlyPacketsThrough() {
        assertFalse(AdvancementPacketFilter.suppressToast(List.of(LAST_STAND)));
    }

    @Test
    void passesMixedPacketsThroughWithoutDroppingData() {
        // Explicit limitation: mixed packets are not expected (the sender sends isolated
        // updates). Rewriting them would discard unrelated vanilla entries, so they pass through.
        assertFalse(AdvancementPacketFilter.suppressToast(List.of(VANILLA, LAST_STAND)));
    }
}
