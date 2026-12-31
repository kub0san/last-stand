package dev.laststand.game;

import dev.laststand.core.BandageRules;
import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.ShopScreen;
import dev.laststand.core.Ownership;
import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import java.util.function.BiFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/**
 * Multi-screen shop GUI. Screens:
 * <ul>
 *   <li>CATEGORIES - pick a category</li>
 *   <li>ITEMS - browse items within a category</li>
 *   <li>DETAIL - view one item and purchase/sell/upgrade it</li>
 * </ul>
 * All menu interactions are server-controlled; shift-click, drag, number-key swapping,
 * and other inventory manipulation are cancelled by the listener.
 */
final class ShopMenu implements InventoryHolder {
    private static final NamespacedKey ACTION_KEY = new NamespacedKey("laststand", "shop_action");

    private final Inventory inventory;
    private final ShopScreen screen;
    private final ShopCategory category;
    private final ShopItemDef item;
    private final List<ShopItemDef> items;
    private final int cash;
    private final boolean packAvailable;

    ShopMenu(int cash, ShopScreen screen, ShopCategory category, ShopItemDef item,
             List<ShopItemDef> items, BiFunction<String, Integer, Integer> priceResolver, boolean packAvailable) {
        this.cash = cash;
        this.screen = screen;
        this.category = category;
        this.item = item;
        this.items = items;
        this.packAvailable = packAvailable;
        inventory = Bukkit.createInventory(this, 27, Component.text("Shop - $" + cash));
        render(priceResolver);
    }

    ShopScreen screen() { return screen; }
    ShopCategory category() { return category; }
    ShopItemDef item() { return item; }
    List<ShopItemDef> items() { return items; }

    @Override
    public Inventory getInventory() { return inventory; }

    private void render(BiFunction<String, Integer, Integer> priceResolver) {
        switch (screen) {
            case CATEGORIES -> renderCategories();
            case ITEMS -> renderItems(priceResolver);
            case DETAIL -> renderDetail(priceResolver);
        }
    }

    private void renderCategories() {
        int i = 0;
        for (ShopCategory cat : ShopCategory.values()) {
            Material iconMat = switch (cat) {
                case BASE -> Material.ANVIL;
                case GUNS -> Material.CROSSBOW;
                case UTILITIES -> Material.DISPENSER;
                case MEDICINE -> Material.PAPER;
            };
            ItemStack icon = new ItemStack(iconMat);
            if (cat == ShopCategory.MEDICINE) bandageModel(icon, packAvailable);
            icon.editMeta(meta -> {
                meta.displayName(Component.text(cat.displayName));
                meta.lore(List.of(Component.text("Browse " + cat.displayName.toLowerCase() + " items")));
            });
            inventory.setItem(i++, icon);
        }
        inventory.setItem(8, balanceItem());
    }

    private void renderItems(BiFunction<String, Integer, Integer> priceResolver) {
        for (int i = 0; i < Math.min(items.size(), 18); i++) {
            ShopItemDef def = items.get(i);
            int price = priceResolver.apply(def.id(), def.defaultPrice());
            ItemStack icon = new ItemStack(def.icon());
            if (BandageRules.ITEM_ID.equals(def.id())) bandageModel(icon, packAvailable);
            String priceLine = "ammo".equals(def.id())
                    ? "Per ammo unit (see ammo.box.price-per-unit)"
                    : "$" + price;
            icon.editMeta(meta -> {
                meta.displayName(Component.text(def.displayName()));
                meta.lore(List.of(
                    Component.text(def.description()),
                    Component.text(priceLine)
                ));
            });
            inventory.setItem(i, icon);
        }
        inventory.setItem(18, backItem());
        inventory.setItem(26, balanceItem());
    }

    private void renderDetail(BiFunction<String, Integer, Integer> priceResolver) {
        if (item == null) return;
        int price = priceResolver.apply(item.id(), item.defaultPrice());
        boolean variablePriced = "ammo".equals(item.id());
        String priceLine = variablePriced
                ? "Price: per ammo unit (ammo.box.price-per-unit)"
                : "Price: $" + price;

        // Item icon at slot 0
        ItemStack icon = new ItemStack(item.icon());
        if (BandageRules.ITEM_ID.equals(item.id())) bandageModel(icon, packAvailable);
        icon.editMeta(meta -> {
            meta.displayName(Component.text(item.displayName()));
            meta.lore(List.of(
                Component.text(item.description()),
                Component.text(priceLine),
                Component.text("Ownership: " + item.ownership())
            ));
        });
        inventory.setItem(0, icon);

        // Sale value info
        if (item.supports(ShopOperation.SELL) && item.saleValue() > 0) {
            ItemStack saleInfo = new ItemStack(Material.GOLD_INGOT);
            saleInfo.editMeta(meta -> {
                meta.displayName(Component.text("Sell value: $" + item.saleValue()));
                meta.lore(List.of(Component.text("Click SELL to sell a full stack")));
            });
            inventory.setItem(3, saleInfo);
        }

        // Upgrade level info
        if (item.supports(ShopOperation.UPGRADE)) {
            ItemStack upgradeInfo = new ItemStack(Material.EXPERIENCE_BOTTLE);
            upgradeInfo.editMeta(meta -> {
                meta.displayName(Component.text("Base Reinforcement"));
                meta.lore(List.of(
                    Component.text("Track: " + item.upgradeTrackId()),
                    Component.text("Max level: " + item.maxUpgradeLevel())
                ));
            });
            inventory.setItem(4, upgradeInfo);
        }

        // Action buttons (only for supported operations)
        int btn = 6;
        if (item.supports(ShopOperation.PURCHASE)) {
            String label = variablePriced ? "Restock Ammo Box" : "Purchase - $" + price;
            inventory.setItem(btn++, actionButton(Material.LIME_WOOL, "purchase",
                Component.text(label)));
        }
        if (item.supports(ShopOperation.SELL)) {
            inventory.setItem(btn++, actionButton(Material.YELLOW_WOOL, "sell",
                Component.text("Sell - $" + item.saleValue())));
        }
        if (item.supports(ShopOperation.UPGRADE)) {
            inventory.setItem(btn++, actionButton(Material.IRON_BLOCK, "upgrade",
                Component.text("Upgrade to next level")));
        }

        inventory.setItem(18, backItem());
        inventory.setItem(26, balanceItem());
    }

    private static void bandageModel(ItemStack item, boolean packAvailable) {
        if (packAvailable) item.setData(DataComponentTypes.ITEM_MODEL, BandageHandler.ITEM_MODEL);
    }

    private ItemStack backItem() {
        return actionButton(Material.BARRIER, "back", Component.text("Back"));
    }

    private ItemStack balanceItem() {
        ItemStack is = new ItemStack(Material.EMERALD_BLOCK);
        is.editMeta(meta -> meta.displayName(Component.text("Balance: $" + cash)));
        return is;
    }

    private ItemStack actionButton(Material mat, String action, Component name) {
        ItemStack is = new ItemStack(mat);
        is.editMeta(meta -> {
            meta.displayName(name);
            meta.getPersistentDataContainer().set(ACTION_KEY, PersistentDataType.STRING, action);
        });
        return is;
    }
}
