package dev.laststand.packet.outbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementCatalog;
import dev.laststand.core.Criterion;
import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdvancementPacketSenderTest {
    @Test
    void awardRequestIsRootIncrementalWithToast() {
        Advancement advancement = AdvancementCatalog.all().get(0);

        var request = AdvancementPacketSender.request(advancement);

        // These are the values award() passes to the wrapper in constructor order:
        // reset, addedAdvancements, removedAdvancements, progress, showAdvancements.
        assertNull(request.parent()); // root advancement, not self-parented
        assertFalse(request.reset()); // incremental update, never clears client state
        assertTrue(request.showAdvancements()); // packet-wide toast flag
        assertEquals("laststand", request.id().getNamespace());
        assertEquals(advancement.id(), request.id().getKey());
    }

    @Test
    void awardRequestCriteriaAndRequirementsAgree() {
        var request = AdvancementPacketSender.request(AdvancementCatalog.all().get(0));

        assertEquals(List.of(request.criterion()), request.requirements().get(0));
        assertTrue(request.requirements().get(0).contains(request.criterion()));
    }

    @Test
    void awardRequestKeepsPresentationMetadata() {
        Advancement advancement = new Advancement("first_kill", "First Blood", "Kill your first zombie",
                "IRON_SWORD", Criterion.FIRST_KILL, 1);

        var request = AdvancementPacketSender.request(advancement);

        assertEquals("First Blood", request.title());
        assertEquals("Kill your first zombie", request.description());
        assertEquals("IRON_SWORD", request.icon());
        assertEquals("FIRST_KILL", request.criterion());
    }

    @Test
    void catalogRequestsAreComplete() {
        for (Advancement advancement : AdvancementCatalog.all()) {
            var request = AdvancementPacketSender.request(advancement);
            assertFalse(request.title().isBlank());
            assertFalse(request.description().isBlank());
            assertFalse(request.icon().isBlank());
            assertEquals(List.of(request.criterion()), request.requirements().get(0));
        }
    }

    @Test
    void iconVersionPrefersTheRecipientClientVersion() {
        var recipient = ClientVersion.V_26_4;
        var server = ClientVersion.V_26_3;

        assertEquals(recipient, AdvancementPacketSender.resolveIconVersion(recipient, server));
    }

    @Test
    void iconVersionDoesNotForceTheLatestReleaseForOlderSupportedClients() {
        assertEquals(ClientVersion.V_26_3,
                AdvancementPacketSender.resolveIconVersion(ClientVersion.V_26_3, ClientVersion.V_26_4));
    }

    @Test
    void iconVersionFallsBackToTheServerVersionForUnknownRecipients() {
        assertEquals(ClientVersion.V_26_3,
                AdvancementPacketSender.resolveIconVersion(ClientVersion.UNKNOWN, ClientVersion.V_26_3));
        assertEquals(ClientVersion.V_26_3,
                AdvancementPacketSender.resolveIconVersion(null, ClientVersion.V_26_3));
    }
}
