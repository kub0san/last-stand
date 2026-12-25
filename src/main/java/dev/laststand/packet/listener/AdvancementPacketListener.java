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
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Suppresses vanilla advancement toasts for match participants. Synthetic {@code laststand}
 * packets and mixed packets are passed through untouched; mixed packets are logged at debug
 * level. The listener never rewrites advancement data and never touches Bukkit state.
 *
 * <p>Runs on a networking thread.
 */
public final class AdvancementPacketListener extends PacketListenerAbstract {
    private final Logger logger;
    private final Predicate<UUID> inMatch;

    public AdvancementPacketListener(Logger logger, Predicate<UUID> inMatch) {
        this.logger = logger;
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
        switch (AdvancementPacketFilter.decide(ids)) {
            case PASS -> {
                // Synthetic-only: the sender owns reset/show flags and sent this isolated.
            }
            case PASS_MIXED -> logger.log(Level.FINE,
                    "Passing mixed vanilla/LastStand advancement packet through unchanged: " + ids);
            case HIDE_TOAST -> {
                if (packet.isShowAdvancements()) {
                    packet.setShowAdvancements(false);
                    event.markForReEncode(true);
                }
            }
        }
    }
}
