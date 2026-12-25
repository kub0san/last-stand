package dev.laststand.packet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.github.retrooper.packetevents.event.PacketListenerCommon;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;

class PacketManagerTest {
    private final CapturingLogger logger = new CapturingLogger();

    @Test
    void registersAndUnregistersBothListeners() {
        FakeControl control = new FakeControl();
        PacketManager manager = manager(control);

        manager.register();
        assertEquals(2, control.registerCalls.size());
        assertTrue(control.isActive(control.registerCalls.get(0)));
        assertTrue(control.isActive(control.registerCalls.get(1)));

        manager.unregister();
        assertEquals(2, control.unregisterCalls.size());
        assertFalse(control.isActive(control.registerCalls.get(0)));
        assertFalse(control.isActive(control.registerCalls.get(1)));
    }

    @Test
    void repeatedRegistrationDoesNotDuplicateListeners() {
        FakeControl control = new FakeControl();
        PacketManager manager = manager(control);

        manager.register();
        manager.register();

        assertEquals(2, control.registerCalls.size());
        assertTrue(control.isActive(control.registerCalls.get(0)));
        assertTrue(control.isActive(control.registerCalls.get(1)));
    }

    @Test
    void repeatedUnregisterDoesNotRepeatCleanRemovals() {
        FakeControl control = new FakeControl();
        PacketManager manager = manager(control);

        manager.register();
        manager.unregister();
        manager.unregister();

        assertEquals(2, control.unregisterCalls.size());
        assertFalse(control.isActive(control.registerCalls.get(0)));
        assertFalse(control.isActive(control.registerCalls.get(1)));
    }

    @Test
    void unregisterContinuesWithBothAndRetriesTheFailedListener() {
        FakeControl control = new FakeControl();
        PacketManager manager = manager(control);
        manager.register();
        PacketListenerCommon input = control.registerCalls.get(0);
        PacketListenerCommon advancements = control.registerCalls.get(1);
        control.failUnregister(input);

        manager.unregister();

        assertTrue(control.isActive(input), "a genuinely failed removal must stay flagged for retry");
        assertFalse(control.isActive(advancements), "the other listener must still be attempted");
        assertEquals(2, control.unregisterCalls.size(), "both listeners must be attempted");

        control.failingUnregister.remove(input);
        manager.unregister();

        assertFalse(control.isActive(input));
        assertEquals(2, control.unregisterCount(input), "failed listener must be retried");
        assertEquals(1, control.unregisterCount(advancements), "already removed listener must not be repeated");
    }

    @Test
    void failedUnregisterIsLoggedWithListenerIdentityAndException() {
        FakeControl control = new FakeControl();
        PacketManager manager = manager(control);
        manager.register();
        PacketListenerCommon input = control.registerCalls.get(0);
        control.failUnregister(input);

        manager.unregister();

        assertEquals(1, logger.records.size());
        LogRecord record = logger.records.get(0);
        assertEquals(Level.WARNING, record.getLevel());
        assertTrue(record.getMessage().contains("input"));
        assertTrue(record.getMessage().contains(input.getClass().getName()));
        assertNotNull(record.getThrown());
    }

    @Test
    void rollbackUnregistersInputWhenSecondRegistrationFails() {
        FakeControl control = new FakeControl();
        control.failRegistrationOnSecond = true;
        PacketManager manager = manager(control);

        assertThrows(IllegalStateException.class, manager::register);

        assertFalse(control.isActive(control.registerCalls.get(0)), "rollback must remove the registered listener");
        assertEquals(1, control.registerCalls.size(), "the second registration must not have succeeded");
        assertEquals(2, control.unregisterCalls.size(), "both removals must be attempted");
    }

    @Test
    void rollbackOnLinkageError() {
        FakeControl control = new FakeControl();
        control.failRegistrationOnSecond = true;
        control.linkageError = true;
        PacketManager manager = manager(control);

        assertThrows(LinkageError.class, manager::register);

        assertFalse(control.isActive(control.registerCalls.get(0)));
        assertEquals(2, control.unregisterCalls.size());
    }

    @Test
    void rollbackFailureIsLoggedAndRetried() {
        FakeControl control = new FakeControl();
        control.failRegistrationOnSecond = true;
        control.failFirstUnregister = true;
        PacketManager manager = manager(control);

        assertThrows(IllegalStateException.class, manager::register);

        PacketListenerCommon input = control.registerCalls.get(0);
        assertEquals(1, control.registerCalls.size(), "the second registration must not have succeeded");
        assertTrue(control.isActive(input), "failed rollback removal must stay flagged");

        assertTrue(logger.records.stream().anyMatch(record -> record.getLevel() == Level.WARNING
                && record.getMessage().contains("input")
                && record.getMessage().contains(input.getClass().getName())
                && record.getThrown() != null));

        control.failFirstUnregister = false;
        manager.unregister();

        assertFalse(control.isActive(input));
        assertEquals(2, control.unregisterCount(input), "rollback failure must be retried");
    }

    @Test
    void unregisterBeforeRegisterIsSafe() {
        PacketManager manager = new PacketManager(logger.logger, uuid -> { }, uuid -> false);

        assertDoesNotThrow(manager::unregister);
        assertDoesNotThrow(manager::unregister);
        assertTrue(logger.records.isEmpty());
    }

    private PacketManager manager(FakeControl control) {
        return new PacketManager(logger.logger, control, uuid -> { }, uuid -> false);
    }

    private static final class FakeControl implements PacketManager.ListenerControl {
        private final Map<PacketListenerCommon, Boolean> active = new LinkedHashMap<>();
        private final List<PacketListenerCommon> registerCalls = new ArrayList<>();
        private final List<PacketListenerCommon> unregisterCalls = new ArrayList<>();
        private final Set<PacketListenerCommon> failingUnregister = new HashSet<>();
        private boolean failRegistrationOnSecond;
        private boolean linkageError;
        private boolean failFirstUnregister;

        void failUnregister(PacketListenerCommon listener) {
            failingUnregister.add(listener);
        }

        @Override
        public PacketListenerCommon register(PacketListenerCommon listener) {
            if (registerCalls.size() == 1 && failRegistrationOnSecond) {
                if (linkageError) throw new LinkageError("boom");
                throw new IllegalStateException("boom");
            }
            registerCalls.add(listener);
            active.put(listener, true);
            return listener;
        }

        @Override
        public void unregister(PacketListenerCommon listener) {
            unregisterCalls.add(listener);
            if (failFirstUnregister && unregisterCalls.size() == 1) {
                // Genuine rollback failure: the listener stays active and flagged.
                throw new IllegalStateException("rollback unregister boom");
            }
            if (failingUnregister.contains(listener)) {
                // Genuine failure: the listener stays active and flagged.
                throw new IllegalStateException("unregister boom");
            }
            active.put(listener, false);
        }

        boolean isActive(PacketListenerCommon listener) {
            return active.getOrDefault(listener, false);
        }

        int unregisterCount(PacketListenerCommon listener) {
            int count = 0;
            for (PacketListenerCommon candidate : unregisterCalls) {
                if (candidate == listener) count++;
            }
            return count;
        }
    }

    private static final class CapturingLogger {
        final List<LogRecord> records = new ArrayList<>();
        final Logger logger = Logger.getLogger("LastStandTest-" + UUID.randomUUID());

        CapturingLogger() {
            logger.setLevel(Level.ALL);
            logger.addHandler(new Handler() {
                @Override
                public void publish(LogRecord record) {
                    records.add(record);
                }

                @Override
                public void flush() {
                }

                @Override
                public void close() {
                }
            });
        }
    }
}
