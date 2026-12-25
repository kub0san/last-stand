package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.resources.ResourceLocation;

/**
 * Filtering rules for outgoing advancement packets, kept free of PacketEvents runtime state so
 * they can be unit-tested. Listeners supply the packet entries and their identifiers.
 *
 * <p>Vanilla advancements are locked down server-side, so their toasts are suppressed. The
 * {@code laststand} namespace carries LastStand's synthetic toasts and must pass through
 * untouched, otherwise the suppression would hide the plugin's own notifications.
 */
final class AdvancementPacketFilter {
    static final String NAMESPACE = "laststand";

    private AdvancementPacketFilter() {}

    static boolean isLastStand(ResourceLocation id) {
        return id != null && NAMESPACE.equals(id.getNamespace());
    }

    static boolean containsLastStand(Iterable<ResourceLocation> ids) {
        for (ResourceLocation id : ids) {
            if (isLastStand(id)) return true;
        }
        return false;
    }

    /**
     * True when the packet has no synthetic entry and its toast flag should be hidden.
     *
     * <p>Packets containing a synthetic advancement are left completely untouched: the sender
     * owns the reset/show flags and sends synthetic updates isolated. Rewriting a mixed packet
     * would discard unrelated vanilla entries, which is why mixed packets pass through rather
     * than being silently filtered. Synthetic packets are expected to be isolated; if that ever
     * changes, split the packet deliberately instead of dropping data here.
     */
    static boolean suppressToast(Iterable<ResourceLocation> ids) {
        return !containsLastStand(ids);
    }
}
