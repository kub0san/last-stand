package dev.laststand.game;

import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public final class GameListener implements Listener {
    private final Game game;

    public GameListener(Game game) { this.game = game; }

    /** Blocks friendly fire and attacks by downed players. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent e) {
        if (!game.match().running()) return;
        var source = e.getDamager() instanceof Projectile shot && shot.getShooter() instanceof Player shooter
                ? shooter : e.getDamager();
        if (!(source instanceof Player attacker)) return;
        Participant p = game.participant(attacker);
        if (p != null && (p.state != Participant.State.STANDING || e.getEntity() instanceof Player)) {
            e.setCancelled(true);
        }
    }

    /** Turns lethal damage into being downed. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player) || game.match().phase() == dev.laststand.core.Match.Phase.LOBBY) return;
        Participant p = game.participant(player);
        if (p == null) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getCause() == EntityDamageEvent.DamageCause.KILL) {
            e.setCancelled(true);
            player.teleport(game.playerSpawn());
            p.out();
        } else if (!game.match().running() || p.state != Participant.State.STANDING) {
            e.setCancelled(true);
        } else if (e.getFinalDamage() >= player.getHealth()) {
            e.setCancelled(true);
            game.down(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        // Keeps kit items from leaking out of the match.
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY
                && game.participant(e.getPlayer()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { game.leave(e.getPlayer()); }
}
