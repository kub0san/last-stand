package dev.laststand.weapon;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Drives the hitscan guns from right-click input. */
public final class HitscanListener implements Listener {
    private final Arsenal arsenal;

    public HitscanListener(Arsenal arsenal) {
        this.arsenal = arsenal;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        HitscanGun gun = gun(e.getItem());
        if (gun == null) return;
        e.setCancelled(true);
        gun.trigger(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        HitscanGun gun = gun(e.getPlayer().getInventory().getItemInMainHand());
        if (gun == null) return;
        e.setCancelled(true);
        gun.trigger(e.getPlayer());
    }

    /** Failsafe: a hitscan gun must never shoot a real arrow. */
    @EventHandler
    public void onShootBow(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player)) return;
        if (gun(e.getBow()) != null || gun(e.getConsumable()) != null) e.setCancelled(true);
    }

    private HitscanGun gun(ItemStack item) {
        return arsenal.gun(item) instanceof HitscanGun gun && gun.enabled() ? gun : null;
    }
}
