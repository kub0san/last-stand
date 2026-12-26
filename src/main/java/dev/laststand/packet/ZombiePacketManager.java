package dev.laststand.packet;

import com.github.retrooper.packetevents.PacketEvents;
import dev.laststand.packet.listener.ZombieBodyListener;
import java.util.function.IntPredicate;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Lifecycle for the zombie PacketEvents listener. Kept apart from PacketManager so each packet
 * feature registers and unregisters independently.
 */
public final class ZombiePacketManager {
    private final Logger logger;
    private final ZombieBodyListener listener;
    private boolean registered;

    public ZombiePacketManager(Logger logger, IntPredicate modelledZombie) {
        this.logger = logger;
        this.listener = new ZombieBodyListener(modelledZombie);
    }

    public void register() {
        if (registered) return;
        var api = PacketEvents.getAPI();
        if (api == null) throw new IllegalStateException("PacketEvents API unavailable");
        try {
            api.getEventManager().registerListener(listener);
            registered = true;
        } catch (RuntimeException | LinkageError e) {
            logger.log(Level.SEVERE, "Could not register the zombie packet listener", e);
            throw e;
        }
    }

    public void unregister() {
        if (!registered) return;
        try {
            PacketEvents.getAPI().getEventManager().unregisterListener(listener);
            registered = false;
        } catch (RuntimeException | LinkageError e) {
            logger.log(Level.WARNING, "Failed to unregister the zombie packet listener; it stays flagged", e);
        }
    }
}
