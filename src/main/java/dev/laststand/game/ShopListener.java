package dev.laststand.game;

import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.ShopScreen;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

/** Handles all shop menu clicks: navigation and transactions. */
public final class ShopListener implements Listener {
    private static final NamespacedKey ACTION_KEY = new NamespacedKey("laststand", "shop_action");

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
        String action = readAction(e.getCurrentItem());

        switch (menu.screen()) {
            case CATEGORIES -> handleCategories(menu, player, slot);
            case ITEMS -> handleItems(menu, player, slot, action);
            case DETAIL -> handleDetail(menu, player, slot, action);
        }
    }

    private void handleCategories(ShopMenu menu, Player player, int slot) {
        if (slot < 0 || slot >= ShopCategory.values().length) return;
        ShopCategory cat = ShopCategory.values()[slot];
        List<ShopItemDef> catItems = ShopCatalogue.byCategory(cat);
        game.openShop(player, ShopScreen.ITEMS, cat, null, catItems);
    }

    private void handleItems(ShopMenu menu, Player player, int slot, String action) {
        if ("back".equals(action)) {
            game.openShop(player, ShopScreen.CATEGORIES, null, null, ShopCatalogue.all());
            return;
        }
        List<ShopItemDef> items = menu.items();
        if (slot < 0 || slot >= items.size()) return;
        ShopItemDef def = items.get(slot);
        game.openShop(player, ShopScreen.DETAIL, menu.category(), def, items);
    }

    private void handleDetail(ShopMenu menu, Player player, int slot, String action) {
        ShopItemDef def = menu.item();
        if (def == null) return;

        if ("back".equals(action)) {
            List<ShopItemDef> catItems = ShopCatalogue.byCategory(menu.category());
            game.openShop(player, ShopScreen.ITEMS, menu.category(), null, catItems);
            return;
        }

        if ("purchase".equals(action) && def.supports(ShopOperation.PURCHASE)) {
            ShopService.Result r = ShopService.purchase(player, def, game);
            handleTransactionResult(player, r, menu);
        } else if ("sell".equals(action) && def.supports(ShopOperation.SELL)) {
            ShopService.Result r = ShopService.sell(player, def, game);
            handleTransactionResult(player, r, menu);
        } else if ("upgrade".equals(action) && def.supports(ShopOperation.UPGRADE)) {
            ShopService.Result r = ShopService.upgrade(player, def, game);
            handleTransactionResult(player, r, menu);
        }
    }

    private void handleTransactionResult(Player player, ShopService.Result r, ShopMenu menu) {
        if (r.success()) {
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
            // Reopen the same screen to reflect updated state (balance, upgrade level, etc.)
            switch (menu.screen()) {
                case DETAIL -> game.openShop(player, ShopScreen.DETAIL, menu.category(), menu.item(), menu.items());
                case ITEMS -> game.openShop(player, ShopScreen.ITEMS, menu.category(), null, menu.items());
                case CATEGORIES -> game.openShop(player, ShopScreen.CATEGORIES, null, null, ShopCatalogue.all());
            }
        } else {
            game.notice(player, r.message());
        }
    }

    private static String readAction(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer()
                .get(ACTION_KEY, PersistentDataType.STRING);
    }
}