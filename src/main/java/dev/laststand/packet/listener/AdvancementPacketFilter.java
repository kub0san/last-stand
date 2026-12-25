package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.resources.ResourceLocation;

/**
 * Filtering rules for outgoing advancement packets, kept free of PacketEvents runtime state so
 * they can be unit-tested. Listeners supply the packet entries and their identifiers.
 *
 * <p>Vanilla advancements are locked down server-side, so their toasts are suppressed. The
 * {@code laststand} namespace carries LastStand's synthetic toasts and is passed through
 * untouched. Mixed packets are passed through as well (with a debug log from the listener)
 * rather than being silently filtered, because rewriting them would discard unrelated entries.
 */
final class AdvancementPacketFilter {
    static final String NAMESPACE = "laststand";

    enum Decision {
        /** Synthetic-only: the sender owns the flags, pass it unchanged. */
        PASS,
        /** Mixed vanilla/LastStand: pass unchanged, but log at debug level. */
        PASS_MIXED,
        /** No synthetic entry: suppress the packet-wide toast flag, keep the data. */
        HIDE_TOAST
    }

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

    static boolean hasOther(Iterable<ResourceLocation> ids) {
        for (ResourceLocation id : ids) {
            if (!isLastStand(id)) return true;
        }
        return false;
    }

    static boolean isMixed(Iterable<ResourceLocation> ids) {
        return containsLastStand(ids) && hasOther(ids);
    }

    static Decision decide(Iterable<ResourceLocation> ids) {
        boolean lastStand = containsLastStand(ids);
        if (lastStand && hasOther(ids)) return Decision.PASS_MIXED;
        return lastStand ? Decision.PASS : Decision.HIDE_TOAST;
    }
}
