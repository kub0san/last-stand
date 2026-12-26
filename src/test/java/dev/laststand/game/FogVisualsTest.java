package dev.laststand.game;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

import dev.laststand.game.FogVisuals.Result;

class FogVisualsTest {
    private static final UUID ALICE = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID BOB = UUID.fromString("00000000-0000-0000-0000-000000000002");

    private final Map<UUID, Boolean> online = new HashMap<>();
    private final Map<UUID, Boolean> packed = new HashMap<>();
    private final Map<UUID, Result> results = new HashMap<>();
    private final List<String> actions = new ArrayList<>();
    private final long[] now = {0L};
    private final long retryDelay = 1_000_000_000L; // 1s in this fake clock

    private final FogVisuals controller = new FogVisuals(
            Logger.getLogger("FogVisualsTest"),
            id -> packed.getOrDefault(id, false),
            id -> online.getOrDefault(id, false),
            (action, id) -> {
                actions.add(action + ":" + id);
                return results.getOrDefault(id, Result.APPLIED);
            },
            () -> now[0],
            retryDelay);

    private void online(UUID id, boolean value) {
        online.put(id, value);
    }

    private void packed(UUID id, boolean value) {
        packed.put(id, value);
    }

    private void fail(UUID id) {
        results.put(id, Result.FAILED);
    }

    private void advance(long nanos) {
        now[0] += nanos;
    }

    @Test
    void addsWhenDesiredAndPackLoaded() {
        online(ALICE, true);
        packed(ALICE, true);

        controller.sync(ALICE, true);

        assertEquals(List.of("add:" + ALICE), actions);
        assertTrue(controller.isActive(ALICE));
    }

    @Test
    void doesNotAddTwice() {
        online(ALICE, true);
        packed(ALICE, true);

        controller.sync(ALICE, true);
        controller.sync(ALICE, true);

        assertEquals(1, actions.size());
        assertTrue(controller.isActive(ALICE));
    }

    @Test
    void doesNotAddBeforePackLoaded() {
        online(ALICE, true);
        packed(ALICE, false);

        controller.sync(ALICE, true);

        assertFalse(controller.isActive(ALICE));
        assertTrue(actions.isEmpty());
    }

    @Test
    void doesNotAddWhenPlayerOffline() {
        online(ALICE, false);
        packed(ALICE, true);

        controller.sync(ALICE, true);

        assertFalse(controller.isActive(ALICE));
        assertTrue(actions.isEmpty());
    }

    @Test
    void removesWhenNoLongerDesired() {
        online(ALICE, true);
        packed(ALICE, true);
        controller.sync(ALICE, true);
        actions.clear();

        controller.sync(ALICE, false);

        assertEquals(List.of("remove:" + ALICE), actions);
        assertFalse(controller.isActive(ALICE));
    }

    @Test
    void dropsOfflinePlayerWithoutCommand() {
        online(ALICE, true);
        packed(ALICE, true);
        controller.sync(ALICE, true);
        actions.clear();
        online(ALICE, false);

        controller.sync(ALICE, false);

        assertFalse(controller.isActive(ALICE));
        assertTrue(actions.isEmpty());
    }

    @Test
    void removesWhenPackStopsLoading() {
        online(ALICE, true);
        packed(ALICE, true);
        controller.sync(ALICE, true);
        actions.clear();
        packed(ALICE, false);

        controller.sync(ALICE, true);

        assertEquals(List.of("remove:" + ALICE), actions);
        assertFalse(controller.isActive(ALICE));
    }

    @Test
    void clearAllRemovesEveryone() {
        online(ALICE, true);
        online(BOB, true);
        packed(ALICE, true);
        packed(BOB, true);
        controller.sync(ALICE, true);
        controller.sync(BOB, true);
        actions.clear();

        controller.clearAll();

        assertEquals(2, actions.size());
        assertTrue(actions.stream().allMatch(a -> a.startsWith("remove:")));
        assertFalse(controller.isActive(ALICE));
        assertFalse(controller.isActive(BOB));
    }

    @Test
    void clearsOfflinePlayerInClearAllWithoutCommand() {
        online(ALICE, true);
        online(BOB, true);
        packed(ALICE, true);
        packed(BOB, true);
        controller.sync(ALICE, true);
        controller.sync(BOB, true);
        online(BOB, false);
        actions.clear();

        controller.clearAll();

        assertEquals(1, actions.size());
        assertEquals(List.of("remove:" + ALICE), actions);
        assertFalse(controller.isActive(ALICE));
        assertFalse(controller.isActive(BOB));
    }

    @Test
    void retriesAddAfterFailure() {
        online(ALICE, true);
        packed(ALICE, true);
        fail(ALICE);

        controller.sync(ALICE, true);
        assertFalse(controller.isActive(ALICE));
        assertEquals(1, actions.size());

        controller.sync(ALICE, true); // still within the retry window
        assertEquals(1, actions.size());

        results.remove(ALICE);
        advance(retryDelay + 1);
        controller.sync(ALICE, true);

        assertEquals(2, actions.size());
        assertEquals("add:" + ALICE, actions.get(1));
        assertTrue(controller.isActive(ALICE));
    }

    @Test
    void retriesRemoveAfterFailure() {
        online(ALICE, true);
        packed(ALICE, true);
        controller.sync(ALICE, true);
        actions.clear();
        fail(ALICE);

        controller.sync(ALICE, false);
        assertTrue(controller.isActive(ALICE));
        assertEquals(1, actions.size());

        controller.sync(ALICE, false); // still within the retry window
        assertEquals(1, actions.size());

        results.remove(ALICE);
        advance(retryDelay + 1);
        controller.sync(ALICE, false);

        assertEquals(2, actions.size());
        assertEquals("remove:" + ALICE, actions.get(1));
        assertFalse(controller.isActive(ALICE));
    }

    @Test
    void dropsStateWhenExecutorReportsOffline() {
        online(ALICE, true);
        packed(ALICE, true);
        controller.sync(ALICE, true);
        actions.clear();
        results.put(ALICE, Result.OFFLINE);

        controller.sync(ALICE, false);

        assertFalse(controller.isActive(ALICE));
        assertEquals(List.of("remove:" + ALICE), actions);
    }
}
