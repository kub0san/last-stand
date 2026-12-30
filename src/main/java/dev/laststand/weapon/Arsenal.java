package dev.laststand.weapon;

import dev.laststand.core.AmmoSpec;
import dev.laststand.core.PerkRules;
import dev.laststand.core.Rounds;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

/**
 * The one place that knows where ammo lives (item PDC) and how reloading works. Every gun registers
 * here. Main thread only.
 */
public final class Arsenal {
    private final Plugin plugin;
    private final Predicate<Player> canUse;
    private final ToDoubleFunction<Player> quickdraw;
    private final BiConsumer<Player, Component> notice;
    private final NamespacedKey weaponKey, magazineKey, reserveKey;
    private final Map<String, Gun> guns = new LinkedHashMap<>();
    private final Map<UUID, BukkitTask> reloads = new HashMap<>();

    public Arsenal(Plugin plugin, Predicate<Player> canUse, BiConsumer<Player, Component> notice,
                   ToDoubleFunction<Player> quickdraw) {
        this.plugin = plugin;
        this.canUse = canUse;
        this.quickdraw = quickdraw;
        this.notice = notice;
        this.weaponKey = new NamespacedKey(plugin, "weapon");
        this.magazineKey = new NamespacedKey(plugin, "ammo_magazine");
        this.reserveKey = new NamespacedKey(plugin, "ammo_reserve");
    }

    public void register(Gun gun) {
        if (guns.put(gun.id(), gun) != null) throw new IllegalStateException("Duplicate gun " + gun.id());
    }

    /** The gun this item is, or null. */
    public Gun gun(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String id = item.getItemMeta().getPersistentDataContainer().get(weaponKey, PersistentDataType.STRING);
        return id == null ? null : guns.get(id);
    }

    public Rounds rounds(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return new Rounds(0, 0);
        var data = item.getItemMeta().getPersistentDataContainer();
        return new Rounds(data.getOrDefault(magazineKey, PersistentDataType.INTEGER, 0),
                data.getOrDefault(reserveKey, PersistentDataType.INTEGER, 0));
    }

    /** Stores the ammo on the item and refreshes its look. The caller puts the item back in the slot. */
    public void write(Gun gun, ItemStack item, Rounds rounds) {
        ItemMeta meta = item.getItemMeta();
        var data = meta.getPersistentDataContainer();
        data.set(weaponKey, PersistentDataType.STRING, gun.id());
        data.set(magazineKey, PersistentDataType.INTEGER, rounds.magazine());
        data.set(reserveKey, PersistentDataType.INTEGER, rounds.reserve());
        gun.decorate(meta, rounds);
        item.setItemMeta(meta);
    }

    public boolean reloading(UUID id) { return reloads.containsKey(id); }

    /** Starts reloading the gun in the main hand. Switching slot or going down cancels it.
     * @return true when a reload task was started, false when it could not be (already
     * reloading, unusable, full magazine, or no reserve). */
    public boolean reload(Player player) {
        UUID id = player.getUniqueId();
        if (reloads.containsKey(id) || !canUse.test(player)) return false;
        int slot = player.getInventory().getHeldItemSlot();
        ItemStack held = player.getInventory().getItem(slot);
        Gun gun = gun(held);
        if (gun == null || !rounds(held).canReload(gun.spec())) return false;
        AmmoSpec spec = gun.spec();
        int ticks = PerkRules.reducedTicks(spec.reloadTicks(), quickdraw.applyAsDouble(player));
        gun.reloadSound(player);
        int[] elapsed = {0};
        reloads.put(id, Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ItemStack now = player.getInventory().getItem(slot);
            if (!player.isOnline() || !canUse.test(player)
                    || player.getInventory().getHeldItemSlot() != slot || gun(now) != gun) {
                cancel(id);
                if (player.isOnline()) {
                    notice.accept(player, WeaponItems.line("Reload cancelled", WeaponItems.MUTED));
                }
                return;
            }
            elapsed[0] += 2;
            if (elapsed[0] < ticks) {
                notice.accept(player, WeaponItems.line("Reloading"
                        + WeaponItems.meter(elapsed[0] * 10 / ticks, 10), WeaponItems.MUTED));
                return;
            }
            Rounds after = rounds(now).reloaded(spec);
            write(gun, now, after);
            player.getInventory().setItem(slot, now);
            announce(player, gun, after);
            gun.reloadSound(player);
            cancel(id);
        }, 2, 2));
        return true;
    }

    /** "label  magazine | reserve" on the action bar. */
    public void announce(Player player, Gun gun, Rounds rounds) {
        notice.accept(player, WeaponItems.line(gun.label() + "  " + rounds.magazine() + " | "
                + rounds.reserve(), WeaponItems.MUTED));
    }

    /** Ammo per gun id across the whole inventory, so leaving and rejoining cannot restock. */
    public Map<String, Rounds> snapshot(Player player) {
        Map<String, Rounds> saved = new HashMap<>();
        for (ItemStack item : player.getInventory().getContents()) {
            Gun gun = gun(item);
            if (gun != null) saved.put(gun.id(), rounds(item));
        }
        return saved;
    }

    public void apply(Player player, Map<String, Rounds> saved) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            Gun gun = gun(item);
            if (gun == null || !saved.containsKey(gun.id())) continue;
            write(gun, item, saved.get(gun.id()));
            inventory.setItem(slot, item);
        }
    }

    public void cancel(UUID id) {
        BukkitTask task = reloads.remove(id);
        if (task != null) task.cancel();
    }

    public void clear() {
        reloads.values().forEach(BukkitTask::cancel);
        reloads.clear();
    }
}
