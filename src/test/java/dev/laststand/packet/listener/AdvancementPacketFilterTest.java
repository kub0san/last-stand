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
    void detectsLastStandAmongVanillaEntries() {
        assertTrue(AdvancementPacketFilter.containsLastStand(List.of(VANILLA, LAST_STAND)));
        assertFalse(AdvancementPacketFilter.containsLastStand(List.of(VANILLA, LOOKALIKE)));
        assertFalse(AdvancementPacketFilter.containsLastStand(List.of()));
    }

    @Test
    void keepsOnlyLastStandEntriesInOrder() {
        List<ResourceLocation> mixed = List.of(VANILLA, LAST_STAND, LOOKALIKE);

        assertEquals(List.of(LAST_STAND), AdvancementPacketFilter.lastStandOnly(mixed, id -> id));
        assertTrue(AdvancementPacketFilter.lastStandOnly(List.of(VANILLA, LOOKALIKE), id -> id).isEmpty());
    }

    @Test
    void handlesEmptyCollections() {
        assertFalse(AdvancementPacketFilter.containsLastStand(List.of()));
        assertTrue(AdvancementPacketFilter.lastStandOnly(List.<ResourceLocation>of(), id -> id).isEmpty());
    }
}
