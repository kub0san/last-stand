package dev.laststand.packet.listener;

import dev.laststand.packet.outbound.AdvancementPacketSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Clears synthetic LastStand advancements from a client that rejoined or restarted, so stale
 * definitions cannot survive across sessions. This is client-only: it never grants or revokes
 * server advancement progress.
 */
public final class AdvancementCleanupListener implements Listener {
    private final AdvancementPacketSender sender;

    public AdvancementCleanupListener(AdvancementPacketSender sender) {
        this.sender = sender;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        sender.cleanup(event.getPlayer());
    }
}
