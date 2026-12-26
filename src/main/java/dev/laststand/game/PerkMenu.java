package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Lobby perk selection GUI. Three category rows; click one perk per category.
 * Selected perks show an enchantment glint. Confirm saves to the player profile.
 */
final class PerkMenu implements InventoryHolder {
    private final Inventory inventory;
    private final PerkProfile profile;
    private final boolean confirmEnabled;

    PerkMenu(PerkProfile profile) {
        this.profile = profile;
        this.confirmEnabled = profile.complete();
        inventory = Bukkit.createInventory(this, 27, Component.text("Perk Selection"));
        render();
    }

    @Override
    public Inventory getInventory() { return inventory; }

    PerkProfile profile() { return profile; }
    boolean confirmEnabled() { return confirmEnabled; }

    private void render() {
        int row = 0;
        for (PerkCategory cat : PerkCategory.values()) {
            // Category label
            ItemStack label = new ItemStack(Material.BOOK);
            label.editMeta(meta -> {
                meta.displayName(Component.text(cat.displayName, NamedTextColor.GOLD));
                meta.lore(List.of(Component.text("Select one " + cat.displayName.toLowerCase() + " perk")));
            });
            inventory.setItem(row * 9, label);

            // Perk options for this category
            List<PerkDef> perks = PerkCatalogue.byCategory(cat);
            String selected = profile.selection(cat);
            for (int i = 0; i < perks.size() && i < 3; i++) {
                PerkDef def = perks.get(i);
                boolean isSelected = selected != null && selected.equals(def.id());
                inventory.setItem(row * 9 + 1 + i, perkItem(def, isSelected));
            }

            row++;
        }

        // Confirm button
        ItemStack confirm = new ItemStack(confirmEnabled ? Material.LIME_WOOL : Material.GRAY_WOOL);
        confirm.editMeta(meta -> {
            meta.displayName(Component.text(confirmEnabled ? "Confirm Loadout" : "Select all 3 perks",
                    confirmEnabled ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            meta.lore(List.of(Component.text("Save perk selections to your profile")));
        });
        inventory.setItem(18, confirm);

        // Close button
        ItemStack close = new ItemStack(Material.BARRIER);
        close.editMeta(meta -> meta.displayName(Component.text("Close", NamedTextColor.RED)));
        inventory.setItem(26, close);
    }

    private ItemStack perkItem(PerkDef def, boolean selected) {
        Material icon = switch (def.category()) {
            case OFFENSE -> Material.CROSSBOW;
            case DEFENSE -> Material.SHIELD;
            case ECONOMY -> Material.EMERALD;
        };
        ItemStack is = new ItemStack(icon);
        ItemMeta meta = is.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(def.displayName(),
                    selected ? NamedTextColor.GREEN : NamedTextColor.WHITE));
            meta.lore(List.of(
                Component.text(def.description(), NamedTextColor.GRAY),
                Component.text(selected ? "SELECTED" : "Click to select", NamedTextColor.YELLOW)
            ));
            if (selected) {
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            is.setItemMeta(meta);
        }
        return is;
    }
}
