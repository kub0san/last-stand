package dev.laststand.packet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.event.PacketListenerCommon;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PacketManagerTest {
    @Test
    void registersAndUnregistersBothListeners() {
        var control = new FakeControl();
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);

        manager.register();
        assertEquals(2, control.registered.size());

        manager.unregister();
        assertEquals(2, control.unregistered.size());
        assertTrue(control.registered.isEmpty());
    }

    @Test
    void repeatedRegistrationDoesNotDuplicateListeners() {
        var control = new FakeControl();
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);

        manager.register();
        manager.register();

        assertEquals(2, control.registered.size());
    }

    @Test
    void rollsBackBothListenersWhenSecondRegistrationFails() {
        var control = new FakeControl();
        control.failRegistrationOnSecond = true;
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);

        assertThrows(IllegalStateException.class, manager::register);

        assertTrue(control.registered.isEmpty());
        assertEquals(2, control.unregistered.size());
    }

    @Test
    void rollsBackOnLinkageError() {
        var control = new FakeControl();
        control.failRegistrationOnSecond = true;
        control.linkageError = true;
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);

        assertThrows(LinkageError.class, manager::register);

        assertTrue(control.registered.isEmpty());
        assertEquals(2, control.unregistered.size());
    }

    @Test
    void rollbackStillUnregistersTheSecondListenerWhenTheFirstUnregisterFails() {
        var control = new FakeControl();
        control.failRegistrationOnSecond = true;
        control.failFirstUnregister = true;
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);

        assertThrows(IllegalStateException.class, manager::register);

        // Both unregister attempts must happen even though the first one failed.
        assertEquals(2, control.unregistered.size());
        assertTrue(control.registered.isEmpty());
    }

    @Test
    void unregisterIsBestEffortForBothListeners() {
        var control = new FakeControl();
        control.failFirstUnregister = true;
        var manager = new PacketManager(control, uuid -> { }, uuid -> false);
        manager.register();

        manager.unregister();

        assertEquals(2, control.unregistered.size());
        assertTrue(control.registered.isEmpty());
    }

    @Test
    void unregisterBeforeRegisterIsSafe() {
        var manager = new PacketManager(uuid -> { }, uuid -> false);

        assertDoesNotThrow(manager::unregister);
        assertDoesNotThrow(manager::unregister);
    }

    private static final class FakeControl implements PacketManager.ListenerControl {
        private final List<PacketListenerCommon> registered = new ArrayList<>();
        private final List<PacketListenerCommon> unregistered = new ArrayList<>();
        private boolean failRegistrationOnSecond;
        private boolean linkageError;
        private boolean failFirstUnregister;

        @Override
        public PacketListenerCommon register(PacketListenerCommon listener) {
            if (registered.size() == 1 && failRegistrationOnSecond) {
                if (linkageError) throw new LinkageError("boom");
                throw new IllegalStateException("boom");
            }
            registered.add(listener);
            return listener;
        }

        @Override
        public void unregister(PacketListenerCommon listener) {
            unregistered.add(listener);
            boolean wasRegistered = registered.remove(listener);
            if (wasRegistered && failFirstUnregister && unregistered.size() == 1) {
                throw new IllegalStateException("unregister boom");
            }
        }
    }
}
