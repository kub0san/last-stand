package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementHolder;
import com.github.retrooper.packetevents.protocol.advancements.AdvancementProgress;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.resources.ResourceLocation;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Suppresses vanilla advancement toasts for match participants without hiding LastStand's
 * synthetic toasts (which use the {@code laststand} namespace).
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
        List<AdvancementHolder> added = packet.getAddedAdvancements();
        if (!AdvancementPacketFilter.containsLastStand(
                added.stream().map(AdvancementHolder::getIdentifier).toList())) {
            if (packet.isShowAdvancements()) {
                packet.setShowAdvancements(false);
                event.markForReEncode(true);
            }
            return;
        }
        // Keep LastStand's advancement and its progress, drop vanilla entries, show the toast.
        packet.setAddedAdvancements(AdvancementPacketFilter.lastStandOnly(
                added, AdvancementHolder::getIdentifier));
        Map<ResourceLocation, AdvancementProgress> progress = new LinkedHashMap<>();
        packet.getProgress().forEach((id, value) -> {
            if (AdvancementPacketFilter.isLastStand(id)) progress.put(id, value);
        });
        packet.setProgress(progress);
        packet.setShowAdvancements(true);
        event.markForReEncode(true);
    }
}
