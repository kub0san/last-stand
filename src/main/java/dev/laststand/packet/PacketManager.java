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
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Owns PacketEvents listener registration and lifecycle for LastStand.
 *
 * <p>LastStand never initializes or terminates PacketEvents: the plugin is a hard dependency and
 * owns its own lifecycle. Listeners run on PacketEvents' network threads, so callbacks only
 * hand immutable data (UUIDs) to thread-safe sinks; Bukkit state is touched on the server
 * thread by the gameplay code that receives it.
 *
 * <p>Registration and removal state is tracked per listener. A failed removal stays flagged so a
 * later cleanup retries it, while the other listener is still attempted. LastStand's shutdown
 * makes a bounded second unregister attempt; if that also fails, the listener remains flagged and
 * logged with no further automatic retry. Registration rollback covers both exceptions and errors,
 * and never leaves one listener registered without the other unless removal itself genuinely failed
 * (which is logged and retried by the next cleanup attempt).
 */
public final class PacketManager {
    /** Registration seam so listener lifecycle can be tested without a live server. */
    interface ListenerControl {
        PacketListenerCommon register(PacketListenerCommon listener);

        void unregister(PacketListenerCommon listener);
    }

    private final Logger logger;
    private PacketListenerCommon input;
    private PacketListenerCommon advancements;
    private ListenerControl control;
    private boolean inputRegistered;
    private boolean advancementsRegistered;

    /**
     * @param logger    logs cleanup failures with listener identity and the full exception
     * @param onUse     called for every use/placement input, on a networking thread
     * @param inMatch   thread-safe participant predicate (see {@code Game.inMatch})
     */
    public PacketManager(Logger logger, Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        this(logger, null, onUse, inMatch);
    }

    /** Test seam: supplies a registration control instead of the PacketEvents event manager. */
    PacketManager(Logger logger, ListenerControl control, Consumer<UUID> onUse, Predicate<UUID> inMatch) {
        this.logger = logger;
        this.control = control;
        this.input = new InputPacketListener(onUse);
        this.advancements = new AdvancementPacketListener(logger, inMatch);
    }

    /** Registers any listener not currently registered. Throws if PacketEvents is unavailable. */
    public void register() {
        if (control == null) control = realControl();
        try {
            if (!inputRegistered) {
                input = control.register(input);
                inputRegistered = true;
            }
            if (!advancementsRegistered) {
                advancements = control.register(advancements);
                advancementsRegistered = true;
            }
        } catch (RuntimeException | LinkageError e) {
            rollbackRegistration();
            throw e;
        }
    }

    /**
     * Unregisters every listener that is still registered. Both listeners are attempted even if
     * one removal fails; a failed listener remains flagged for a later cleanup retry.
     */
    public void unregister() {
        if (control == null) return;
        if (inputRegistered && unregisterListener(input, "input")) inputRegistered = false;
        if (advancementsRegistered && unregisterListener(advancements, "advancements")) {
            advancementsRegistered = false;
        }
    }

    private void rollbackRegistration() {
        // Attempt both independently: the second listener may have been registered before the
        // failure. Only failures for listeners we know were registered are logged, to avoid
        // noise when the failed registration never got that far.
        if (unregisterListener(input, "input", inputRegistered)) inputRegistered = false;
        if (unregisterListener(advancements, "advancements", advancementsRegistered)) {
            advancementsRegistered = false;
        }
    }

    private boolean unregisterListener(PacketListenerCommon listener, String name) {
        return unregisterListener(listener, name, true);
    }

    private boolean unregisterListener(PacketListenerCommon listener, String name, boolean logFailure) {
        try {
            control.unregister(listener);
            return true;
        } catch (RuntimeException | LinkageError e) {
            if (logFailure) {
                logger.log(Level.WARNING,
                        "Failed to unregister PacketEvents " + name + " listener " + identity(listener)
                                + "; will retry on next cleanup",
                        e);
            }
            return false;
        }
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

    private static String identity(PacketListenerCommon listener) {
        return listener.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(listener));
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
