package dev.laststand.weapon;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

/** Drives the grenade launcher from player input and projectile hits. */
public final class GrenadeListener implements Listener {
    private final GrenadeLauncher launcher;

    public GrenadeListener(GrenadeLauncher launcher) { this.launcher = launcher; }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !launcher.isLauncher(e.getItem())) return;
        // Cancel both so the crossbow never starts charging an arrow.
        if (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK) {
            e.setCancelled(true);
        }
        if (e.getAction() == Action.RIGHT_CLICK_AIR) launcher.fire(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (!launcher.isLauncher(e.getPlayer().getInventory().getItemInMainHand())) return;
        e.setCancelled(true);
        launcher.fire(e.getPlayer());
    }

    /** Failsafe: a launcher must never shoot a real arrow. */
    @EventHandler
    public void onShootBow(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (launcher.isLauncher(e.getBow()) || launcher.isLauncher(e.getConsumable())) e.setCancelled(true);
    }

    @EventHandler
    public void onHit(ProjectileHitEvent e) {
        launcher.onHit(e);
    }
}
