package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Press/hold stream for the flamethrower and Skorpion; never cancels.
 *
 * <p>Runs on a networking thread. The callback receives only a UUID and must not touch Bukkit
 * state; the weapon sinks store their timestamps in concurrent maps.
 */
public final class InputPacketListener extends PacketListenerAbstract {
    private final Consumer<UUID> onUse;

    public InputPacketListener(Consumer<UUID> onUse) {
        this.onUse = onUse;
    }

    @Override
    public void onPacketReceive(PacketReceiveEvent event) {
        var type = event.getPacketType();
        if (type != PacketType.Play.Client.USE_ITEM
                && type != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;
        onUse.accept(event.getUser().getUUID());
    }
}
