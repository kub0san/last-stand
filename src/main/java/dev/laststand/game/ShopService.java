package dev.laststand.game;

import dev.laststand.core.Ownership;
import dev.laststand.core.Match;
import dev.laststand.core.ShopOperation;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.Optional;

/** Handles all shop transactions. Game delegates to this. */
public final class ShopService {

    private ShopService() {}

    public record Result(boolean success, String message) {}

    /** Purchase an item. Returns result; does not throw. */
    public static Result purchase(Player player, ShopItemDef def, Game game) {
        if (!game.isShopEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.PURCHASE)) return new Result(false, "Cannot purchase");
        if (!game.isShopItemAvailable(def)) return new Result(false, "Item unavailable");

        // Ammo is a variable-priced service (per-unit cost + perk discount), not a fixed-price item.
        // It must skip the generic shop.prices.ammo flat fee to avoid double charging, and its
        // boolean result drives success/failure feedback (#129).
        if ("ammo".equals(def.id())) {
            boolean restocked = game.restockAmmo(player);
            return new Result(restocked, restocked
                    ? "Purchased " + def.displayName()
                    : "Could not restock ammo");
        }

        int price = game.shopPrice(def.id(), def.defaultPrice());
        if (price < 0) price = 0;
        if (game.wallet().balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");

        // Build exact item first
        ItemStack item = game.createShopItem(def);

        // Inventory capacity check for personal items
        if (def.ownership() == Ownership.PERSONAL) {
            if (!hasRoom(player, item)) return new Result(false, "Inventory full");
        }

        // Shared operations: validate before charging
        if (def.ownership() == Ownership.SHARED) {
            switch (def.id()) {
                case "repair" -> {
                    // Read-only check: the actual repair is applied once in applyShared after payment.
                    if (game.match().phase() != Match.Phase.DAY
                            || game.match().shop() >= game.match().shopMax()) {
                        return new Result(false, "Shop already at full health");
                    }
                }
                case "base_reinforce" -> {
                    if (game.upgradeLevel("base_reinforce") >= 1) {
                        return new Result(false, "Already reinforced");
                    }
                }
            }
        }

        // Charge
        if (price > 0) game.wallet().spend(player.getUniqueId(), price);

        // Apply
        if (def.ownership() == Ownership.PERSONAL) {
            boolean ok = game.giveItem(player, item);
            if (!ok) {
                // refund on failure
                if (price > 0) game.wallet().add(player.getUniqueId(), price);
                return new Result(false, "Inventory full");
            }
        } else {
            applyShared(def, game, player);
        }
        return new Result(true, "Purchased " + def.displayName());
    }

    /** Sell an eligible purchased item. Requires a complete eligible bundle. */
    public static Result sell(Player player, ShopItemDef def, Game game) {
        if (!game.isShopEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.SELL)) return new Result(false, "Cannot sell");
        if (def.saleValue() <= 0) return new Result(false, "Not sellable");
        int slot = findSellableSlot(player, def);
        if (slot < 0) return new Result(false, "No eligible item to sell");
        org.bukkit.inventory.ItemStack stack = player.getInventory().getItem(slot);
        if (stack == null) return new Result(false, "No item");
        if (stack.getAmount() < def.amount()) return new Result(false, "Need a full stack of " + def.amount());
        stack.setAmount(stack.getAmount() - def.amount());
        if (stack.getAmount() <= 0) player.getInventory().setItem(slot, null);
        game.wallet().add(player.getUniqueId(), def.saleValue());
        return new Result(true, "Sold " + def.displayName());
    }

    /** Upgrade a shared item. */
    public static Result upgrade(Player player, ShopItemDef def, Game game) {
        if (!game.isShopEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.UPGRADE)) return new Result(false, "Cannot upgrade");
        String track = def.upgradeTrackId();
        int currentLevel = game.upgradeLevel(track);
        if (currentLevel >= def.maxUpgradeLevel()) return new Result(false, "Max level reached");
        int nextLevel = currentLevel + 1;
        int price = game.upgradePrice(track, nextLevel);
        if (game.wallet().balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");
        game.wallet().spend(player.getUniqueId(), price);
        game.setUpgradeLevel(track, nextLevel);
        game.applyBaseReinforceUpgrade(nextLevel);
        return new Result(true, "Upgraded " + def.displayName() + " to level " + nextLevel);
    }

    private static boolean hasRoom(Player player, ItemStack item) {
        int needed = item.getAmount();
        int free = 0;
        for (org.bukkit.inventory.ItemStack is : player.getInventory().getContents()) {
            if (is == null || is.getType() == org.bukkit.Material.AIR) {
                free += item.getMaxStackSize();
            } else if (is.isSimilar(item)) {
                free += item.getMaxStackSize() - is.getAmount();
            }
        }
        return free >= needed;
    }

    private static int findSellableSlot(Player player, ShopItemDef def) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            org.bukkit.inventory.ItemStack is = player.getInventory().getItem(i);
            if (is == null || is.getType() != def.icon()) continue;
            if (is.getItemMeta() != null) {
                String purchased = is.getItemMeta().getPersistentDataContainer()
                        .get(new org.bukkit.NamespacedKey("laststand", "purchased"),
                             org.bukkit.persistence.PersistentDataType.STRING);
                if (purchased != null && purchased.equals(def.id())) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static void applyShared(ShopItemDef def, Game game, Player player) {
        switch (def.id()) {
            case "repair" -> game.repairShop(100);
            case "base_reinforce" -> {
                // First purchase activates level 1
                if (game.upgradeLevel("base_reinforce") == 0) {
                    game.setUpgradeLevel("base_reinforce", 1);
                    game.applyBaseReinforceUpgrade(1);
                }
            }
        }
    }
}