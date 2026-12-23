package dev.laststand.game;

import dev.laststand.core.Advancement;
import dev.laststand.core.AdvancementCatalog;
import dev.laststand.core.AdvancementTracker;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Read-only overview: one icon per catalog advancement, slot = catalog order. */
final class AdvancementMenu implements InventoryHolder {
    private final Inventory inventory;

    AdvancementMenu(AdvancementTracker.Progress progress) {
        List<Advancement> all = AdvancementCatalog.all();
        int rows = Math.max(1, (all.size() + 8) / 9);
        inventory = Bukkit.createInventory(this, rows * 9, Component.text("Advancements"));
        for (int slot = 0; slot < all.size(); slot++) {
            Advancement advancement = all.get(slot);
            boolean done = progress.unlocked(advancement.id());
            int have = Math.min(progress.counter(advancement.criterion()), advancement.goal());
            Material icon = Material.matchMaterial(advancement.icon());
            ItemStack item = new ItemStack(icon == null ? Material.PAPER : icon);
            item.editMeta(meta -> {
                meta.displayName(Component.text(advancement.title(),
                        done ? NamedTextColor.GREEN : NamedTextColor.GRAY));
                meta.lore(List.of(
                        Component.text(advancement.description(), NamedTextColor.GRAY),
                        Component.text(done ? "Unlocked" : have + "/" + advancement.goal(),
                                done ? NamedTextColor.GREEN : NamedTextColor.YELLOW)));
            });
            inventory.setItem(slot, item);
        }
    }

    @Override public Inventory getInventory() { return inventory; }
}
