package dev.laststand.packet.listener;

import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Syncs the synthetic LastStand advancements tab on join (or clears stale entries when disabled)
 * and drops per-session sync state on quit. Client-only: never modifies server advancement state.
 */
public final class AdvancementCleanupListener implements Listener {
    private final Consumer<Player> onJoin;
    private final Consumer<UUID> onQuit;

    public AdvancementCleanupListener(Consumer<Player> onJoin, Consumer<UUID> onQuit) {
        this.onJoin = onJoin;
        this.onQuit = onQuit;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        onJoin.accept(event.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        onQuit.accept(event.getPlayer().getUniqueId());
    }
}
