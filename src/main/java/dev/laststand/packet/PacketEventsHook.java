package dev.laststand.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.event.PacketReceiveEvent;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerUpdateAdvancements;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.plugin.Plugin;

/**
 * Every PacketEvents import lives here; {@link PacketSupport} loads this class only when the
 * plugin is installed. Listeners run on netty threads and touch no Bukkit state.
 */
final class PacketEventsHook {
    private static PacketListenerCommon input;
    private static PacketListenerCommon advancements;

    private PacketEventsHook() {}

    static boolean install(Plugin plugin, Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        var api = PacketEvents.getAPI();
        if (api == null) {
            plugin.getLogger().warning("PacketEvents API is not available");
            return false;
        }
        if (api.getServerManager().getVersion() == ServerVersion.ERROR) {
            plugin.getLogger().warning("PacketEvents does not recognise this server version");
            return false;
        }
        var events = api.getEventManager();
        input = events.registerListener(new Input(onUse));
        try {
            advancements = events.registerListener(new Advancements(inMatch));
        } catch (RuntimeException e) {
            events.unregisterListener(input); // never leave a listener behind on a failed install
            input = null;
            throw e;
        }
        return true;
    }

    static void uninstall() {
        var events = PacketEvents.getAPI().getEventManager();
        if (input != null) events.unregisterListener(input);
        if (advancements != null) events.unregisterListener(advancements);
        input = null;
        advancements = null;
    }

    /** Press/hold stream for the flamethrower; never cancels. */
    private static final class Input extends PacketListenerAbstract {
        private final Consumer<UUID> onUse;

        Input(Consumer<UUID> onUse) {
            this.onUse = onUse;
        }

        @Override
        public void onPacketReceive(PacketReceiveEvent event) {
            if (event.getPacketType() != PacketType.Play.Client.USE_ITEM
                    && event.getPacketType() != PacketType.Play.Client.PLAYER_BLOCK_PLACEMENT) return;
            onUse.accept(event.getUser().getUUID());
        }
    }

    /** Drops the advancement toast for participants; the data is kept. */
    private static final class Advancements extends PacketListenerAbstract {
        private final Predicate<UUID> inMatch;

        Advancements(Predicate<UUID> inMatch) {
            this.inMatch = inMatch;
        }

        @Override
        public void onPacketSend(PacketSendEvent event) {
            if (event.getPacketType() != PacketType.Play.Server.UPDATE_ADVANCEMENTS) return;
            if (event.isCancelled() || !inMatch.test(event.getUser().getUUID())) return;
            WrapperPlayServerUpdateAdvancements wrapper = new WrapperPlayServerUpdateAdvancements(event);
            if (!wrapper.isShowAdvancements()) return;
            wrapper.setShowAdvancements(false);
            event.markForReEncode(true);
        }
    }
}
