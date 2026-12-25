package dev.laststand.packet;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

import org.junit.jupiter.api.Test;

class PacketManagerTest {
    @Test
    void unregisterBeforeRegisterIsSafe() {
        var manager = new PacketManager(uuid -> { }, uuid -> false);

        assertDoesNotThrow(manager::unregister);
        assertDoesNotThrow(manager::unregister);
    }
}
