package dev.laststand.game;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.core.Criterion;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.core.Ownership;
import dev.laststand.core.Rounds;
import dev.laststand.weapon.Arsenal;
import dev.laststand.weapon.Gun;
import dev.laststand.zombie.ZombieSpawner;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * The admin/debug match operations behind {@code /laststand debug} (and the shared
 * {@code /laststand match modifier} command): deterministic item/night/shop/reset hooks and
 * modifier forcing/rolling (issue #150).
 *
 * <p>These used to live in {@code Game}. The day/night/results transitions stay in
 * {@code Game} and are reached through the narrow {@link NightFlow} bridge, so this class owns
 * only the debug orchestration. Main thread only.</p>
 */
public final class DebugMatchOps {

    /**
     * The match-flow transitions a debug hook may trigger. Implemented inside {@code Game} by a
     * small bridge so the lifecycle methods themselves can stay private.
     */
    interface NightFlow {
        void beginNight();
        void beginDay();
        void finishMatch();
        void haltMatch();
        void updateHud();
    }

    private final Plugin plugin;
    private final Match match;
    private final ZombieSpawner zombies;
    private final Arena arena;
    private final Advancements advancements;
    private final Map<UUID, Participant> players;
    private final Random random;
    private final ShopService shop;
    private final NightModifiers modifiers;
    private final Supplier<WeaponSet> weapons;
    private final Supplier<Arsenal> arsenal;
    private final Supplier<AmmoBox> ammoBox;
    private final NightFlow flow;

    DebugMatchOps(Plugin plugin, Match match, ZombieSpawner zombies, Arena arena,
                  Advancements advancements, Map<UUID, Participant> players, Random random,
                  ShopService shop, NightModifiers modifiers,
                  Supplier<WeaponSet> weapons, Supplier<Arsenal> arsenal,
                  Supplier<AmmoBox> ammoBox, NightFlow flow) {
        this.plugin = plugin;
        this.match = match;
        this.zombies = zombies;
        this.arena = arena;
        this.advancements = advancements;
        this.players = players;
        this.random = random;
        this.shop = shop;
        this.modifiers = modifiers;
        this.weapons = weapons;
        this.arsenal = arsenal;
        this.ammoBox = ammoBox;
        this.flow = flow;
    }

    /** For testing: choose the coming night's modifier by day. */
    public String forceModifier(Modifier forced) {
        if (match.phase() != Match.Phase.DAY) return "Only during the day";
        if (!modifiers.enabled()) return "Modifiers are disabled";
        modifiers.set(forced);
        modifiers.warn();
        return "Tonight: " + forced.name();
    }

    /** Debug/test hook: rolls tonight's modifier using the live config and current night. */
    public String rollModifier() {
        if (match.phase() != Match.Phase.DAY) return "Only during the day";
        if (!modifiers.enabled()) return "Modifiers are disabled";
        Modifier rolled = modifiers.rollForDebug(match.night(), random);
        modifiers.warn();
        return "Tonight: " + rolled.name();
    }

    /** Debug/test hook: gives a weapon with an optional clamped ammo setting for both pools. */
    public String giveItem(Player player, String weaponId, Integer ammo) {
        WeaponSet w = weapons.get();
        Gun gun = w == null ? null : switch (weaponId) {
            case "m9" -> w.m9();
            case "m1911" -> w.m1911();
            case "skorpion" -> w.skorpion();
            case "grenade_launcher" -> w.grenade();
            case "m203" -> w.m203();
            case "flamethrower" -> w.flame();
            default -> null;
        };
        if (gun == null) return "Unknown weapon: " + weaponId;
        if (!gun.enabled()) return gun.label() + " is disabled";
        ItemStack item = gun.item();
        if (ammo != null) {
            int value = Math.max(0, ammo);
            int magazine = Math.min(value, gun.spec().magazine());
            int reserve = Math.min(value, gun.spec().reserve());
            arsenal.get().write(gun, item, new Rounds(magazine, reserve));
        }
        var leftover = player.getInventory().addItem(item);
        leftover.values().forEach(stack -> player.getWorld().dropItem(player.getLocation(), stack));
        Rounds rounds = arsenal.get().rounds(item);
        return "Gave " + gun.label() + " (" + rounds.magazine() + " | " + rounds.reserve() + ")";
    }

    /**
     * Debug/test hook: forces a specific night, or with null toggles the current phase
     * (DAY starts that night immediately; NIGHT ends and resolves it like a normal sunrise).
     */
    public String night(Integer requested) {
        if (!match.running()) return "No running match";
        if (requested == null) {
            if (match.phase() == Match.Phase.DAY) {
                match.forceNight(match.night());
                flow.beginNight();
                flow.updateHud();
                return "Night " + match.night() + " started";
            }
            Match.Event evt = match.endNight();
            if (evt == Match.Event.WON) {
                advancements.recordAll(players.values().stream()
                        .filter(p -> p.state != Participant.State.OUT).map(p -> p.player).toList(),
                        Criterion.NIGHTS_SURVIVED, 1);
                advancements.recordAll(players.values().stream()
                        .filter(p -> p.state == Participant.State.STANDING).map(p -> p.player).toList(),
                        Criterion.WINS, 1);
                flow.finishMatch();
                return "Match won";
            }
            if (evt == Match.Event.DAY_STARTED) {
                flow.beginDay();
                flow.updateHud();
                return "Day " + match.night() + " started";
            }
            return "Nothing to change";
        }
        if (requested < 1 || requested > match.nights()) {
            return "Night must be between 1 and " + match.nights();
        }
        if (match.phase() == Match.Phase.NIGHT) {
            zombies.clear();
            zombies.sunburn(false);
        }
        if (!match.forceNight(requested)) return "No running match";
        flow.beginNight();
        flow.updateHud();
        return "Night " + requested + " started";
    }

    /**
     * Debug/test hook: simulates a shop purchase without a player present. Shared items apply
     * their effect; personal items are validated and priced but no inventory is changed.
     */
    public String shop(String itemId) {
        var opt = ShopCatalogue.byId(itemId);
        if (opt.isEmpty()) return "Unknown shop item: " + itemId;
        ShopItemDef def = opt.get();
        if (match.phase() != Match.Phase.DAY) return "The shop is only open by day";
        if (!shop.isAvailable(def)) return def.displayName() + " is unavailable";
        int price = Math.max(0, shop.price(def.id(), def.defaultPrice()));
        if (def.ownership() == Ownership.PERSONAL) {
            shop.createItem(def);
            return "Simulated purchase: " + def.displayName() + " ($" + price + ") ok (personal; no inventory changed)";
        }
        switch (def.id()) {
            case "repair" -> {
                if (match.shop() >= match.shopMax()) return "Shop already at full health";
                shop.repairShop(100);
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") applied";
            }
            case "base_reinforce" -> {
                if (shop.upgradeLevel("base_reinforce") >= 1) return "Already reinforced";
                shop.setUpgradeLevel("base_reinforce", 1);
                shop.applyBaseReinforce();
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") applied";
            }
            case "ammo" -> {
                AmmoBox box = ammoBox.get();
                if (box == null) return "Ammo box is unavailable";
                if (box.supply().used() == 0) return "The ammo box is already full";
                var cfg = plugin.getConfig();
                int minLot = cfg.getInt("ammo.box.min-lot", 500);
                // Debug restock is free, but uses the same lot cap as the paid shop (#205).
                int restocked = box.restock(
                        box.supply().purchasable(minLot, Integer.MAX_VALUE, units -> units));
                return "Simulated purchase: restocked " + restocked + " ammo units";
            }
            default -> {
                return "Simulated purchase: " + def.displayName() + " ($" + price + ") ok";
            }
        }
    }

    /** Debug/test hook: stops the match and clears zombies, placed blocks and utilities. */
    public String reset() {
        flow.haltMatch();
        zombies.clear();
        arena.removePlaced();
        return "Debug reset complete";
    }
}
