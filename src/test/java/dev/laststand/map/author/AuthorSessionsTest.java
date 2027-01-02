package dev.laststand.map.author;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AuthorSessionsTest {

    private final AuthorSessions sessions = new AuthorSessions();
    private final UUID alice = UUID.randomUUID();
    private final UUID bob = UUID.randomUUID();

    @Test
    void startCreatesSessionAndMapLock() {
        AuthorSession session = sessions.start(alice, "dockyard");
        assertSame(session, sessions.get(alice));
        assertEquals(alice, sessions.lockOwner("dockyard"));
    }

    @Test
    void startingAnotherMapMovesTheLockAndReleasesTheOldMap() {
        sessions.start(alice, "dockyard");
        sessions.start(alice, "warehouse");

        assertEquals(alice, sessions.lockOwner("warehouse"));
        assertNull(sessions.lockOwner("dockyard"));
        assertEquals("warehouse", sessions.get(alice).mapId());
    }

    @Test
    void endReleasesSessionAndLock() {
        sessions.start(alice, "dockyard");
        AuthorSession ended = sessions.end(alice);
        assertEquals("dockyard", ended.mapId());
        assertNull(sessions.get(alice));
        assertNull(sessions.lockOwner("dockyard"));
    }

    @Test
    void otherOnlineAuthorHoldsTheLockButOfflineOwnerDoesNotBlock() {
        sessions.start(alice, "dockyard");

        assertTrue(sessions.lockedByOtherOnline("dockyard", bob, owner -> owner.equals(alice)));
        // Owner offline: the lock is stale and must not block Bob.
        assertFalse(sessions.lockedByOtherOnline("dockyard", bob, owner -> false));
        // The same player is never blocked by their own lock.
        assertFalse(sessions.lockedByOtherOnline("dockyard", alice, owner -> true));
    }

    @Test
    void wandCornersNormalizeIntoCuboidRegardlessOfClickOrder() {
        AuthorSession session = sessions.start(alice, "m");
        session.setCorner1(new BlockPos(10, 70, 10));
        session.setCorner2(new BlockPos(0, 64, 0));

        Cuboid selection = session.selection();
        assertEquals(new BlockPos(0, 64, 0), selection.min());
        assertEquals(new BlockPos(10, 70, 10), selection.max());
    }

    @Test
    void selectionIsNullUntilBothCornersSet() {
        AuthorSession session = sessions.start(alice, "m");
        assertNull(session.selection());
        session.setCorner1(new BlockPos(1, 64, 1));
        assertNull(session.selection());
    }
}
