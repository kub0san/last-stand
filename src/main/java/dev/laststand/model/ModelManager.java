package dev.laststand.model;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The public entry point for the model system: resolves ids, delegates to the configured {@link
 * ModelProvider}, tracks every live instance, and closes them all on {@link #shutdown()}.
 *
 * <p>Instances deregister themselves when closed, so the manager never retains a closed instance;
 * a delegate that closed itself out of band is swept out of the tracked set (see {@link
 * #activeCount()}). {@code spawn}/{@code attach} must run on the main thread; the BetterModel
 * provider rejects calls from any other thread. Once {@link #shutdown()} has run, spawn/attach are
 * rejected.</p>
 *
 * <p>The runtime itself is only usable when the resource pack is distributed (see {@link
 * #setRuntimeAvailable(boolean)}): without the pack, authored models would render as nothing, so
 * {@code spawn}/{@code attach} fail instead of creating invisible instances.</p>
 */
public final class ModelManager {

    private static final Logger LOGGER = Logger.getLogger(ModelManager.class.getName());

    private final ModelRegistry registry;
    private final ModelProvider provider;
    private final Set<ModelInstance> instances = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean shutDown = new AtomicBoolean();
    private volatile boolean runtimeAvailable;

    public ModelManager(ModelRegistry registry, ModelProvider provider) {
        this(registry, provider, true);
    }

    public ModelManager(ModelRegistry registry, ModelProvider provider, boolean runtimeAvailable) {
        this.registry = Objects.requireNonNull(registry, "registry");
        this.provider = Objects.requireNonNull(provider, "provider");
        this.runtimeAvailable = runtimeAvailable;
    }

    /** Marks the runtime usable only when the authored-model resource pack is distributed. */
    public void setRuntimeAvailable(boolean available) {
        this.runtimeAvailable = available;
    }

    public ModelInstance spawn(ModelId id, Location location) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(location, "location");
        rejectIfShutDown();
        requireAvailable();
        ModelInstance base = provider.spawn(id, location)
                .orElseThrow(() -> new IllegalArgumentException("Unknown model: " + id));
        return track(base);
    }

    public ModelInstance attach(ModelId id, Entity entity) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entity, "entity");
        rejectIfShutDown();
        requireAvailable();
        ModelInstance base = provider.attach(id, entity)
                .orElseThrow(() -> new IllegalArgumentException("Unknown model: " + id));
        return track(base);
    }

    private void rejectIfShutDown() {
        if (shutDown.get()) {
            throw new IllegalStateException("Model manager is shut down");
        }
    }

    private void requireAvailable() {
        if (!runtimeAvailable) {
            throw new IllegalStateException(
                    "Model runtime unavailable: the resource pack is not distributed");
        }
        if (!provider.isAvailable()) {
            throw new IllegalStateException("Model provider unavailable");
        }
    }

    /**
     * Registers a freshly created instance. Synchronized with {@link #shutdown()} so registration
     * cannot race it; if shutdown won the race, the instance is closed and the caller is rejected.
     */
    private synchronized ModelInstance track(ModelInstance base) {
        sweepClosed();
        ModelInstance tracked = new Tracked(base);
        if (shutDown.get()) {
            tracked.close();
            throw new IllegalStateException("Model manager is shut down");
        }
        instances.add(tracked);
        return tracked;
    }

    /** Closes every live instance and shuts the provider down. Idempotent. */
    public synchronized void shutdown() {
        if (!shutDown.compareAndSet(false, true)) return;
        try {
            for (ModelInstance instance : List.copyOf(instances)) {
                try {
                    instance.close();
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "Failed to close model instance " + instance.id(), e);
                }
            }
        } finally {
            try {
                provider.shutdown();
            } finally {
                instances.clear();
            }
        }
    }

    /**
     * Number of live (unclosed) instances — for tests and diagnostics. Closed instances are swept
     * first, so a delegate that closed itself out of band is no longer counted.
     */
    public int activeCount() {
        sweepClosed();
        return instances.size();
    }

    /** Drops tracked instances whose delegate closed itself without going through this manager. */
    private synchronized void sweepClosed() {
        instances.removeIf(ModelInstance::isClosed);
    }

    public boolean isAvailable() {
        return runtimeAvailable && provider.isAvailable();
    }

    public ModelRegistry registry() {
        return registry;
    }

    /** Wraps a provider instance so closing it deregisters from the manager. */
    private final class Tracked implements ModelInstance {
        private final ModelInstance delegate;
        private final AtomicBoolean closed = new AtomicBoolean();

        Tracked(ModelInstance delegate) {
            this.delegate = delegate;
        }

        @Override
        public ModelId id() {
            return delegate.id();
        }

        @Override
        public boolean playAnimation(String animation) {
            return !closed.get() && knownAnimation(animation) && delegate.playAnimation(animation);
        }

        @Override
        public boolean playAnimationOnce(String animation) {
            return !closed.get() && knownAnimation(animation) && delegate.playAnimationOnce(animation);
        }

        @Override
        public boolean stopAnimation(String animation) {
            return !closed.get() && knownAnimation(animation) && delegate.stopAnimation(animation);
        }

        @Override
        public void showTo(org.bukkit.entity.Player player) {
            if (!closed.get()) delegate.showTo(player);
        }

        @Override
        public void spawnFor(org.bukkit.entity.Player player) {
            if (!closed.get()) delegate.spawnFor(player);
        }

        @Override
        public boolean moveTo(Location location) {
            return !closed.get() && delegate.moveTo(location);
        }

        @Override
        public boolean scale(float scale) {
            return !closed.get() && delegate.scale(scale);
        }

        @Override
        public boolean setFacing(float yaw, float pitch) {
            return !closed.get() && delegate.setFacing(yaw, pitch);
        }

        /** Fails open when the registry has no definition for the id. */
        private boolean knownAnimation(String animation) {
            return registry.definition(id())
                    .map(definition -> definition.animations().contains(animation))
                    .orElse(true);
        }

        @Override
        public boolean isClosed() {
            return closed.get() || delegate.isClosed();
        }

        @Override
        public void close() {
            if (!closed.compareAndSet(false, true)) return;
            try {
                delegate.close();
            } finally {
                instances.remove(Tracked.this);
            }
        }
    }
}
