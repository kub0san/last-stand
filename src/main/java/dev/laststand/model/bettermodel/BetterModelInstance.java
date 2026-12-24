package dev.laststand.model.bettermodel;

import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import kr.toxicity.model.api.tracker.DummyTracker;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.ModelRotation;
import kr.toxicity.model.api.tracker.ModelScaler;
import kr.toxicity.model.api.tracker.Tracker;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * {@link ModelInstance} backed by a BetterModel {@link Tracker}. The tracker is never exposed to the
 * rest of the plugin. Closing is idempotent and safe if BetterModel closed the tracker independently.
 *
 * <p>Position/scale/facing controls apply to standalone ({@link DummyTracker}) instances only; an
 * attached ({@code EntityTracker}) instance follows its entity and rejects them.</p>
 */
public final class BetterModelInstance implements ModelInstance {

    private final ModelId id;
    private final Tracker tracker;
    private final AtomicBoolean closed = new AtomicBoolean();

    public BetterModelInstance(ModelId id, Tracker tracker) {
        this.id = Objects.requireNonNull(id, "id");
        this.tracker = Objects.requireNonNull(tracker, "tracker");
    }

    @Override
    public ModelId id() {
        return id;
    }

    @Override
    public void showTo(Player player) {
        if (closed.get() || player == null) return;
        if (!(tracker instanceof EntityTracker et)) return;
        try {
            et.markPlayerForSpawn(BukkitAdapter.adapt(player));
            et.getPipeline().viewFilter(p -> true);
            et.refresh();
        } catch (RuntimeException e) {
            // Best-effort: a failed show does not invalidate the instance.
        }
    }

    @Override
    public void spawnFor(Player player) {
        if (closed.get() || player == null) return;
        if (tracker instanceof DummyTracker dummy) dummy.spawn(BukkitAdapter.adapt(player));
    }

    @Override
    public boolean playAnimation(String animation) {
        if (closed.get()) return false;
        return tracker.animate(animation);
    }

    @Override
    public boolean playAnimationOnce(String animation) {
        if (closed.get()) return false;
        return tracker.animate(animation, AnimationModifier.DEFAULT_WITH_PLAY_ONCE);
    }

    @Override
    public boolean stopAnimation(String animation) {
        if (closed.get()) return false;
        return tracker.stopAnimation(animation);
    }

    @Override
    public boolean moveTo(Location location) {
        if (closed.get() || location == null) return false;
        if (!(tracker instanceof DummyTracker dummy)) return false;
        dummy.location(kr.toxicity.model.api.bukkit.platform.BukkitAdapter.adapt(location));
        return true;
    }

    @Override
    public boolean scale(float scale) {
        if (closed.get() || !Float.isFinite(scale) || scale <= 0.0f) return false;
        if (!(tracker instanceof DummyTracker)) return false;
        tracker.scaler(ModelScaler.value(scale));
        return true;
    }

    @Override
    public boolean setFacing(float yaw, float pitch) {
        if (closed.get() || !Float.isFinite(yaw) || !Float.isFinite(pitch)) return false;
        if (!(tracker instanceof DummyTracker)) return false;
        tracker.rotation(() -> new ModelRotation(pitch, yaw));
        return true;
    }

    @Override
    public boolean isClosed() {
        return closed.get() || tracker.isClosed();
    }

    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) return;
        // Best-effort: ModelManager logs a failed tracker close and continues shutting down.
        tracker.close();
    }
}