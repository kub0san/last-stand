package dev.laststand.weapon;

import dev.laststand.core.AmmoSpec;
import dev.laststand.core.BurnCurve;
import dev.laststand.core.FlameRules;
import dev.laststand.core.HoldRule;
import dev.laststand.core.Rounds;
import dev.laststand.core.WeaponVisuals;
import dev.laststand.model.ModelManager;
import dev.laststand.weapon.effect.WeaponStyles;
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
public final class Flamethrower implements Gun {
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
    private final Arsenal arsenal;
    private final AmmoSpec spec;
    private final NamespacedKey modelKey;
    private final boolean enabled;
    private final boolean usePack;
    private final ModelEffects effects;
    private final WeaponVfx vfx;
    private final double range;
    private final double spread;
    private final double damagePerSecond;
    private final double burnDamagePerSecond;
    private final double knockback;
    private final int burnDurationTicks;
    private final int interval;
    private final int consumptionPerSecond;
    private final Map<UUID, Burst> bursts = new HashMap<>();
    private final Map<UUID, Burn> burns = new HashMap<>();
    /** Written from the packet thread too, so concurrent. */
    private final Map<UUID, Long> lastUseNanos = new ConcurrentHashMap<>();
    private final Random random = new Random();
    private BukkitTask burnTask;

    public Flamethrower(Plugin plugin, ZombieSpawner zombies, Predicate<Player> canFire,
                        BiConsumer<Player, Component> notice, ModelManager models, Arsenal arsenal,
                        WeaponVfx vfx) {
        this.arsenal = arsenal;
        this.effects = new ModelEffects(plugin, models);
        this.vfx = vfx;
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.notice = notice;
        var cfg = plugin.getConfig();
        weaponKey = new NamespacedKey(plugin, "weapon");
        modelKey = new NamespacedKey(plugin, "flamethrower");
        usePack = WeaponItems.usesPack(plugin);
        enabled = cfg.getBoolean("weapons.flamethrower.enabled", true);
        // Raw config values are clamped: a negative fuel-consumption previously refuelled the
        // tank forever and negative damage healed targets (#161).
        range = positive(cfg.getDouble("weapons.flamethrower.range", 7.0), 7.0, "range");
        spread = Math.max(0, cfg.getDouble("weapons.flamethrower.spread", 0.65));
        damagePerSecond = positive(cfg.getDouble("weapons.flamethrower.damage-per-second", 12.0),
                12.0, "damage-per-second");
        burnDurationTicks = Math.max(0, cfg.getInt("weapons.flamethrower.burn-duration-ticks", 40));
        burnDamagePerSecond = Math.max(0, cfg.getDouble("weapons.flamethrower.burn-damage-per-second", 6.0));
        consumptionPerSecond = Math.max(0, cfg.getInt("weapons.flamethrower.fuel-consumption-per-second", 20));
        knockback = Math.max(0, cfg.getDouble("weapons.flamethrower.knockback", 0.15));
        interval = Math.max(1, cfg.getInt("weapons.flamethrower.damage-interval-ticks", 5));
        String path = "weapons.flamethrower.";
        spec = new AmmoSpec(Math.max(1, cfg.getInt(path + "magazine", 100)),
                Math.max(0, cfg.getInt(path + "reserve-ammo", 300)),
                (int) Math.round(positive(cfg.getDouble(path + "supply-per-round", 0.25), 0.25,
                        "supply-per-round") * 100),
                (int) Math.round(positive(cfg.getDouble(path + "reload-seconds", 2.0), 2.0,
                        "reload-seconds") * 20));
        arsenal.register(this);
    }

    /** Rejects non-finite/non-positive values with a warning, falling back to the default (#161). */
    private double positive(double value, double fallback, String key) {
        if (Double.isFinite(value) && value > 0) return value;
        plugin.getLogger().warning("weapons.flamethrower." + key + "='" + value
                + "' is not a positive number; using default " + fallback);
        return fallback;
    }

    @Override public String id() { return "flamethrower"; }
    @Override public String label() { return "Flamethrower"; }
    @Override public boolean enabled() { return enabled; }
    @Override public AmmoSpec spec() { return spec; }

    @Override
    public ItemStack item() {
        ItemStack rod = new ItemStack(Material.BLAZE_ROD);
        ItemMeta meta = rod.getItemMeta();
        meta.displayName(WeaponItems.title("Flamethrower", WeaponItems.IGNITE));
        // One rod is one gun: identical rods must not merge into a stack, or firing one drains
        // "ammo" attributed to all of them and splitting clones the last-written state (#163).
        meta.setMaxStackSize(1);
        WeaponItems.model(meta, modelKey, usePack);
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, "flamethrower");
        rod.setItemMeta(meta);
        arsenal.write(this, rod, Rounds.full(spec));
        return rod;
    }

    public boolean isFlamethrower(ItemStack item) {
        return item != null && item.hasItemMeta()
                && "flamethrower".equals(item.getItemMeta().getPersistentDataContainer()
                        .get(weaponKey, PersistentDataType.STRING));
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
        if (bursts.containsKey(id) || arsenal.reloading(id)) return;
        ItemStack rod = rod(player);
        if (rod == null) return;
        Rounds rounds = arsenal.rounds(rod);
        if (rounds.magazine() <= 0) {
            if (rounds.canReload(spec)) {
                arsenal.reload(player);
            } else {
                notice.accept(player, WeaponItems.line("Out of fuel - use the ammo box", NamedTextColor.RED));
                FlameFx.sputter(player);
            }
            return;
        }
        Burst burst = new Burst();
        bursts.put(id, burst);
        burst.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(player, burst), 0, 1);
        vfx.sound(WeaponStyles.FLAME.fireSound(), WeaponStyles.FLAME.fireFallback(), player.getLocation(),
                WeaponStyles.FLAME.fireVolume(), WeaponStyles.FLAME.firePitch());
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
            FlameFx.jet(player, range, spread, burst.age, random, modelled, vfx);
        } else {
            effects.stopJet(player.getUniqueId());
        }
        burst.age++;
    }

    /** The gameplay beat: stop checks, fuel, damage. @return false when the burst ended */
    private boolean pulse(Player player, Burst burst) {
        ItemStack rod = rod(player);
        Rounds rounds = arsenal.rounds(rod);
        int fuel = rounds.magazine();
        long grace = TimeUnit.MILLISECONDS.toNanos(50L * holdGraceTicks());
        boolean stop = rod == null || fuel <= 0 || !canFire.test(player)
                || arsenal.reloading(player.getUniqueId())
                || !HoldRule.holding(lastUseNanos.getOrDefault(player.getUniqueId(), 0L),
                        System.nanoTime(), grace);
        if (!stop) {
            int before = fuel;
            fuel = FlameRules.fuelSpent(fuel, consumptionPerSecond, interval);
            rounds = rounds.withMagazine(fuel);
            arsenal.write(this, rod, rounds);
            player.getInventory().setItem(rodSlot(player), rod);
            spit(player, burst.step++);
            // Only on a segment change, so kill rewards are not buried on every pulse.
            if (burst.step == 1 || WeaponVisuals.filled(before, spec.magazine(), 10)
                    != WeaponVisuals.filled(fuel, spec.magazine(), 10)) {
                notice.accept(player, WeaponItems.line("Fuel " + WeaponItems.meter(fuel, spec.magazine())
                        + "  | " + rounds.reserve(), WeaponItems.IGNITE));
            }
        }
        if (stop || fuel <= 0) {
            FlameFx.sputter(player);
            finish(player.getUniqueId());
            if (rod != null && fuel <= 0) {
                if (rounds.canReload(spec)) arsenal.reload(player);
                else notice.accept(player, WeaponItems.line("Flamethrower empty", NamedTextColor.RED));
            }
            return false;
        }
        return true;
    }

    /** The flamethrower in the main hand, or null. Off-hand rods are deliberately not supported:
     *  reload is main-hand only and the off-hand sweep clears the slot every second, so fuel
     *  written there could never be refilled (#164). */
    private ItemStack rod(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        return isFlamethrower(main) ? main : null;
    }

    /** Where {@link #rod(Player)} finds the rod; only call it when one is held. */
    private EquipmentSlot rodSlot(Player player) {
        return EquipmentSlot.HAND;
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
        // One wall trace per burst step: the jet stops at the first block, so nothing beyond
        // that distance may take damage either (#154 — previously cone-only, wall-piercing).
        double wallReach = FlameFx.reach(player, range);
        // Snapshot: a kill removes from the spawner's live collection during the loop.
        for (Zombie zombie : List.copyOf(zombies.alive())) {
            // isTargetable (not just isManaged): emerging/invulnerable zombies must not take
            // damage, burn or knockback while buried (#176).
            if (!zombies.isTargetable(zombie) || !zombie.getWorld().equals(world)) continue;
            Vector delta = zombie.getBoundingBox().getCenter().subtract(eye.toVector());
            double along = delta.dot(dir);
            double offAxis = delta.clone().subtract(dir.clone().multiply(along)).length();
            if (!FlameRules.coneHit(along, offAxis, range, spread)) continue;
            if (along > wallReach) continue;
            if (!hit.add(zombie.getUniqueId())) continue;
            double dealt = damage;
            zombies.noteDamageCause(zombie, ZombieSpawner.CAUSE_BURN);
            zombie.damage(dealt, player);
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
            zombies.noteDamageCause(zombie, ZombieSpawner.CAUSE_BURN);
            if (applier != null && applier.isOnline()) zombie.damage(damage, applier);
            else zombie.damage(damage);
        }
        if (burns.isEmpty() && burnTask != null) {
            burnTask.cancel();
            burnTask = null;
        }
    }

    @Override
    public void decorate(ItemMeta meta, Rounds rounds) {
        meta.lore(WeaponItems.lore("Fuel", rounds.magazine(), spec.magazine(), WeaponItems.IGNITE,
                "Reserve " + rounds.reserve() + "/" + spec.reserve(),
                "Hold right-click to spray, F to reload", "Refill at the ammo box"));
        WeaponItems.stage(meta, rounds.magazine(), spec.magazine());
    }

    @Override
    public void reloadSound(Player player) {
        vfx.reload(WeaponStyles.FLAME, player);
    }
}
