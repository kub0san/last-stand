package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.resources.ResourceLocation;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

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

    /** Returns the entries whose identifier is in the LastStand namespace, preserving order. */
    static <T> List<T> lastStandOnly(Iterable<T> items, Function<T, ResourceLocation> identifier) {
        List<T> kept = new ArrayList<>();
        for (T item : items) {
            if (isLastStand(identifier.apply(item))) kept.add(item);
        }
        return kept;
    }
}
