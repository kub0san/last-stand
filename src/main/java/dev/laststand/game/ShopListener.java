package dev.laststand.game;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class ShopListener implements Listener {
    private final Game game;

    public ShopListener(Game game) { this.game = game; }

    /** No ignoreCancelled: GameListener already cancels clicks in other inventories. */
    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ShopMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != menu.getInventory()) return;
        if (e.getClick() != ClickType.LEFT && e.getClick() != ClickType.RIGHT) return;
        int slot = e.getSlot();
        java.util.List<ShopItemDef> items = menu.items();
        if (slot < 0 || slot >= items.size()) return;
        ShopItemDef def = items.get(slot);
        if (e.getClick() == ClickType.LEFT) {
            if (def.supports(dev.laststand.core.ShopOperation.UPGRADE) && def.supports(dev.laststand.core.ShopOperation.PURCHASE)) {
                // For base_reinforce: first purchase activates, subsequent upgrades
                int level = game.upgradeLevel(def.upgradeTrackId());
                if (level == 0) {
                    ShopService.Result r = ShopService.purchase(player, def, game);
                    if (r.success()) {
                        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                        game.openShop(player);
                    } else {
                        game.notice(player, r.message());
                    }
                } else {
                    ShopService.Result r = ShopService.upgrade(player, def, game);
                    if (r.success()) {
                        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                        game.openShop(player);
                    } else {
                        game.notice(player, r.message());
                    }
                }
            } else {
                ShopService.Result r = ShopService.purchase(player, def, game);
                if (r.success()) {
                    player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                    game.openShop(player);
                } else {
                    game.notice(player, r.message());
                }
            }
        } else {
            if (def.supports(dev.laststand.core.ShopOperation.SELL)) {
                ShopService.Result r = ShopService.sell(player, def, game);
                if (r.success()) game.openShop(player);
                else game.notice(player, r.message());
            }
        }
    }
}