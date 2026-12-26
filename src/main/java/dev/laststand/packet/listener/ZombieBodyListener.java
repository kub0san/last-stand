package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.protocol.packettype.PacketTypeCommon;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerEntityEquipment;
import java.util.function.IntPredicate;

/**
 * Keeps vanilla gear off the body of zombies drawn with a BetterModel model: the model already
 * draws the gear, so a visible vanilla body would show it twice. Runs on a networking thread and
 * reads only the thread-safe id predicate.
 */
public final class ZombieBodyListener extends PacketListenerAbstract {
    private final IntPredicate modelled;

    public ZombieBodyListener(IntPredicate modelled) {
        this.modelled = modelled;
    }

    /** Pure decision, unit-tested. */
    static boolean shouldCancel(PacketTypeCommon type, int entityId, IntPredicate modelled) {
        return type == PacketType.Play.Server.ENTITY_EQUIPMENT && modelled.test(entityId);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.ENTITY_EQUIPMENT) return;
        int entityId = new WrapperPlayServerEntityEquipment(event).getEntityId();
        if (shouldCancel(event.getPacketType(), entityId, modelled)) event.setCancelled(true);
    }
}
