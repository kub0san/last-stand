package dev.laststand.packet.outbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementCatalog;
import dev.laststand.core.Criterion;
import org.junit.jupiter.api.Test;

class AdvancementPacketSenderTest {
    @Test
    void idsUseTheDedicatedLastStandNamespace() {
        Advancement advancement = AdvancementCatalog.all().get(0);

        var id = AdvancementPacketSender.id(advancement);

        assertEquals("laststand", id.getNamespace());
        assertEquals(advancement.id(), id.getKey());
    }

    @Test
    void presentationKeepsTitleDescriptionIconAndCriterion() {
        Advancement advancement = new Advancement("first_kill", "First Blood", "Kill your first zombie",
                "IRON_SWORD", Criterion.FIRST_KILL, 1);

        var presentation = AdvancementPacketSender.presentation(advancement);

        assertEquals("First Blood", presentation.title());
        assertEquals("Kill your first zombie", presentation.description());
        assertEquals("IRON_SWORD", presentation.icon());
        assertEquals("FIRST_KILL", presentation.criterion());
    }

    @Test
    void catalogPresentationIsComplete() {
        for (Advancement advancement : AdvancementCatalog.all()) {
            var presentation = AdvancementPacketSender.presentation(advancement);
            assertEquals(advancement.title(), presentation.title());
            assertEquals(advancement.description(), presentation.description());
            assertEquals(advancement.icon(), presentation.icon());
            assertEquals(advancement.criterion().name(), presentation.criterion());
            assertNotEquals("", presentation.icon());
        }
    }

    @Test
    void syntheticIdsAreNotVanillaAdvancements() {
        Advancement advancement = AdvancementCatalog.all().get(0);

        assertNotEquals("minecraft:" + advancement.id(),
                AdvancementPacketSender.id(advancement).toString());
        assertTrue(AdvancementPacketSender.id(advancement).getNamespace().equals("laststand"));
    }
}
