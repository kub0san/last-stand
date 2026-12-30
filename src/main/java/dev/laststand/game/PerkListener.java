package dev.laststand.game;

import dev.laststand.core.PerkCategory;
import dev.laststand.core.PerkDef;
import dev.laststand.core.PerkProgression;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;

public final class PerkListener implements Listener {
    private final Game game;

    public PerkListener(Game game) {
        this.game = game;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof PerkMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != menu.getInventory()) return;
        ClickType click = e.getClick();
        boolean left = click == ClickType.LEFT;
        boolean right = click == ClickType.RIGHT;
        if (!left && !right) return;

        int slot = e.getSlot();
        if (slot == PerkMenu.CLOSE_SLOT) {
            player.closeInventory();
            return;
        }
        for (int i = 0; i < PerkProgression.SLOT_COUNT; i++) {
            if (slot == PerkMenu.equipSlot(i)) {
                // An occupied equip slot unequips on click (lore: "Click to unequip").
                // An empty slot only reacts to right-click (lore: "Right-click a ... perk below").
                if (right || menu.profile().slot(i) != null) {
                    unequipSlot(player, menu.profile(), i);
                }
                return;
            }
        }
        for (PerkCategory category : PerkCategory.values()) {
            List<PerkDef> perks = PerkCatalogue.byCategory(category);
            for (int column = 0; column < perks.size(); column++) {
                if (slot == PerkMenu.perkSlot(category, column)) {
                    perkClicked(player, menu.profile(), perks.get(column), left);
                    return;
                }
            }
        }
    }

    private void unequipSlot(Player player, PerkProfile current, int index) {
        if (current.slot(index) == null) {
            game.notice(player, "Right-click a perk below to equip it");
            return;
        }
        PerkProfile next = current.copy();
        next.unequip(index);
        commit(player, next, "Perk unequipped");
    }

    private void perkClicked(Player player, PerkProfile current, PerkDef def, boolean buy) {
        PerkProfile next = current.copy();
        if (buy) {
            if (next.upgrade(def.id())) {
                commit(player, next, def.displayName() + " is now level " + next.perkLevel(def.id()));
                return;
            }
            if (current.perkLevel(def.id()) >= def.maxLevel()) {
                game.notice(player, def.displayName() + " is already at max level");
            } else {
                game.notice(player, "Need " + PerkProgression.pointsCost(current.perkLevel(def.id()) + 1)
                        + " perk point(s) for " + def.displayName());
            }
            return;
        }
        int equippedAt = next.slotOf(def.id());
        if (equippedAt >= 0) {
            next.unequip(equippedAt);
            commit(player, next, def.displayName() + " unequipped");
            return;
        }
        if (current.perkLevel(def.id()) < 1) {
            game.notice(player, "Buy " + def.displayName() + " first (left-click)");
            return;
        }
        int free = next.freeSlotFor(def.category());
        if (free < 0) {
            game.notice(player, slotFailure(current, def.category()));
            return;
        }
        next.equip(free, def.id());
        commit(player, next, def.displayName() + " equipped");
    }

    private static String slotFailure(PerkProfile profile, PerkCategory category) {
        for (int i = 0; i < PerkProgression.SLOT_COUNT; i++) {
            if (PerkProgression.slotCategory(i) != category || profile.isSlotUnlocked(i)) continue;
            return "Next " + category.displayName + " slot unlocks at level " + PerkProgression.slotUnlockLevel(i);
        }
        return "All " + category.displayName + " slots are full; unequip one first";
    }

    private void commit(Player player, PerkProfile next, String message) {
        if (!game.savePerkProfile(player, next)) {
            game.notice(player, "Could not save your perks; try again");
            return;
        }
        game.notice(player, message);
        game.openPerkMenu(player, next);
    }
}