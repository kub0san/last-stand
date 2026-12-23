package dev.laststand.game;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public final class ShopListener implements Listener {
    private final Game game;

    public ShopListener(Game game) { this.game = game; }

    @EventHandler // air clicks arrive pre-cancelled, so no ignoreCancelled
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || !e.getAction().isRightClick()) return;
        if (!game.isShopToken(e.getItem())) return;
        e.setCancelled(true);
        game.openShop(e.getPlayer());
    }

    /** No ignoreCancelled: GameListener already cancels clicks in other inventories. */
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ShopMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != menu.getInventory()) return;
        if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
        ShopItem[] items = ShopItem.values();
        if (e.getSlot() >= 0 && e.getSlot() < items.length) game.buy(player, items[e.getSlot()]);
    }
}
