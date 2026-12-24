package dev.laststand.model;

import org.bukkit.Location;

/**
 * One spawned model instance.
 *
 * <p>The rest of the plugin talks to models only through this interface; the BetterModel tracker is
 * never exposed. Closing is idempotent.</p>
 *
 * <p>{@link #moveTo(Location)}, {@link #scale(float)} and {@link #setFacing(float, float)} control a
 * standalone (location-spawned) instance after creation; an attached instance follows its entity and
 * ignores them. Backends that cannot honour a call report {@code false} rather than throwing.</p>
 */
public interface ModelInstance extends AutoCloseable {

    ModelId id();

    /** Starts a looping animation; returns whether it started. */
    boolean playAnimation(String animation);

    /** Plays an animation once; returns whether it started. */
    boolean playAnimationOnce(String animation);

    /** Stops a running animation; returns whether it was stopped. */
    boolean stopAnimation(String animation);

    /** Moves a standalone instance; returns whether the backend accepted the move. */
    boolean moveTo(Location location);

    /** Sets a uniform scale on a standalone instance; returns whether the backend accepted it. */
    boolean scale(float scale);

    /** Orients a standalone instance (degrees); returns whether the backend accepted it. */
    boolean setFacing(float yaw, float pitch);

    boolean isClosed();

    /** Shows this model to the given player (no-op for non-player-scoped backends). */
    default void showTo(org.bukkit.entity.Player player) {}

    /** Makes a standalone (location-spawned) model visible to the player; attached models ignore it. */
    default void spawnFor(org.bukkit.entity.Player player) {}

    @Override
    void close();
}