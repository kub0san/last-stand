package dev.laststand.packet.listener;

import com.github.retrooper.packetevents.resources.ResourceLocation;

/**
 * Filtering rules for outgoing advancement packets, kept free of PacketEvents runtime state so
 * they can be unit-tested. Listeners supply the packet entries and their identifiers.
 *
 * <p>Vanilla ({@code minecraft:}) advancement toasts are suppressed for match participants.
 * The {@code laststand} namespace carries LastStand's synthetic toasts and is passed through
 * untouched. Other namespaces (advancement packs from third-party plugins) are also passed
 * through: the packet-wide toast flag cannot distinguish namespaces, so clearing it on a
 * third-party packet would hide another plugin's toasts. Mixed packets are passed through as
 * well (with a debug log from the listener) rather than being rewritten, because the in-repo
 * sender and vanilla each send isolated packets and no mixed producer exists today.
 */
final class AdvancementPacketFilter {
    static final String NAMESPACE = "laststand";
    static final String VANILLA_NAMESPACE = "minecraft";

    enum Decision {
        /** Synthetic-only: the sender owns the flags, pass it unchanged. */
        PASS,
        /** Contains non-vanilla entries alongside LastStand/vanilla ones: pass unchanged, log. */
        PASS_MIXED,
        /** Vanilla-only (or empty): suppress the packet-wide toast flag, keep the data. */
        HIDE_TOAST
    }

    private AdvancementPacketFilter() {}

    static boolean isLastStand(ResourceLocation id) {
        return id != null && NAMESPACE.equals(id.getNamespace());
    }

    static boolean isVanilla(ResourceLocation id) {
        return id != null && VANILLA_NAMESPACE.equals(id.getNamespace());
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
        boolean lastStand = false;
        boolean thirdParty = false;
        for (ResourceLocation id : ids) {
            if (isLastStand(id)) {
                lastStand = true;
            } else if (!isVanilla(id)) {
                // Another plugin/mod namespace: never suppress its toasts.
                thirdParty = true;
            }
        }
        if (lastStand) {
            // Any non-LastStand entry makes this mixed; the listener logs it and passes it.
            return hasOther(ids) ? Decision.PASS_MIXED : Decision.PASS;
        }
        if (thirdParty) {
            // Third-party-only, or vanilla+third-party without LastStand: leave the packet alone
            // so the other plugin's toast survives. A vanilla toast in the theoretical mixed
            // packet may also show; rewriting individual entries is not done (no such producer).
            return Decision.PASS;
        }
        // Only minecraft: ids (or an empty id list, whose toast flag is harmless to clear).
        return Decision.HIDE_TOAST;
    }
}
