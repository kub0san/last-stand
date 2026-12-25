package dev.laststand.ammo;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class AmmoBoxListener implements Listener {
    private final AmmoBox box;

    public AmmoBoxListener(AmmoBox box) { this.box = box; }

    /** LOWEST and cancelled, so a gun in hand does not also fire at the box. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(PlayerInteractEntityEvent e) {
        if (!box.isHitbox(e.getRightClicked())) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) box.refill(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) { box.cancel(e.getPlayer().getUniqueId()); }
}
