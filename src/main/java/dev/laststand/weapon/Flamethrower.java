package dev.laststand.weapon;

import dev.laststand.core.BurnCurve;
import dev.laststand.core.FlameRules;
import dev.laststand.core.HoldRule;
import dev.laststand.core.WeaponVisuals;
import dev.laststand.model.ModelManager;
import dev.laststand.zombie.ZombieSpawner;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** The flamethrower: fuel, cone damage and lingering burns. Main thread only. */
public final class Flamethrower {
    /** One zombie's burn: when it ends, when it next hurts, and who gets the kill. */
    private static final class Burn {
        long expiry;
        long nextTick;
        UUID applier;

        Burn(long now, int interval) {
            nextTick = now + interval;
        }
    }

    /** One player's spray: a per-tick task; damage and fuel still pulse every {@code interval} ticks. */
    private static final class Burst {
        BukkitTask task;
        int age;
        int step;
    }

    private final Plugin plugin;
    private final ZombieSpawner zombies;
    private final Predicate<Player> canFire;
    private final BiConsumer<Player, Component> notice;
    private final NamespacedKey weaponKey;
    private final NamespacedKey fuelKey;
    private final NamespacedKey canisterKey;
    private final NamespacedKey modelKey;
    private final NamespacedKey canisterModelKey;
    private final boolean enabled;
    private final boolean usePack;
    private final ModelEffects effects;
    private final double range;
    private final double spread;
    private final double damagePerSecond;
    private final double burnDamagePerSecond;
    private final double knockback;
    private final int burnDurationTicks;
    private final int fuelCapacity;
    private final int refuelAmount;
    private final int interval;
    private final int consumptionPerSecond;
    private final Map<UUID, Burst> bursts = new HashMap<>();
    private final Map<UUID, Burn> burns = new HashMap<>();
    /** Written from the packet thread too, so concurrent. */
    private final Map<UUID, Long> lastUseNanos = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private BukkitTask burnTask;

    public Flamethrower(Plugin plugin, ZombieSpawner zombies, Predicate<Player> canFire,
                        BiConsumer<Player, Component> notice, ModelManager models) {
        this.effects = new ModelEffects(plugin, models);
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.notice = notice;
        var cfg = plugin.getConfig();
        weaponKey = new NamespacedKey(plugin, "weapon");
        fuelKey = new NamespacedKey(plugin, "fuel");
        canisterKey = new NamespacedKey(plugin, "fuel-canister");
        modelKey = new NamespacedKey(plugin, "flamethrower");
        canisterModelKey = new NamespacedKey(plugin, "fuel_canister");
        usePack = WeaponItems.usesPack(plugin);
        enabled = cfg.getBoolean("weapons.flamethrower.enabled", true);
        range = cfg.getDouble("weapons.flamethrower.range", 7.0);
        spread = cfg.getDouble("weapons.flamethrower.spread", 0.65);
        damagePerSecond = cfg.getDouble("weapons.flamethrower.damage-per-second", 12.0);
        burnDurationTicks = cfg.getInt("weapons.flamethrower.burn-duration-ticks", 40);
        burnDamagePerSecond = cfg.getDouble("weapons.flamethrower.burn-damage-per-second", 6.0);
        fuelCapacity = cfg.getInt("weapons.flamethrower.fuel-capacity", 100);
        consumptionPerSecond = cfg.getInt("weapons.flamethrower.fuel-consumption-per-second", 20);
        refuelAmount = cfg.getInt("weapons.flamethrower.refuel-amount", 100);
        knockback = cfg.getDouble("weapons.flamethrower.knockback", 0.15);
        interval = Math.max(1, cfg.getInt("weapons.flamethrower.damage-interval-ticks", 5));
    }

    public boolean enabled() {
        return enabled;
    }

    public int fuelCapacity() {
        return fuelCapacity;
    }

    public ItemStack item() {
        ItemStack rod = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.displayName(WeaponItems.title("Flamethrower", WeaponItems.IGNITE));
        WeaponItems.model(meta, modelKey, usePack);
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, "flamethrower");
        meta.getPersistentDataContainer().set(fuelKey, PersistentDataType.INTEGER, fuelCapacity);
        meta.lore(fuelLore(fuelCapacity));
        WeaponItems.stage(meta, fuelCapacity, fuelCapacity);
        rod.setItemMeta(meta);
        return rod;
    }

    public ItemStack fuelItem() {
        ItemStack canister = new ItemStack(Material.BLAZE_POWDER);
        ItemMeta meta = canister.getItemMeta();
        meta.displayName(WeaponItems.title("Fuel Canister", WeaponItems.IGNITE));
        meta.lore(List.of(WeaponItems.line("Hold the Flamethrower and press F to refuel", WeaponItems.MUTED)));
        WeaponItems.model(meta, canisterModelKey, usePack);
        meta.getPersistentDataContainer().set(canisterKey, PersistentDataType.BYTE, (byte) 1);
        canister.setItemMeta(meta);
        return canister;
    }

    public boolean isFlamethrower(ItemStack item) {
        return item != null && item.hasItemMeta()
                && "flamethrower".equals(item.getItemMeta().getPersistentDataContainer()
                        .get(weaponKey, PersistentDataType.STRING));
    }

    public boolean isFuel(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(canisterKey, PersistentDataType.BYTE);
    }

    /** A use was seen for this player, from a packet thread or the main thread. */
    public void sawUse(UUID id) {
        lastUseNanos.put(id, System.nanoTime());
    }

    /** Starts a burst for the player if they may fire, hold a fueled rod and have no burst running. */
    public void trigger(Player player) {
        sawUse(player.getUniqueId()); // before the guards: repeats refresh the hold
        if (!enabled || !canFire.test(player)) return;
        UUID id = player.getUniqueId();
        if (bursts.containsKey(id)) return;
        ItemStack rod = rod(player);
        if (rod == null) return;
        if (fuel(rod) <= 0) {
            notice.accept(player, WeaponItems.line("No fuel", NamedTextColor.RED));
            FlameFx.sputter(player);
            return;
        }
        Burst burst = new Burst();
        bursts.put(id, burst);
        burst.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(player, burst), 0, 1);
        FlameFx.ignite(player);
    }

    /** Consumes one canister from the inventory and tops up the held flamethrower. @return true when a canister was used */
    public boolean reload(Player player) {
        ItemStack rod = rod(player);
        if (rod == null) return false;
        int fuel = fuel(rod);
        if (fuel >= fuelCapacity) return false;
        int slot = canisterSlot(player);
        if (slot < 0) return false;
        int after = FlameRules.refuel(fuel, refuelAmount, fuelCapacity);
        if (after == fuel) return false; // refuel-amount 0: never eat a canister for nothing
        setFuel(rod, after);
        player.getInventory().setItem(rodSlot(player), rod);
        FlameFx.refuel(player);
        ItemStack canister = player.getInventory().getItem(slot);
        canister.setAmount(canister.getAmount() - 1);
        player.getInventory().setItem(slot, canister.getAmount() <= 0 ? null : canister);
        return true;
    }

    /** Fuel canisters in storage (hotbar + main), for the hint and tests. */
    public int canisters(Player player) {
        int count = 0;
        for (ItemStack item : player.getInventory().getStorageContents()) if (isFuel(item)) count += item.getAmount();
        return count;
    }

    private int canisterSlot(Player player) {
        // Storage index == inventory slot 0-35 for a PlayerInventory; armor and offhand are not storage.
        ItemStack[] storage = player.getInventory().getStorageContents();
        for (int slot = 0; slot < storage.length; slot++) if (isFuel(storage[slot])) return slot;
        return -1;
    }

    /** Stops every burst and drops all burns, for a match end or disable. */
    public void clear() {
        bursts.values().forEach(burst -> burst.task.cancel());
        bursts.clear();
        effects.clear();
        burns.clear();
        lastUseNanos.clear();
        if (burnTask != null) {
            burnTask.cancel();
            burnTask = null;
        }
    }

    private void tick(Player player, Burst burst) {
        if (!player.isOnline()) {
            finish(player.getUniqueId());
            return;
        }
        if (burst.age % interval == 0 && !pulse(player, burst)) return;
        if (rod(player) != null && canFire.test(player)) {
            Location nozzle = FlameFx.nozzle(player);
            double reach = FlameFx.reach(player, range); // the model stops at walls
            boolean modelled = effects.jet(player.getUniqueId(), nozzle, (float) (reach / FlameFx.MODEL_LENGTH));
            FlameFx.jet(player, range, spread, burst.age, random, modelled);
        } else {
            effects.stopJet(player.getUniqueId());
        }
        burst.age++;
    }

    /** The gameplay beat: stop checks, fuel, damage. @return false when the burst ended */
    private boolean pulse(Player player, Burst burst) {
        ItemStack rod = rod(player);
        int fuel = fuel(rod);
        long grace = TimeUnit.MILLISECONDS.toNanos(50L * holdGraceTicks());
        boolean stop = rod == null || fuel <= 0 || !canFire.test(player)
                || !HoldRule.holding(lastUseNanos.getOrDefault(player.getUniqueId(), 0L),
                        System.nanoTime(), grace);
        if (!stop) {
            int before = fuel;
            fuel = FlameRules.fuelSpent(fuel, consumptionPerSecond, interval);
            setFuel(rod, fuel);
            player.getInventory().setItem(rodSlot(player), rod);
            spit(player, burst.step++);
            // Only on a segment change, so kill rewards are not buried on every pulse.
            if (burst.step == 1 || WeaponVisuals.filled(before, fuelCapacity, 10)
                    != WeaponVisuals.filled(fuel, fuelCapacity, 10)) {
                notice.accept(player, WeaponItems.line("Fuel " + WeaponItems.meter(fuel, fuelCapacity),
                        WeaponItems.IGNITE));
            }
        } else if (rod != null) {
            setFuel(rod, fuel);
            player.getInventory().setItem(rodSlot(player), rod);
        }
        if (stop || fuel <= 0) {
            if (rod != null && fuel <= 0) {
                notice.accept(player, WeaponItems.line("Flamethrower empty", NamedTextColor.RED));
            }
            FlameFx.sputter(player);
            finish(player.getUniqueId());
            return false;
        }
        return true;
    }

    /** The flamethrower in either hand, main hand first, or null. */
    private ItemStack rod(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (isFlamethrower(main)) return main;
        ItemStack off = player.getInventory().getItemInOffHand();
        return isFlamethrower(off) ? off : null;
    }

    /** Where {@link #rod(Player)} finds the rod; only call it when one is held. */
    private EquipmentSlot rodSlot(Player player) {
        return isFlamethrower(player.getInventory().getItemInMainHand())
                ? EquipmentSlot.HAND : EquipmentSlot.OFF_HAND;
    }

    /** The client repeats use every 4 ticks; one tick of jitter on top of the damage interval. */
    private int holdGraceTicks() {
        return Math.max(6, interval + 1);
    }

    private void finish(UUID id) {
        Burst burst = bursts.remove(id);
        if (burst != null) burst.task.cancel();
        lastUseNanos.remove(id);
        effects.stopJet(id);
    }

    private void spit(Player player, int step) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World world = player.getWorld();
        UUID applier = player.getUniqueId();
        long now = Bukkit.getCurrentTick();
        Set<UUID> hit = new HashSet<>();
        double damage = FlameRules.damagePerInterval(damagePerSecond, interval);
        // Snapshot: a kill removes from the spawner's live collection during the loop.
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            if (!zombies.isManaged(zombie) || !zombie.getWorld().equals(world)) continue;
            Vector delta = zombie.getBoundingBox().getCenter().subtract(eye.toVector());
            double along = delta.dot(dir);
            double offAxis = delta.clone().subtract(dir.clone().multiply(along)).length();
            if (!FlameRules.coneHit(along, offAxis, range, spread)) continue;
            if (!hit.add(zombie.getUniqueId())) continue;
            zombie.damage(damage, player);
            zombie.setVelocity(zombie.getVelocity().add(dir.clone().multiply(knockback)));
            refreshBurn(zombie, applier, now);
            FlameFx.struck(zombie);
        }
    }

    private void refreshBurn(Zombie zombie, UUID applier, long now) {
        burns.compute(zombie.getUniqueId(), (id, burn) -> {
            if (burn == null) burn = new Burn(now, interval);
            burn.expiry = FlameRules.burnExpiry(now, burnDurationTicks);
            burn.applier = applier;
            return burn;
        });
        if (burnTask == null) {
            burnTask = Bukkit.getScheduler().runTaskTimer(plugin, this::burnTick, interval, interval);
        }
    }

    private void burnTick() {
        long now = Bukkit.getCurrentTick();
        Iterator<Map.Entry<UUID, Burn>> it = burns.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Burn> entry = it.next();
            Burn burn = entry.getValue();
            var entity = Bukkit.getEntity(entry.getKey());
            if (now >= burn.expiry || !(entity instanceof Zombie zombie)
                    || !zombie.isValid() || zombie.isDead() || !zombies.isManaged(zombie)) {
                it.remove();
                continue;
            }
            if (!FlameRules.burnTickDue(burn.nextTick, now)) continue;
            burn.nextTick += interval;
            FlameFx.burn(zombie, BurnCurve.fade(burn.expiry - now, burnDurationTicks));
            double damage = FlameRules.damagePerInterval(burnDamagePerSecond, interval);
            Player applier = Bukkit.getPlayer(burn.applier);
            if (applier != null && applier.isOnline()) zombie.damage(damage, applier);
            else zombie.damage(damage);
        }
        if (burns.isEmpty() && burnTask != null) {
            burnTask.cancel();
            burnTask = null;
        }
    }

    public int fuel(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        Integer fuel = item.getItemMeta().getPersistentDataContainer().get(fuelKey, PersistentDataType.INTEGER);
        return fuel == null ? 0 : fuel;
    }

    private void setFuel(ItemStack item, int fuel) {
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(fuelKey, PersistentDataType.INTEGER, fuel);
        meta.lore(fuelLore(fuel));
        WeaponItems.stage(meta, fuel, fuelCapacity);
        item.setItemMeta(meta);
    }

    private List<Component> fuelLore(int fuel) {
        return WeaponItems.lore("Fuel", fuel, fuelCapacity, WeaponItems.IGNITE,
                "Hold right-click to spray", "Refuel: hold this and press F");
    }
}
