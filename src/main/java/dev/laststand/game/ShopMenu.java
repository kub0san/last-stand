package dev.laststand.game;

import java.util.List;
import java.util.function.Function;
import java.util.function.ToIntFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Slot number = ShopItem ordinal. */
final class ShopMenu implements InventoryHolder {
    private final Inventory inventory;

    ShopMenu(int cash, ToIntFunction<ShopItem> price, Function<ShopItem, ItemStack> iconFor) {
        inventory = Bukkit.createInventory(this, 18, Component.text("Shop - you have $" + cash));
        for (ShopItem item : ShopItem.values()) {
            ItemStack icon = iconFor.apply(item);
            icon.editMeta(meta -> {
                meta.displayName(Component.text(item.label));
                meta.lore(List.of(Component.text(item.description),
                        Component.text("$" + price.applyAsInt(item))));
            });
            inventory.setItem(item.ordinal(), icon);
        }
    }

    @Override public Inventory getInventory() { return inventory; }
}
