package dev.laststand.game;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.LongSupplier;
import java.util.function.Predicate;
import java.util.logging.Logger;

/**
 * Per-player Thick Fog post-effect controller.
 *
 * <p>The controller owns only the desired-state machine: it asks the injected command executor to
 * add or remove {@value #EFFECT} and never touches Bukkit itself. The plugin supplies the
 * pack-loaded/online predicates and an executor that dispatches {@code /posteffect}. This keeps
 * the state machine unit-testable without a server.</p>
 *
 * <p>{@code /posteffect add/remove} manages one effect and preserves unrelated post effects, so
 * this controller never replaces a player's full effect list. It only issues commands when the
 * desired state changes or after a bounded retry delay.</p>
 */
public final class FogVisuals {
    public static final String EFFECT = "laststand:fog";
    private static final long RETRY_DELAY_NANOS = 5_000_000_000L; // 5 seconds

    public enum Result {
        /** The command was accepted (the effect was added or removed). */
        APPLIED,
        /** The player is offline; there is no client to update. */
        OFFLINE,
        /** The command was rejected or failed; retry later. */
        FAILED
    }

    @FunctionalInterface
    public interface CommandExecutor {
        Result execute(String action, UUID playerId);
    }

    private final Logger logger;
    private final Predicate<UUID> packLoaded;
    private final Predicate<UUID> online;
    private final CommandExecutor commands;
    private final LongSupplier clock;
    private final long retryDelayNanos;
    private final Set<UUID> active = new HashSet<>();
    private final Map<UUID, Long> retryAt = new HashMap<>();
    private final Set<UUID> warned = new HashSet<>();

    public FogVisuals(Logger logger, Predicate<UUID> packLoaded, Predicate<UUID> online,
                      CommandExecutor commands) {
        this(logger, packLoaded, online, commands, System::nanoTime, RETRY_DELAY_NANOS);
    }

    FogVisuals(Logger logger, Predicate<UUID> packLoaded, Predicate<UUID> online,
               CommandExecutor commands, LongSupplier clock, long retryDelayNanos) {
        this.logger = logger;
        this.packLoaded = packLoaded;
        this.online = online;
        this.commands = commands;
        this.clock = clock;
        this.retryDelayNanos = retryDelayNanos;
    }

    /** Synchronizes one player with the desired fog state. Call on the server thread. */
    public void sync(UUID playerId, boolean shouldBeActive) {
        if (!shouldBeActive) {
            remove(playerId);
            return;
        }
        if (!online.test(playerId) || !packLoaded.test(playerId)) {
            remove(playerId);
            return;
        }
        if (active.contains(playerId)) return;

        Long notBefore = retryAt.get(playerId);
        if (notBefore != null && notBefore > clock.getAsLong()) return;

        Result result = commands.execute("add", playerId);
        if (result == Result.APPLIED) {
            active.add(playerId);
            retryAt.remove(playerId);
            warned.remove(playerId);
        } else if (result == Result.OFFLINE) {
            drop(playerId);
        } else {
            retryAt.put(playerId, clock.getAsLong() + retryDelayNanos);
            long seconds = Math.max(1, (retryDelayNanos + 999_999_999L) / 1_000_000_000L);
            if (warned.add(playerId)) {
                logger.warning("Failed to add the " + EFFECT + " post-effect to " + playerId
                        + "; retrying in " + seconds + "s. Check the resource pack and /posteffect availability.");
            }
        }
    }

    /** Removes the effect if it is tracked; offline players drop their tracked state. */
    public void remove(UUID playerId) {
        if (!active.contains(playerId)) return;
        if (!online.test(playerId)) {
            drop(playerId);
            return;
        }
        Long notBefore = retryAt.get(playerId);
        if (notBefore != null && notBefore > clock.getAsLong()) return;
        Result result = commands.execute("remove", playerId);
        if (result == Result.APPLIED || result == Result.OFFLINE) {
            drop(playerId);
        } else {
            // Keep it tracked so a later tick or lifecycle boundary retries the removal.
            retryAt.put(playerId, clock.getAsLong() + retryDelayNanos);
        }
    }

    /** Removes every tracked effect. Used at match start/day/end/stop and plugin shutdown. */
    public void clearAll() {
        long now = clock.getAsLong();
        for (UUID playerId : Set.copyOf(active)) {
            if (!online.test(playerId)) {
                drop(playerId);
                continue;
            }
            Result result = commands.execute("remove", playerId);
            if (result == Result.APPLIED || result == Result.OFFLINE) {
                drop(playerId);
            } else {
                retryAt.put(playerId, now + retryDelayNanos);
            }
        }
    }

    /** @return true when the controller believes the player currently has the effect. */
    public boolean isActive(UUID playerId) {
        return active.contains(playerId);
    }

    private void drop(UUID playerId) {
        active.remove(playerId);
        retryAt.remove(playerId);
        warned.remove(playerId);
    }
}
