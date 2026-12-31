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
    private static final ResourceLocation VANILLA_2 = new ResourceLocation(
            "minecraft", "story/mine_diamond");
    private static final ResourceLocation LAST_STAND = new ResourceLocation("laststand", "first_kill");
    private static final ResourceLocation LOOKALIKE = new ResourceLocation("laststand2", "first_kill");
    private static final ResourceLocation THIRD_PARTY = new ResourceLocation("otherplugin", "welcome");

    @Test
    void identifiesOnlyTheLastStandNamespace() {
        assertTrue(AdvancementPacketFilter.isLastStand(LAST_STAND));
        assertFalse(AdvancementPacketFilter.isLastStand(VANILLA));
        assertFalse(AdvancementPacketFilter.isLastStand(LOOKALIKE));
        assertFalse(AdvancementPacketFilter.isLastStand(null));
    }

    @Test
    void identifiesVanillaNamespace() {
        assertTrue(AdvancementPacketFilter.isVanilla(VANILLA));
        assertFalse(AdvancementPacketFilter.isVanilla(LAST_STAND));
        assertFalse(AdvancementPacketFilter.isVanilla(THIRD_PARTY));
        assertFalse(AdvancementPacketFilter.isVanilla(null));
    }

    @Test
    void vanillaOnlyHidesToast() {
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of(VANILLA)));
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of(VANILLA, VANILLA_2)));
        assertEquals(AdvancementPacketFilter.Decision.HIDE_TOAST,
                AdvancementPacketFilter.decide(List.of()));
    }

    @Test
    void thirdPartyNamespacesAreNeverHidden() {
        // #149: another plugin's advancement toast must survive for match participants.
        assertEquals(AdvancementPacketFilter.Decision.PASS,
                AdvancementPacketFilter.decide(List.of(THIRD_PARTY)));
        assertEquals(AdvancementPacketFilter.Decision.PASS,
                AdvancementPacketFilter.decide(List.of(LOOKALIKE)));
        // A vanilla + third-party packet is passed whole rather than clearing the shared flag,
        // because hiding would suppress the third-party toast too.
        assertEquals(AdvancementPacketFilter.Decision.PASS,
                AdvancementPacketFilter.decide(List.of(VANILLA, THIRD_PARTY)));
    }

    @Test
    void syntheticOnlyPassesThrough() {
        assertEquals(AdvancementPacketFilter.Decision.PASS,
                AdvancementPacketFilter.decide(List.of(LAST_STAND)));
    }

    @Test
    void mixedPacketsPassThroughAndAreFlaggedForDiagnostics() {
        assertEquals(AdvancementPacketFilter.Decision.PASS_MIXED,
                AdvancementPacketFilter.decide(List.of(VANILLA, LAST_STAND)));
        assertEquals(AdvancementPacketFilter.Decision.PASS_MIXED,
                AdvancementPacketFilter.decide(List.of(THIRD_PARTY, LAST_STAND)));
        assertTrue(AdvancementPacketFilter.isMixed(List.of(VANILLA, LAST_STAND)));
        assertFalse(AdvancementPacketFilter.isMixed(List.of(LAST_STAND)));
        assertFalse(AdvancementPacketFilter.isMixed(List.of(VANILLA)));
    }
}
