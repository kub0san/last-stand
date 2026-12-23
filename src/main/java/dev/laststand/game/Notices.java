package dev.laststand.game;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

/** Action-bar notice queue: priority, TTL, coalescing identical messages. Main thread only. */
final class Notices {
    enum Priority { LOW, NORMAL, HIGH, CRITICAL }

    private record Notice(Player player, Priority priority, Component message, long expiresAt, boolean sticky) {
        boolean expired(long now) { return !sticky && now >= expiresAt; }
    }

    private final Map<UUID, Notice> live = new HashMap<>();
    private final Map<UUID, Notice> pending = new HashMap<>();

    void show(Player player, Priority priority, Component message, long ttlMillis) {
        show(player, priority, message, ttlMillis, false);
    }

    void show(Player player, Priority priority, Component message, long ttlMillis, boolean sticky) {
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        Notice next = new Notice(player, priority, message, now + ttlMillis, sticky);
        Notice current = live.get(id);
        if (current != null && !current.expired(now) && current.message().equals(message)) {
            live.put(id, next); // coalesce: the same text only refreshes
            player.sendActionBar(message);
            return;
        }
        if (current == null || current.expired(now) || priority.ordinal() >= current.priority().ordinal()) {
            live.put(id, next);
            pending.remove(id);
            player.sendActionBar(message);
            return;
        }
        Notice waiting = pending.get(id);
        if (waiting == null || priority.ordinal() > waiting.priority().ordinal()) pending.put(id, next);
    }

    /** Re-sends the live notice each second (the action bar fades), promoting anything queued. */
    void tick() {
        long now = System.currentTimeMillis();
        for (UUID id : live.keySet().toArray(UUID[]::new)) {
            Notice current = live.get(id);
            if (current.expired(now)) {
                Notice next = pending.remove(id);
                if (next == null) {
                    live.remove(id);
                    continue;
                }
                live.put(id, next);
                current = next;
            }
            if (!pending.containsKey(id)) current.player().sendActionBar(current.message());
        }
    }

    void clear(Player player) {
        live.remove(player.getUniqueId());
        pending.remove(player.getUniqueId());
    }
}
