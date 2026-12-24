package dev.laststand.model;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModelScopeTest {

    @Test
    void closesOwnedInstancesAndRejectsAddsAfterClose() {
        var first = new FakeInstance();
        var scope = new ModelScope();
        var handle = scope.add(first);
        assertFalse(handle.isClosed());

        scope.close();
        assertTrue(first.isClosed());
        assertTrue(handle.isClosed());

        var second = new FakeInstance();
        assertThrows(IllegalStateException.class, () -> scope.add(second));
        assertTrue(second.isClosed());
    }

    private static final class FakeInstance implements ModelInstance {
        private final AtomicBoolean closed = new AtomicBoolean();

        @Override public ModelId id() { return new ModelId("test", "instance"); }
        @Override public boolean playAnimation(String animation) { return false; }
        @Override public boolean playAnimationOnce(String animation) { return false; }
        @Override public boolean stopAnimation(String animation) { return false; }
        @Override public boolean moveTo(org.bukkit.Location location) { return false; }
        @Override public boolean scale(float scale) { return false; }
        @Override public boolean setFacing(float yaw, float pitch) { return false; }
        @Override public boolean isClosed() { return closed.get(); }
        @Override public void close() { closed.set(true); }
    }
}