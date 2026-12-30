package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import dev.laststand.core.PerkProgression;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;

final class PerkMenu implements InventoryHolder {
    static final int SIZE = 54;
    static final int INFO_SLOT = 4;
    static final int CLOSE_SLOT = 8;

    private final Inventory inventory;
    private final PerkProfile profile;

    PerkMenu(PerkProfile profile) {
        this.profile = profile;
        this.inventory = Bukkit.createInventory(this, SIZE, Component.text("Perks"));
        render();
    }

    static int equipSlot(int index) { return 10 + 2 * index; }

    static int categorySlot(PerkCategory category) { return 18 + category.ordinal() * 9; }

    static int perkSlot(PerkCategory category, int column) { return categorySlot(category) + 2 + column; }

    PerkProfile profile() { return profile; }

    @Override
    public Inventory getInventory() { return inventory; }

    private void render() {
        renderInfo();
        for (int i = 0; i < PerkProgression.SLOT_COUNT; i++) inventory.setItem(equipSlot(i), equipItem(i));
        for (PerkCategory category : PerkCategory.values()) {
            inventory.setItem(categorySlot(category), categoryItem(category));
            List<PerkDef> perks = PerkCatalogue.byCategory(category);
            for (int column = 0; column < perks.size(); column++) {
                inventory.setItem(perkSlot(category, column), perkItem(perks.get(column)));
            }
        }
        inventory.setItem(CLOSE_SLOT, item(Material.BARRIER, 1, "Close", NamedTextColor.RED, List.of()));
    }

    private void renderInfo() {
        int level = profile.playerLevel();
        List<Component> lore = new ArrayList<>();
        if (level >= PerkProgression.MAX_LEVEL) {
            lore.add(line("Max level reached", NamedTextColor.GOLD));
        } else {
            long into = profile.xp() - PerkProgression.xpForLevel(level);
            long span = PerkProgression.xpForLevel(level + 1) - PerkProgression.xpForLevel(level);
            lore.add(line("XP " + into + "/" + span + " to level " + (level + 1), NamedTextColor.GRAY));
        }
        lore.add(line("Perk points: " + profile.pointsAvailable() + " available of " + profile.pointsEarned(),
                NamedTextColor.YELLOW));
        lore.add(line("Left-click a perk to buy or upgrade it", NamedTextColor.DARK_GRAY));
        lore.add(line("Right-click a perk to equip or unequip it", NamedTextColor.DARK_GRAY));
        inventory.setItem(INFO_SLOT, item(Material.BOOK, level, "Level " + level, NamedTextColor.GOLD, lore));
    }

    private ItemStack equipItem(int index) {
        PerkCategory category = PerkProgression.slotCategory(index);
        if (!profile.isSlotUnlocked(index)) {
            return item(Material.BARRIER, 1, "Locked", NamedTextColor.DARK_GRAY, List.of(
                    line("Unlocks at level " + PerkProgression.slotUnlockLevel(index)
                            + " (" + category.displayName + " slot)", NamedTextColor.GRAY)));
        }
        String id = profile.slot(index);
        if (id == null) {
            return item(Material.LIGHT_GRAY_STAINED_GLASS_PANE, 1, category.displayName + " slot",
                    NamedTextColor.GRAY, List.of(line("Right-click a " + category.displayName
                            + " perk below to equip it", NamedTextColor.DARK_GRAY)));
        }
        PerkDef def = PerkCatalogue.byId(id).orElseThrow();
        int level = profile.perkLevel(id);
        return item(categoryMaterial(category), level, def.displayName(), NamedTextColor.GREEN, List.of(
                line(def.format(level) + " - " + def.description(), NamedTextColor.GRAY),
                line("Click to unequip", NamedTextColor.DARK_GRAY)));
    }

    private ItemStack categoryItem(PerkCategory category) {
        return item(categoryMaterial(category), 1, category.displayName, NamedTextColor.GOLD, List.of(
                line("Perks of this colour; equip them in a matching slot", NamedTextColor.GRAY)));
    }

    private ItemStack perkItem(PerkDef def) {
        int level = profile.perkLevel(def.id());
        boolean equipped = profile.isEquipped(def.id());
        NamedTextColor color = equipped ? NamedTextColor.GREEN
                : level > 0 ? NamedTextColor.YELLOW : NamedTextColor.GRAY;
        List<Component> lore = new ArrayList<>();
        lore.add(line(def.description(), NamedTextColor.GRAY));
        lore.add(line("Level " + level + "/" + def.maxLevel(), NamedTextColor.WHITE));
        if (level > 0) lore.add(line("Current: " + def.format(level), NamedTextColor.GREEN));
        if (level < def.maxLevel()) {
            lore.add(line("Next: " + def.format(level + 1) + " for " + (level + 1) + " point(s)", NamedTextColor.GRAY));
        } else {
            lore.add(line("Max level", NamedTextColor.GOLD));
        }
        lore.add(line(equipped ? "Equipped" : level > 0 ? "Not equipped" : "Not owned",
                equipped ? NamedTextColor.GREEN : NamedTextColor.GRAY));
        lore.add(line("Left-click: buy / upgrade", NamedTextColor.DARK_GRAY));
        lore.add(line("Right-click: equip / unequip", NamedTextColor.DARK_GRAY));
        return item(categoryMaterial(def.category()), Math.max(1, level), def.displayName(), color, lore);
    }

    static Material categoryMaterial(PerkCategory category) {
        return switch (category) {
            case OFFENSE -> Material.CROSSBOW;
            case DEFENSE -> Material.SHIELD;
            case UTILITY -> Material.COMPASS;
            case MONETARY -> Material.EMERALD;
        };
    }

    private static ItemStack item(Material material, int amount, String name, NamedTextColor color,
                                  List<Component> lore) {
        ItemStack stack = new ItemStack(material, Math.clamp(amount, 1, 64));
        stack.editMeta(meta -> {
            meta.displayName(line(name, color));
            meta.lore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        });
        return stack;
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}