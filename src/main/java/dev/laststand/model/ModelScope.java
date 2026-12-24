package dev.laststand.model;

import org.bukkit.Location;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * A collection of model instances owned by one logical operation (a cast, a session).
 *
 * <p>Closing the scope closes every instance it holds, so an owner that disappears never leaves
 * models spawned. Closing is idempotent; adding after close closes the instance and throws. Each
 * {@link #add} returns a scope-owned handle; closing that handle removes it from the scope, so a
 * long-lived scope does not retain instances it no longer needs.</p>
 */
public final class ModelScope implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(ModelScope.class.getName());

    private final Set<ModelInstance> instances = new LinkedHashSet<>();
    private boolean closed;

    /** Adds an instance to this scope; returns the scoped wrapper that removes itself when closed. */
    public ModelInstance add(ModelInstance instance) {
        Objects.requireNonNull(instance, "instance");
        if (closed) {
            instance.close();
            throw new IllegalStateException("Model scope is closed");
        }
        Scoped scoped = new Scoped(instance);
        instances.add(scoped);
        return scoped;
    }

    public int size() {
        return instances.size();
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            for (ModelInstance instance : List.copyOf(instances)) {
                try {
                    instance.close();
                } catch (RuntimeException e) {
                    LOGGER.log(Level.WARNING, "Failed to close scoped model instance", e);
                }
            }
        } finally {
            instances.clear();
        }
    }

    /** Delegates to the wrapped instance and deregisters itself from the scope on close. */
    private final class Scoped implements ModelInstance {
        private final ModelInstance delegate;
        private final AtomicBoolean closed = new AtomicBoolean();

        Scoped(ModelInstance delegate) {
            this.delegate = delegate;
        }

        @Override
        public ModelId id() {
            return delegate.id();
        }

        @Override
        public boolean playAnimation(String animation) {
            return !isClosed() && delegate.playAnimation(animation);
        }

        @Override
        public boolean playAnimationOnce(String animation) {
            return !isClosed() && delegate.playAnimationOnce(animation);
        }

        @Override
        public boolean stopAnimation(String animation) {
            return !isClosed() && delegate.stopAnimation(animation);
        }

        @Override
        public boolean moveTo(Location location) {
            return !isClosed() && delegate.moveTo(location);
        }

        @Override
        public boolean scale(float scale) {
            return !isClosed() && delegate.scale(scale);
        }

        @Override
        public boolean setFacing(float yaw, float pitch) {
            return !isClosed() && delegate.setFacing(yaw, pitch);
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
                instances.remove(Scoped.this);
            }
        }
    }
}
