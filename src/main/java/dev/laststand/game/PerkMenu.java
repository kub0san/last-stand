package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import java.util.List;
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
 * Lobby perk selection GUI. 36 slots.
 * <ul>
 *   <li>Offense: label 0, perks 1-3</li>
 *   <li>Defense: label 9, perks 10-12</li>
 *   <li>Economy: label 18, perks 19-21</li>
 *   <li>Confirm: 27, Close: 35</li>
 * </ul>
 * Selection remains editable until confirmed; closing discards uncommitted changes.
 */
final class PerkMenu implements InventoryHolder {
    private static final int CONFIRM_SLOT = 27;
    private static final int CLOSE_SLOT = 35;

    private final Inventory inventory;
    private final PerkProfile profile;
    private final boolean confirmEnabled;

    PerkMenu(PerkProfile profile) {
        this.profile = profile;
        this.confirmEnabled = profile.complete();
        inventory = Bukkit.createInventory(this, 36, Component.text("Perk Selection"));
        render();
    }

    @Override
    public Inventory getInventory() { return inventory; }

    PerkProfile profile() { return profile; }
    boolean confirmEnabled() { return confirmEnabled; }
    static int confirmSlot() { return CONFIRM_SLOT; }
    static int closeSlot() { return CLOSE_SLOT; }

    static int labelSlot(PerkCategory cat) { return cat.ordinal() * 9; }
    static int firstPerkSlot(PerkCategory cat) { return labelSlot(cat) + 1; }

    private void render() {
        for (PerkCategory cat : PerkCategory.values()) {
            // Category label
            ItemStack label = new ItemStack(Material.BOOK);
            label.editMeta(meta -> {
                meta.displayName(Component.text(cat.displayName, NamedTextColor.GOLD));
                meta.lore(List.of(Component.text("Select one " + cat.displayName.toLowerCase() + " perk")));
            });
            inventory.setItem(labelSlot(cat), label);

            // Perk options for this category (exactly three slots)
            List<PerkDef> perks = PerkCatalogue.byCategory(cat);
            String selected = profile.selection(cat);
            for (int i = 0; i < 3 && i < perks.size(); i++) {
                PerkDef def = perks.get(i);
                boolean isSelected = selected != null && selected.equals(def.id());
                inventory.setItem(firstPerkSlot(cat) + i, perkItem(def, isSelected));
            }
        }

        // Confirm button (only when the loadout is complete and valid)
        ItemStack confirm = new ItemStack(confirmEnabled ? Material.LIME_WOOL : Material.GRAY_WOOL);
        confirm.editMeta(meta -> {
            meta.displayName(Component.text(confirmEnabled ? "Confirm Loadout" : "Select all 3 perks",
                    confirmEnabled ? NamedTextColor.GREEN : NamedTextColor.GRAY));
            meta.lore(List.of(Component.text("Save perk selections to your profile")));
        });
        inventory.setItem(CONFIRM_SLOT, confirm);

        // Close button
        ItemStack close = new ItemStack(Material.BARRIER);
        close.editMeta(meta -> meta.displayName(Component.text("Close", NamedTextColor.RED)));
        inventory.setItem(CLOSE_SLOT, close);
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