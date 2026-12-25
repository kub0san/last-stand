package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Suppresses vanilla advancement toasts for match participants. Synthetic {@code laststand}
 * packets are never rewritten: the sender controls their reset/show flags and sends them
 * isolated, so this listener cannot hide or alter the plugin's own notifications.
 *
 * <p>Runs on a networking thread. It only reads and rewrites the outgoing packet; it never
 * touches Bukkit entities, inventories or mutable game collections.
 */
public final class AdvancementPacketListener extends PacketListenerAbstract {
    private final Predicate<UUID> inMatch;

    public AdvancementPacketListener(Predicate<UUID> inMatch) {
        this.inMatch = inMatch;
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        if (event.getPacketType() != PacketType.Play.Server.UPDATE_ADVANCEMENTS) return;
        if (event.isCancelled()) return;
        if (!inMatch.test(event.getUser().getUUID())) return;

        WrapperPlayServerUpdateAdvancements packet = new WrapperPlayServerUpdateAdvancements(event);
        List<ResourceLocation> ids = packet.getAddedAdvancements().stream()
                .map(AdvancementHolder::getIdentifier).toList();
        if (!AdvancementPacketFilter.suppressToast(ids)) return;
        if (packet.isShowAdvancements()) {
            packet.setShowAdvancements(false);
            event.markForReEncode(true);
        }
    }
}
