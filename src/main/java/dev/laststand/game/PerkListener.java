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

        // Close button
        if (slot == 26) {
            player.closeInventory();
            return;
        }

        // Confirm button
        if (slot == 18) {
            if (!menu.confirmEnabled()) return;
            game.savePerkProfile(player, menu.profile());
            player.closeInventory();
            game.notice(player, "Perk loadout saved to your profile");
            return;
        }

        // Perk clicks: slots 1-2 (Offense), 4-5 (Defense), 7-8 (Economy)
        // Slot 0, 3, 6 are category labels
        PerkCategory cat = categoryForSlot(slot);
        if (cat == null) return;

        int perkIndex = perkIndexInRow(slot);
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

    private static PerkCategory categoryForSlot(int slot) {
        if (slot >= 1 && slot <= 2) return PerkCategory.OFFENSE;
        if (slot >= 4 && slot <= 5) return PerkCategory.DEFENSE;
        if (slot >= 7 && slot <= 8) return PerkCategory.ECONOMY;
        return null;
    }

    private static int perkIndexInRow(int slot) {
        return switch (slot) {
            case 1 -> 0;
            case 2 -> 1;
            case 4 -> 0;
            case 5 -> 1;
            case 7 -> 0;
            case 8 -> 1;
            default -> -1;
        };
    }
}