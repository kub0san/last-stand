package dev.laststand.game;

import dev.laststand.core.Ownership;
import dev.laststand.core.ShopOperation;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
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
        int price = game.shopPrice(def.id(), def.defaultPrice());
        if (game.wallet().balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");
        // inventory capacity check for personal items
        if (def.ownership() == Ownership.PERSONAL) {
            if (!hasRoom(player, def.icon(), def.amount())) return new Result(false, "Inventory full");
        }
        // charge first, then apply
        if (price > 0) game.wallet().spend(player.getUniqueId(), price);
        if (def.ownership() == Ownership.PERSONAL) {
            game.giveItem(player, def.icon(), def.amount(), def.id());
        } else {
            applyShared(def, game, player);
        }
        return new Result(true, "Purchased " + def.displayName());
    }

    /** Sell an eligible purchased item. */
    public static Result sell(Player player, ShopItemDef def, Game game) {
        if (!game.isShopEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.SELL)) return new Result(false, "Cannot sell");
        if (def.saleValue() <= 0) return new Result(false, "Not sellable");
        // find a sellable stack in inventory
        int slot = findSellableSlot(player, def);
        if (slot < 0) return new Result(false, "No eligible item to sell");
        // remove one item (or the stack)
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack == null) return new Result(false, "No item");
        int remove = Math.min(stack.getAmount(), def.amount());
        stack.setAmount(stack.getAmount() - remove);
        if (stack.getAmount() <= 0) player.getInventory().setItem(slot, null);
        game.wallet().add(player.getUniqueId(), def.saleValue());
        return new Result(true, "Sold " + def.displayName());
    }

    /** Upgrade a shared item. */
    public static Result upgrade(Player player, ShopItemDef def, Game game) {
        if (!game.isShopEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.UPGRADE)) return new Result(false, "Cannot upgrade");
        int currentLevel = game.upgradeLevel(def.upgradeTrackId());
        if (currentLevel >= def.maxUpgradeLevel()) return new Result(false, "Max level reached");
        int price = game.upgradePrice(def.upgradeTrackId(), currentLevel + 1);
        if (game.wallet().balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");
        game.wallet().spend(player.getUniqueId(), price);
        game.setUpgradeLevel(def.upgradeTrackId(), currentLevel + 1);
        applyUpgradeEffect(def, game, currentLevel + 1);
        return new Result(true, "Upgraded " + def.displayName() + " to level " + (currentLevel + 1));
    }

    private static boolean hasRoom(Player player, Material mat, int amount) {
        int free = 0;
        for (ItemStack is : player.getInventory().getContents()) {
            if (is == null || is.getType() == Material.AIR) free += mat.getMaxStackSize();
            else if (is.getType() == mat) free += (mat.getMaxStackSize() - is.getAmount());
        }
        return free >= amount;
    }

    private static int findSellableSlot(Player player, ShopItemDef def) {
        for (int i = 0; i < player.getInventory().getSize(); i++) {
            ItemStack is = player.getInventory().getItem(i);
            if (is == null || is.getType() != def.icon()) continue;
            // check PDC metadata for purchased
            if (is.getItemMeta() != null && is.getItemMeta().getPersistentDataContainer()
                    .has(new org.bukkit.NamespacedKey("laststand", "purchased"), org.bukkit.persistence.PersistentDataType.STRING)) {
                return i;
            }
        }
        return -1;
    }

    private static void applyShared(ShopItemDef def, Game game, Player player) {
        switch (def.id()) {
            case "repair" -> game.repairShop(100);
            case "ammo" -> game.restockAmmo(player);
            case "base_reinforce" -> game.purchaseBaseReinforce(player);
        }
    }

    private static void applyUpgradeEffect(ShopItemDef def, Game game, int level) {
        if (def.id().equals("base_reinforce")) {
            game.applyBaseReinforceUpgrade(level);
        }
    }
}