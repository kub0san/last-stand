package dev.laststand.packet;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.EventManager;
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
    /** Registration seam so listener lifecycle can be tested without a live server. */
    interface ListenerControl {
        PacketListenerCommon register(PacketListenerCommon listener);

        void unregister(PacketListenerCommon listener);
    }

    private PacketListenerCommon input;
    private PacketListenerCommon advancements;
    private ListenerControl control;
    private boolean registered;

    /**
     * @param onUse   called for every use/placement input, on a networking thread
     * @param inMatch thread-safe participant predicate (see {@code Game.inMatch})
     */
    public PacketManager(Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        this(null, onUse, inMatch);
    }

    /** Test seam: supplies a registration control instead of the PacketEvents event manager. */
    PacketManager(ListenerControl control, Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        this.control = control;
        this.input = new InputPacketListener(onUse);
        this.advancements = new AdvancementPacketListener(inMatch);
    }

    /** Registers both listeners. Throws if PacketEvents is unavailable or the version is unsupported. */
    public void register() {
        if (registered) return;
        if (control == null) control = realControl();
        try {
            input = control.register(input);
            advancements = control.register(advancements);
            registered = true;
        } catch (RuntimeException | LinkageError e) {
            // Never leave a half-registered packet layer behind, even when registration throws an Error.
            unregisterQuietly(input);
            unregisterQuietly(advancements);
            registered = false;
            throw e;
        }
    }

    /** Unregisters both listeners best-effort; safe to call more than once and when never registered. */
    public void unregister() {
        if (control == null) return;
        unregisterQuietly(input);
        unregisterQuietly(advancements);
        registered = false;
    }

    private static ListenerControl realControl() {
        var api = PacketEvents.getAPI();
        if (api == null) {
            throw new IllegalStateException("PacketEvents plugin is loaded but its API is unavailable");
        }
        if (api.getServerManager().getVersion() == ServerVersion.ERROR) {
            throw new IllegalStateException(
                    "PacketEvents does not recognise this server version; update PacketEvents");
        }
        return new PacketEventsControl(api.getEventManager());
    }

    private void unregisterQuietly(PacketListenerCommon listener) {
        if (listener == null || control == null) return;
        try {
            control.unregister(listener);
        } catch (RuntimeException | LinkageError ignored) {
            // Best effort: one failure must not prevent removing the other listener.
        }
    }

    private static final class PacketEventsControl implements ListenerControl {
        private final EventManager events;

        private PacketEventsControl(EventManager events) {
            this.events = events;
        }

        @Override
        public PacketListenerCommon register(PacketListenerCommon listener) {
            return events.registerListener(listener);
        }

        @Override
        public void unregister(PacketListenerCommon listener) {
            events.unregisterListener(listener);
        }
    }
}
