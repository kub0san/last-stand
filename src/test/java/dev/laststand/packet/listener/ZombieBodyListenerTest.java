package dev.laststand.packet.listener;

import static org.junit.jupiter.api.Assertions.*;

import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import org.junit.jupiter.api.Test;

class ZombieBodyListenerTest {
    @Test
    void hidesEquipmentOnlyForModelledZombies() {
        assertTrue(ZombieBodyListener.shouldCancel(PacketType.Play.Server.ENTITY_EQUIPMENT, 7, id -> id == 7));
        assertFalse(ZombieBodyListener.shouldCancel(PacketType.Play.Server.ENTITY_EQUIPMENT, 8, id -> id == 7));
        assertFalse(ZombieBodyListener.shouldCancel(PacketType.Play.Server.ENTITY_METADATA, 7, id -> id == 7));
    }
}
