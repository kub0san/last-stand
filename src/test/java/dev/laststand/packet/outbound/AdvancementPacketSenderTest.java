package dev.laststand.packet.outbound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.protocol.player.ClientVersion;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementCatalog;
import dev.laststand.core.AdvancementTracker;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AdvancementPacketSenderTest {
    private static final ResourceLocation ROOT = AdvancementPacketSender.ROOT_ID;

    @Test
    void rootRequestIsRootlessWithBackgroundAndNoToast() {
        var request = AdvancementPacketSender.rootRequest();

        assertEquals(ROOT, request.id());
        assertNull(request.parent());
        assertFalse(request.reset());
        assertFalse(request.showAdvancements());
        assertFalse(request.showToast());
        assertNotNull(request.background());
        assertEquals("ROOT", request.criterion());
        assertEquals(List.of(List.of("ROOT")), request.requirements());
        assertEquals(0.0f, request.x());
        assertEquals(0.0f, request.y());
    }

    @Test
    void catalogRequestsAreIncrementalAndUseTheirLayoutParent() {
        for (Advancement advancement : AdvancementCatalog.all()) {
            var request = AdvancementPacketSender.request(advancement);

            assertEquals(AdvancementPacketSender.id(advancement), request.id());
            assertEquals(AdvancementPacketSender.layout(advancement).parent(), request.parent());
            assertNull(request.background(), "only the root owns the tab background");
            assertFalse(request.reset(), "awards must never reset client advancement state");
            assertTrue(request.showAdvancements());
            assertTrue(request.showToast());
            assertEquals(List.of(request.criterion()), request.requirements().get(0));
        }
    }

    @Test
    void awardRequestCriteriaAndRequirementsAgree() {
        var request = AdvancementPacketSender.request(AdvancementCatalog.all().get(0));

        assertEquals(List.of(request.criterion()), request.requirements().get(0));
        assertTrue(request.requirements().get(0).contains(request.criterion()));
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
    void everyCatalogEntryHasLayoutAndTreeRequest() {
        var requests = AdvancementPacketSender.treeRequests();
        assertEquals(AdvancementCatalog.all().size() + 1, requests.size());

        for (Advancement advancement : AdvancementCatalog.all()) {
            assertNotNull(AdvancementPacketSender.layout(advancement));
            assertTrue(requests.stream()
                    .anyMatch(request -> request.id().equals(AdvancementPacketSender.id(advancement))));
        }
    }

    @Test
    void treeIsRootedAndHasNoCycles() {
        var requests = AdvancementPacketSender.treeRequests();
        var root = requests.stream().filter(request -> request.id().equals(ROOT))
                .findFirst().orElseThrow();
        assertNull(root.parent());

        for (AdvancementPacketSender.AwardRequest request : requests) {
            if (request.id().equals(ROOT)) continue;
            assertNotNull(request.parent(), "catalog node without a parent: " + request.id());
            assertTrue(request.parent().equals(ROOT)
                            || requests.stream().anyMatch(other -> other.id().equals(request.parent())),
                    "unknown parent for " + request.id() + ": " + request.parent());
        }

        Set<ResourceLocation> visited = new HashSet<>();
        Deque<ResourceLocation> stack = new ArrayDeque<>();
        stack.push(ROOT);
        while (!stack.isEmpty()) {
            ResourceLocation current = stack.pop();
            assertTrue(visited.add(current), "cycle or duplicate node at " + current);
            for (AdvancementPacketSender.AwardRequest request : requests) {
                if (current.equals(request.parent())) stack.push(request.id());
            }
        }
        assertEquals(requests.size(), visited.size(), "every node must be reachable from the root");
    }

    @Test
    void treeNodesDoNotOverlap() {
        var requests = AdvancementPacketSender.treeRequests();
        Set<String> positions = new HashSet<>();
        for (AdvancementPacketSender.AwardRequest request : requests) {
            String position = request.x() + "," + request.y();
            assertTrue(positions.add(position), "duplicate node position " + position);
        }
        assertEquals(requests.size(), positions.size());
    }

    @Test
    void syncRequestSendsFullTreeWithRootAndUnlockedProgressOnly() {
        var progress = new AdvancementTracker.Progress(Map.of(),
                Set.of("first_kill", "win"));

        var sync = AdvancementPacketSender.syncRequest(progress);

        assertFalse(sync.reset());
        assertFalse(sync.showAdvancements());
        assertEquals(AdvancementPacketSender.treeRequests(), sync.definitions());
        assertTrue(sync.awardedCriteria().containsKey(ROOT));
        assertEquals("ROOT", sync.awardedCriteria().get(ROOT));

        for (Advancement advancement : AdvancementCatalog.all()) {
            ResourceLocation id = AdvancementPacketSender.id(advancement);
            boolean unlocked = progress.unlocked(advancement.id());
            assertEquals(unlocked, sync.awardedCriteria().containsKey(id),
                    "progress mismatch for " + advancement.id());
            if (unlocked) {
                assertEquals(advancement.criterion().name(), sync.awardedCriteria().get(id));
            }
        }
    }

    @Test
    void syncRequestWithEmptyProgressStillIncludesTheRoot() {
        var sync = AdvancementPacketSender.syncRequest(AdvancementTracker.Progress.empty());

        assertEquals(AdvancementPacketSender.treeRequests(), sync.definitions());
        assertTrue(sync.awardedCriteria().containsKey(ROOT));
        assertEquals(1, sync.awardedCriteria().size());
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
