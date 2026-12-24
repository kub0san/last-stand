package dev.laststand.model;

import org.bukkit.entity.Entity;
import org.bukkit.Location;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelManagerTest {

    @Test
    void failsClosedWhenRuntimeUnavailableAndTracksClosesInstances() {
        var registry = new ModelRegistry();
        registry.register(new ModelDefinition(new ModelId("laststand", "zombie"), java.util.Set.of("idle")));
        var provider = new FakeProvider();
        var manager = new ModelManager(registry, provider, false);
        var location = new Location(null, 0, 0, 0);

        assertThrows(IllegalStateException.class, () -> manager.spawn(new ModelId("laststand", "zombie"), location));
        assertThrows(IllegalStateException.class,
                () -> manager.attach(new ModelId("laststand", "zombie"), entity()));
        assertEquals(0, manager.activeCount());

        manager.setRuntimeAvailable(true);
        var instance = manager.spawn(new ModelId("laststand", "zombie"), location);
        assertEquals(1, manager.activeCount());
        instance.close();
        assertEquals(0, manager.activeCount());
        instance.close();
        assertEquals(0, manager.activeCount());
    }

    @Test
    void shutdownClosesEverythingAndRejectsWork() {
        var registry = new ModelRegistry();
        registry.register(new ModelDefinition(new ModelId("laststand", "zombie"), java.util.Set.of("idle")));
        var provider = new FakeProvider();
        var manager = new ModelManager(registry, provider, true);
        var location = new Location(null, 0, 0, 0);

        manager.spawn(new ModelId("laststand", "zombie"), location);
        manager.shutdown();
        manager.shutdown();
        assertEquals(0, manager.activeCount());
        assertThrows(IllegalStateException.class,
                () -> manager.spawn(new ModelId("laststand", "zombie"), location));
    }

    private static Entity entity() {
        return (Entity) Proxy.newProxyInstance(Entity.class.getClassLoader(),
                new Class<?>[]{Entity.class}, (proxy, method, args) -> null);
    }

    private static final class FakeProvider implements ModelProvider {
        boolean available = true;

        @Override public Optional<ModelInstance> spawn(ModelId id, Location location) {
            return Optional.of(new FakeInstance());
        }

        @Override public Optional<ModelInstance> attach(ModelId id, Entity entity) {
            return Optional.of(new FakeInstance());
        }

        @Override public boolean isAvailable() { return available; }

        @Override public void shutdown() { }
    }

    private static final class FakeInstance implements ModelInstance {
        private final java.util.concurrent.atomic.AtomicBoolean closed = new java.util.concurrent.atomic.AtomicBoolean();

        @Override public ModelId id() { return new ModelId("laststand", "zombie"); }
        @Override public boolean playAnimation(String animation) { return false; }
        @Override public boolean playAnimationOnce(String animation) { return false; }
        @Override public boolean stopAnimation(String animation) { return false; }
        @Override public boolean moveTo(Location location) { return false; }
        @Override public boolean scale(float scale) { return false; }
        @Override public boolean setFacing(float yaw, float pitch) { return false; }
        @Override public boolean isClosed() { return closed.get(); }
        @Override public void close() { closed.set(true); }
    }
}