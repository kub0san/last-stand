package dev.laststand.weapon;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Uses the flamethrower and its fuel; no vanilla fire is ever involved. */
public final class FlameListener implements Listener {
    private final Flamethrower flame;

    public FlameListener(Flamethrower flame) {
        this.flame = flame;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        use(e.getPlayer(), e.getHand(), e.getItem(), () -> e.setCancelled(true));
    }

    @EventHandler
    public void onEntity(PlayerInteractEntityEvent e) {
        Player player = e.getPlayer();
        use(player, e.getHand(), player.getInventory().getItem(e.getHand()), () -> e.setCancelled(true));
    }

    private void use(Player player, EquipmentSlot hand, ItemStack item, Runnable cancel) {
        if (hand == null || item == null) return;
        if (flame.isFlamethrower(item)) {
            cancel.run();
            flame.trigger(player);
        } else if (flame.isFuel(item)) {
            cancel.run();
            flame.refuel(player, item);
            player.getInventory().setItem(hand, item.getAmount() <= 0 ? null : item);
        }
    }
}
