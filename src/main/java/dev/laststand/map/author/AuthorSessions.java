package dev.laststand.map.author;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Pure registry of studio sessions and per-map edit locks. One admin has at most one session;
 * one map has at most one online author. Online-owner detection is supplied by the caller so the
 * lock policy can be unit-tested without a server.
 */
public final class AuthorSessions {

    private final Map<UUID, AuthorSession> byPlayer = new HashMap<>();
    private final Map<String, UUID> locks = new HashMap<>();

    public AuthorSession get(UUID player) {
        return byPlayer.get(player);
    }

    public UUID lockOwner(String mapId) {
        return locks.get(mapId);
    }

    /** True when another currently-online player owns the map lock. */
    public boolean lockedByOtherOnline(String mapId, UUID player, Predicate<UUID> online) {
        UUID owner = locks.get(mapId);
        return owner != null && !owner.equals(player) && online.test(owner);
    }

    /** Starts (or replaces) the player's session for a map and acquires its lock. */
    public AuthorSession start(UUID player, String mapId) {
        AuthorSession previous = byPlayer.remove(player);
        if (previous != null) locks.remove(previous.mapId(), player);
        locks.put(mapId, player);
        AuthorSession session = new AuthorSession(player, mapId);
        byPlayer.put(player, session);
        return session;
    }

    /** Ends the player's session and releases its map lock. */
    public AuthorSession end(UUID player) {
        AuthorSession session = byPlayer.remove(player);
        if (session != null) locks.remove(session.mapId(), player);
        return session;
    }

    public Collection<AuthorSession> all() {
        return Collections.unmodifiableCollection(byPlayer.values());
    }
}
