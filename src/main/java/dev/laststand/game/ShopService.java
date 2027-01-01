package dev.laststand.game;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.BuildPieces;
import dev.laststand.core.BandageRules;
import dev.laststand.core.Match;
import dev.laststand.core.Ownership;
import dev.laststand.core.PerkRules;
import dev.laststand.core.ShopCategory;
import dev.laststand.core.ShopOperation;
import dev.laststand.core.ShopScreen;
import dev.laststand.core.UtilityType;
import dev.laststand.core.Wallet;
import dev.laststand.utility.UtilityService;
import dev.laststand.weapon.Gun;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

/**
 * Owns the whole shop: eligibility/range, config pricing, the item factory, the upgrade-level
 * table, ammo restock math and every purchase/sell/upgrade transaction (issue #150).
 *
 * <p>Extracted from {@code Game}, which now only constructs and wires this service. Late-bound
 * runtime collaborators (weapons, ammo box, utilities, build tool) arrive through suppliers
 * because they are registered after the match services are constructed. Main thread only.</p>
 */
public final class ShopService {

    private static final NamespacedKey PURCHASED_KEY = new NamespacedKey("laststand", "purchased");

    /** Outcome of a transaction; the listener plays feedback and re-renders from the message. */
    public record Result(boolean success, String message) {}

    private final Plugin plugin;
    private final Match match;
    private final dev.laststand.arena.Arena arena;
    private final Hud hud;
    private final Wallet wallet;
    private final Map<UUID, Participant> players;
    private final BooleanSupplier packAvailable;
    private final Supplier<AmmoBox> ammoBox;
    private final Supplier<UtilityService> utilities;
    private final Supplier<BuildPieces> buildPieces;
    private final Supplier<WeaponSet> weapons;

    /** Shared upgrade levels per track (e.g. base_reinforce), reset when a match starts. */
    private final Map<String, Integer> upgradeLevels = new HashMap<>();

    ShopService(Plugin plugin, Match match, dev.laststand.arena.Arena arena, Hud hud, Wallet wallet,
                Map<UUID, Participant> players, BooleanSupplier packAvailable,
                Supplier<AmmoBox> ammoBox, Supplier<UtilityService> utilities,
                Supplier<BuildPieces> buildPieces, Supplier<WeaponSet> weapons) {
        this.plugin = plugin;
        this.match = match;
        this.arena = arena;
        this.hud = hud;
        this.wallet = wallet;
        this.players = players;
        this.packAvailable = packAvailable;
        this.ammoBox = ammoBox;
        this.utilities = utilities;
        this.buildPieces = buildPieces;
        this.weapons = weapons;
    }

    // ---- eligibility / range ----

    /** @return why this player cannot shop now, or null when they can. */
    String refusal(Player player) {
        Participant p = players.get(player.getUniqueId());
        if (p == null || p.state != Participant.State.STANDING) return "You can't shop right now";
        if (match.phase() != Match.Phase.DAY) return "The shop is only open by day";
        int range = plugin.getConfig().getInt("shop.range", 12);
        if (!player.getWorld().equals(arena.world())
                || player.getLocation().distanceSquared(arena.core()) > (double) range * range) {
            return "Get closer to the shop";
        }
        return null;
    }

    boolean isEligible(Player player) { return refusal(player) == null; }

    boolean inRange(Player player) {
        Participant p = players.get(player.getUniqueId());
        if (p == null) return false;
        int range = plugin.getConfig().getInt("shop.range", 12);
        return player.getWorld().equals(arena.world())
                && player.getLocation().distanceSquared(arena.core()) <= (double) range * range;
    }

    // ---- menus ----

    /** Opens the category screen for a player who pressed F near the core. */
    void openMain(Player player) {
        String refusal = refusal(player);
        if (refusal != null) {
            hud.notice(player, Notices.Priority.HIGH, Component.text(refusal));
            return;
        }
        player.openInventory(new ShopMenu(wallet.balance(player.getUniqueId()), ShopScreen.CATEGORIES,
                null, null, ShopCatalogue.all(), this::price, packAvailable.getAsBoolean()).getInventory());
    }

    /** Opens a specific shop screen for a player who has already passed eligibility. */
    void open(Player player, ShopScreen screen, ShopCategory category, ShopItemDef item,
              List<ShopItemDef> items) {
        player.openInventory(new ShopMenu(wallet.balance(player.getUniqueId()), screen, category, item,
                items, this::price, packAvailable.getAsBoolean()).getInventory());
    }

    /** Closes the shop menu if the player is currently viewing one. */
    static void closeIfOpen(Player player) {
        if (player.getOpenInventory().getTopInventory().getHolder() instanceof ShopMenu) {
            player.closeInventory();
        }
    }

    void notice(Player player, String message) {
        hud.notice(player, Notices.Priority.HIGH, Component.text(message));
    }

    // ---- pricing ----

    int price(String id, int defaultPrice) {
        return plugin.getConfig().getInt("shop.prices." + id, defaultPrice);
    }

    int upgradePrice(String trackId, int level) {
        return ShopPricing.upgradePrice(plugin.getConfig(), trackId, level);
    }

    private int ammoPrice() {
        return Math.max(0, plugin.getConfig().getInt("ammo.box.price-per-unit", 1));
    }

    private int ammoCost(UUID id, int units) {
        Participant p = players.get(id);
        double discount = p == null ? 0 : p.perk("econ_quartermaster");
        return PerkRules.ammoRestockCost((long) units * ammoPrice(), discount);
    }

    private int purchasableAmmoUnits(UUID id, int cash) {
        int minLot = plugin.getConfig().getInt("ammo.box.min-lot", 500);
        // Single source of truth for the lot rule, with the player's perk-discounted cost (#205).
        return ammoBox.get().supply().purchasable(minLot, cash, units -> ammoCost(id, units));
    }

    // ---- availability / item factory ----

    /** Returns true when the requested shop item can actually be delivered. */
    boolean isAvailable(ShopItemDef def) {
        var utility = UtilityType.byId(def.id());
        if (utility.isPresent()) {
            UtilityService service = utilities.get();
            return service == null || service.enabled(utility.get());
        }
        WeaponSet w = weapons.get();
        BuildPieces pieces = buildPieces.get();
        return availableById(def.id(),
                isEnabled(w == null ? null : w.m1911()),
                isEnabled(w == null ? null : w.skorpion()),
                isEnabled(w == null ? null : w.grenade()),
                isEnabled(w == null ? null : w.m203()),
                isEnabled(w == null ? null : w.flame()),
                pieces != null && pieces.enabled());
    }

    private static boolean isEnabled(Gun gun) {
        return gun != null && gun.enabled();
    }

    /** Package-private testable mapping from item ID to weapon/tool enabled state. */
    static boolean availableById(String id, boolean m1911Enabled, boolean skorpionEnabled,
                                 boolean grenadeEnabled, boolean m203Enabled,
                                 boolean flameEnabled, boolean buildPiecesEnabled) {
        return switch (id) {
            case "m1911" -> m1911Enabled;
            case "skorpion" -> skorpionEnabled;
            case "grenade_launcher" -> grenadeEnabled;
            case "m203" -> m203Enabled;
            case "flamethrower" -> flameEnabled;
            case "build_tool" -> buildPiecesEnabled;
            default -> true;
        };
    }

    ItemStack createItem(ShopItemDef def) {
        var utility = UtilityType.byId(def.id());
        UtilityService utilityService = utilities.get();
        if (utility.isPresent() && utilityService != null) {
            return utilityService.item(utility.get(), def.icon(), def.description(),
                    price(def.id(), def.defaultPrice()));
        }
        WeaponSet w = weapons.get();
        if (def.id().equals("m1911") && w != null && w.m1911() != null && w.m1911().enabled())
            return w.m1911().item().clone();
        if (def.id().equals("skorpion") && w != null && w.skorpion() != null && w.skorpion().enabled())
            return w.skorpion().item().clone();
        if (def.id().equals("grenade_launcher") && w != null && w.grenade() != null && w.grenade().enabled())
            return w.grenade().item().clone();
        if (def.id().equals("m203") && w != null && w.m203() != null && w.m203().enabled())
            return w.m203().item().clone();
        if (def.id().equals("flamethrower") && w != null && w.flame() != null && w.flame().enabled())
            return w.flame().item().clone();
        BuildPieces pieces = buildPieces.get();
        if (def.id().equals("build_tool") && pieces != null && pieces.enabled())
            return pieces.tool().clone();
        ItemStack stack = new ItemStack(def.icon(), def.amount());
        if (BandageRules.ITEM_ID.equals(def.id())) {
            if (packAvailable.getAsBoolean()) {
                stack.setData(io.papermc.paper.datacomponent.DataComponentTypes.ITEM_MODEL,
                        BandageHandler.ITEM_MODEL);
            }
            stack.editMeta(meta -> {
                meta.displayName(Component.text("Bandage", net.kyori.adventure.text.format.NamedTextColor.WHITE));
                meta.lore(List.of(
                        Component.text("Right-click to heal 10% max HP (1.5s)",
                                net.kyori.adventure.text.format.NamedTextColor.GRAY),
                        Component.text("Right-click a teammate to heal them",
                                net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY)));
            });
        }
        if (stack.getItemMeta() != null) {
            var meta = stack.getItemMeta();
            meta.getPersistentDataContainer().set(PURCHASED_KEY, PersistentDataType.STRING, def.id());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    boolean giveItem(Player player, ItemStack item) {
        var leftovers = player.getInventory().addItem(item);
        return leftovers.isEmpty();
    }

    // ---- ammo restock ----

    /**
     * Variable-priced ammo restock. Ammo is priced solely through {@code ammo.box.price-per-unit}
     * (plus the Quartermaster discount); the generic fixed {@code shop.prices.ammo} fee is not
     * charged for this service.
     *
     * @return true only when units were actually restocked and charged; false on full box,
     *         insufficient funds, or a zero restock (the caller reports failure, not success).
     */
    boolean restockAmmo(Player player) {
        UUID id = player.getUniqueId();
        AmmoBox box = ammoBox.get();
        if (box.supply().used() == 0) {
            hud.notice(player, Notices.Priority.HIGH, Component.text("The ammo box is already full"));
            return false;
        }
        int units = purchasableAmmoUnits(id, wallet.balance(id));
        if (units == 0) {
            hud.notice(player, Notices.Priority.HIGH, Component.text("Not enough money"));
            return false;
        }

        int cost = ammoCost(id, units);
        wallet.spend(id, cost);
        if (box.restock(units) == 0) {
            wallet.add(id, cost);
            hud.notice(player, Notices.Priority.HIGH, Component.text("The ammo box is already full"));
            return false;
        }
        return true;
    }

    // ---- base repair / reinforcement ----

    boolean repairShop(int amount) { return match.repairShop(amount); }

    int upgradeLevel(String trackId) {
        return upgradeLevels.getOrDefault(trackId, 0);
    }

    void setUpgradeLevel(String trackId, int level) {
        upgradeLevels.put(trackId, level);
    }

    void resetUpgrades() {
        upgradeLevels.clear();
    }

    void applyBaseReinforce() {
        // Each reinforcement level adds +50 max HP and repairs the shop to its new max.
        // The level parameter was removed: it was unused and misleading (#198).
        int newMax = match.shopMax() + 50;
        match.setShopMax(newMax);
        match.repairShop(newMax); // heal to new max
    }

    // ---- transactions ----

    /** Purchase an item. Returns result; does not throw. */
    Result purchase(Player player, ShopItemDef def) {
        if (!isEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.PURCHASE)) return new Result(false, "Cannot purchase");
        if (!isAvailable(def)) return new Result(false, "Item unavailable");

        // Ammo is a variable-priced service (per-unit cost + perk discount), not a fixed-price item.
        // It must skip the generic shop.prices.ammo flat fee to avoid double charging, and its
        // boolean result drives success/failure feedback (#129).
        if ("ammo".equals(def.id())) {
            boolean restocked = restockAmmo(player);
            return new Result(restocked, restocked
                    ? "Purchased " + def.displayName()
                    : "Could not restock ammo");
        }

        int price = price(def.id(), def.defaultPrice());
        if (price < 0) price = 0;
        if (wallet.balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");

        // Build exact item first
        ItemStack item = createItem(def);

        // Inventory capacity check for personal items
        if (def.ownership() == Ownership.PERSONAL && !hasRoom(player, item)) {
            return new Result(false, "Inventory full");
        }

        // Shared operations: validate before charging
        if (def.ownership() == Ownership.SHARED) {
            switch (def.id()) {
                case "repair" -> {
                    // Read-only check: the actual repair is applied once in applyShared after payment.
                    if (match.phase() != Match.Phase.DAY || match.shop() >= match.shopMax()) {
                        return new Result(false, "Shop already at full health");
                    }
                }
                case "base_reinforce" -> {
                    if (upgradeLevel("base_reinforce") >= 1) {
                        return new Result(false, "Already reinforced");
                    }
                }
                default -> { }
            }
        }

        // Charge
        if (price > 0) wallet.spend(player.getUniqueId(), price);

        // Apply
        if (def.ownership() == Ownership.PERSONAL) {
            boolean ok = giveItem(player, item);
            if (!ok) {
                // refund on failure
                if (price > 0) wallet.add(player.getUniqueId(), price);
                return new Result(false, "Inventory full");
            }
        } else {
            applyShared(def);
        }
        return new Result(true, "Purchased " + def.displayName());
    }

    /** Sell an eligible purchased item. Requires a complete eligible bundle. */
    Result sell(Player player, ShopItemDef def) {
        if (!isEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.SELL)) return new Result(false, "Cannot sell");
        if (def.saleValue() <= 0) return new Result(false, "Not sellable");
        int slot = findSellableSlot(player, def);
        if (slot < 0) return new Result(false, "No eligible item to sell");
        ItemStack stack = player.getInventory().getItem(slot);
        if (stack == null) return new Result(false, "No item");
        if (stack.getAmount() < def.amount()) return new Result(false, "Need a full stack of " + def.amount());
        stack.setAmount(stack.getAmount() - def.amount());
        if (stack.getAmount() <= 0) player.getInventory().setItem(slot, null);
        wallet.add(player.getUniqueId(), def.saleValue());
        return new Result(true, "Sold " + def.displayName());
    }

    /** Upgrade a shared item. */
    Result upgrade(Player player, ShopItemDef def) {
        if (!isEligible(player)) return new Result(false, "Not eligible");
        if (!def.supports(ShopOperation.UPGRADE)) return new Result(false, "Cannot upgrade");
        String track = def.upgradeTrackId();
        int currentLevel = upgradeLevel(track);
        if (currentLevel >= def.maxUpgradeLevel()) return new Result(false, "Max level reached");
        int nextLevel = currentLevel + 1;
        int price = upgradePrice(track, nextLevel);
        if (wallet.balance(player.getUniqueId()) < price) return new Result(false, "Not enough cash");
        wallet.spend(player.getUniqueId(), price);
        setUpgradeLevel(track, nextLevel);
        applyBaseReinforce();
        return new Result(true, "Upgraded " + def.displayName() + " to level " + nextLevel);
    }

    private void applyShared(ShopItemDef def) {
        switch (def.id()) {
            case "repair" -> repairShop(100);
            case "base_reinforce" -> {
                // First purchase activates level 1
                if (upgradeLevel("base_reinforce") == 0) {
                    setUpgradeLevel("base_reinforce", 1);
                    applyBaseReinforce();
                }
            }
            default -> { }
        }
    }

    private static boolean hasRoom(Player player, ItemStack item) {
        int needed = item.getAmount();
        int free = 0;
        for (ItemStack is : player.getInventory().getContents()) {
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
            ItemStack is = player.getInventory().getItem(i);
            if (is == null || is.getType() != def.icon()) continue;
            if (is.getItemMeta() != null) {
                String purchased = is.getItemMeta().getPersistentDataContainer()
                        .get(PURCHASED_KEY, PersistentDataType.STRING);
                if (purchased != null && purchased.equals(def.id())) {
                    return i;
                }
            }
        }
        return -1;
    }
}
