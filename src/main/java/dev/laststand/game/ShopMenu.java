package dev.laststand.game;

import java.util.List;
import java.util.function.BiFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Slot number = index in catalogue list. */
final class ShopMenu implements InventoryHolder {
    private final Inventory inventory;
    private final List<ShopItemDef> items;

    ShopMenu(int cash, List<ShopItemDef> items, BiFunction<String, Integer, Integer> priceResolver) {
        this.items = items;
        int size = ((items.size() / 9) + 1) * 9;
        if (size < 9) size = 9;
        if (size > 54) size = 54;
        inventory = Bukkit.createInventory(this, size, Component.text("Shop - you have $" + cash));
        for (int i = 0; i < items.size() && i < size; i++) {
            ShopItemDef def = items.get(i);
            int price = priceResolver.apply(def.id(), def.defaultPrice());
            ItemStack icon = new ItemStack(def.icon());
            icon.editMeta(meta -> {
                meta.displayName(Component.text(def.displayName()));
                meta.lore(List.of(
                    Component.text(def.description()),
                    Component.text("$" + price)
                ));
            });
            inventory.setItem(i, icon);
        }
    }

    List<ShopItemDef> items() { return items; }

    @Override
    public Inventory getInventory() { return inventory; }
}