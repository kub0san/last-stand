package dev.laststand.weapon;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;

/** Uses the flamethrower; no vanilla fire is ever involved. */
public final class FlameListener implements Listener {
    private final Flamethrower flame;

    public FlameListener(Flamethrower flame) {
        this.flame = flame;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        use(e.getPlayer(), e.getItem(), () -> e.setCancelled(true));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntity(PlayerInteractEntityEvent e) {
        if (e.getHand() == null) return;
        use(e.getPlayer(), e.getPlayer().getInventory().getItem(e.getHand()), () -> e.setCancelled(true));
    }

    private void use(Player player, ItemStack item, Runnable cancel) {
        if (item == null) return;
        if (flame.isFlamethrower(item)) {
            cancel.run();
            flame.trigger(player);
        }
    }
}
