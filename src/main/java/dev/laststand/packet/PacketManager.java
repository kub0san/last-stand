package dev.laststand.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerCommon;
import com.github.retrooper.packetevents.manager.server.ServerVersion;
import dev.laststand.packet.listener.AdvancementPacketListener;
import dev.laststand.packet.listener.InputPacketListener;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Owns PacketEvents listener registration and lifecycle for LastStand.
 *
 * <p>LastStand never initializes or terminates PacketEvents: the plugin is a hard dependency and
 * owns its own lifecycle. Listeners run on PacketEvents' network threads, so callbacks only
 * hand immutable data (UUIDs) to thread-safe sinks; Bukkit state is touched on the server
 * thread by the gameplay code that receives it.
 */
public final class PacketManager {
    private PacketListenerCommon input;
    private PacketListenerCommon advancements;
    private boolean registered;

    /**
     * @param onUse   called for every use/placement input, on a networking thread
     * @param inMatch thread-safe participant predicate (see {@code Game.inMatch})
     */
    public PacketManager(Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        this.input = new InputPacketListener(onUse);
        this.advancements = new AdvancementPacketListener(inMatch);
    }

    /** Registers both listeners. Throws if PacketEvents is unavailable or the version is unsupported. */
    public void register() {
        if (registered) return;
        var api = PacketEvents.getAPI();
        if (api == null) {
            throw new IllegalStateException("PacketEvents plugin is loaded but its API is unavailable");
        }
        if (api.getServerManager().getVersion() == ServerVersion.ERROR) {
            throw new IllegalStateException(
                    "PacketEvents does not recognise this server version; update PacketEvents");
        }
        var events = api.getEventManager();
        try {
            input = events.registerListener(input);
            advancements = events.registerListener(advancements);
            registered = true;
        } catch (RuntimeException e) {
            // Never leave a half-registered packet layer behind.
            if (input != null) events.unregisterListener(input);
            if (advancements != null) events.unregisterListener(advancements);
            registered = false;
            throw new IllegalStateException("Failed to register PacketEvents listeners", e);
        }
    }

    /** Unregisters every listener; safe to call more than once and when registration never happened. */
    public void unregister() {
        if (!registered) return;
        registered = false;
        var api = PacketEvents.getAPI();
        if (api == null) return;
        var events = api.getEventManager();
        events.unregisterListener(input);
        events.unregisterListener(advancements);
    }
}
