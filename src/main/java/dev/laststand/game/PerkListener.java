package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class PerkListener implements Listener {
    private final Game game;

    public PerkListener(Game game) { this.game = game; }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof PerkMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != menu.getInventory()) return;
        if (e.getClick() != ClickType.LEFT) return;

        int slot = e.getSlot();

        // Close button: discard uncommitted changes
        if (slot == PerkMenu.closeSlot()) {
            player.closeInventory();
            return;
        }

        // Confirm button: only when complete; save and report persistence
        if (slot == PerkMenu.confirmSlot()) {
            if (!menu.confirmEnabled()) return;
            if (game.savePerkProfile(player, menu.profile())) {
                player.closeInventory();
                game.notice(player, "Perk loadout saved to your profile");
            } else {
                game.notice(player, "Could not save your perk profile; your menu is still open");
            }
            return;
        }

        // Perk clicks use the canonical slot mapping (matching PerkMenu.render).
        PerkCategory cat = categoryForSlot(slot);
        if (cat == null) return;

        int perkIndex = perkIndexInSlot(slot, cat);
        java.util.List<PerkDef> perks = PerkCatalogue.byCategory(cat);
        if (perkIndex < 0 || perkIndex >= perks.size()) return;

        PerkDef def = perks.get(perkIndex);
        PerkProfile current = menu.profile();
        String currentlySelected = current.selection(cat);

        // Toggle: clicking the same perk deselects it
        if (def.id().equals(currentlySelected)) {
            current.select(cat, null);
        } else {
            current.select(cat, def.id());
        }

        // Reopen with updated profile
        game.openPerkMenu(player, current);
    }

    /** Returns the category for a label or perk slot, or null for controls. */
    private static PerkCategory categoryForSlot(int slot) {
        for (PerkCategory cat : PerkCategory.values()) {
            if (slot >= PerkMenu.labelSlot(cat) && slot <= PerkMenu.labelSlot(cat) + 3) return cat;
        }
        return null;
    }

    /** Returns the index within the category's three perk slots, or -1. */
    private static int perkIndexInSlot(int slot, PerkCategory cat) {
        int first = PerkMenu.firstPerkSlot(cat);
        if (slot < first || slot >= first + 3) return -1;
        return slot - first;
    }
}