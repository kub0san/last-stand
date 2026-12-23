package dev.laststand.core;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Last tick each entity made progress, so an idle straggler can be told from one still working. */
public final class IdleTracker {
    private final Map<UUID, Long> lastProgress = new HashMap<>();

    public void track(UUID id, long tick) { lastProgress.putIfAbsent(id, tick); }

    public void progress(UUID id, long tick) { lastProgress.put(id, tick); }

    /** Ticks since the last progress, or -1 when the entity is not tracked. */
    public long idleTicks(UUID id, long now) {
        Long last = lastProgress.get(id);
        return last == null ? -1 : now - last;
    }

    public void remove(UUID id) { lastProgress.remove(id); }

    public void clear() { lastProgress.clear(); }
}
