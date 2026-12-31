package dev.laststand.weapon;

import dev.laststand.core.AmmoSpec;
import dev.laststand.core.GunRules;
import dev.laststand.core.PerkRules;
import dev.laststand.core.HoldRule;
import dev.laststand.core.Rounds;
import dev.laststand.weapon.effect.WeaponStyle;
import dev.laststand.zombie.ZombieSpawner;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** A hitscan gun: semi-auto fires per click, automatic holds to spray. Main thread only. */
public final class HitscanGun implements Gun {
    /** One player's spray for an automatic gun. */
    private static final class Burst {
        BukkitTask task;
        int age;
    }

    /**
     * Per-gun catalogue values, used whenever a config key is missing or mistyped (#162): the
     * shared fallback previously gave every gun M9 stats silently. Mirrors config.yml.
     */
    public record Defaults(double damage, double range, double minDamage, double spread,
                           double bloomPerShot, double maxSpread, int bloomResetTicks,
                           int fireIntervalTicks, int magazine, int reserve,
                           double supplyPerRound, double reloadSeconds) {}

    private final Plugin plugin;
    private final ZombieSpawner zombies;
    private final Predicate<Player> canFire;
    private final ToDoubleFunction<Player> marksman;
    private final BiConsumer<Player, Component> notice;
    private final Arsenal arsenal;
    private final NamespacedKey modelKey;
    private final boolean usePack;
    private final String id, label;
    private final Material material;
    private final TextColor color;
    private final WeaponStyle style;
    private final WeaponVfx vfx;
    private final boolean automatic;
    private final boolean enabled;
    private final double damage, range, minDamage, spread, bloomPerShot, bloomMax;
    private final int bloomResetTicks, interval;
    private final AmmoSpec spec;
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final Map<UUID, Double> bloom = new HashMap<>();
    /** Written from the packet thread too, so concurrent. */
    private final Map<UUID, Long> lastUseNanos = new ConcurrentHashMap<>();
    private final Map<UUID, Burst> bursts = new HashMap<>();
    private final Random random = new Random();

    public HitscanGun(Plugin plugin, ZombieSpawner zombies, Predicate<Player> canFire,
                      BiConsumer<Player, Component> notice, Arsenal arsenal, WeaponVfx vfx,
                      WeaponStyle style, String label, Material material, boolean automatic,
                      Defaults defaults, ToDoubleFunction<Player> marksman) {
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.marksman = marksman;
        this.notice = notice;
        this.arsenal = arsenal;
        this.vfx = vfx;
        this.style = style;
        this.id = style.id();
        this.label = label;
        this.material = material;
        this.color = TextColor.color(style.midRgb());
        this.automatic = automatic;
        this.modelKey = new NamespacedKey(plugin, id);
        this.usePack = WeaponItems.usesPack(plugin);
        var cfg = plugin.getConfig();
        String path = "weapons." + id + ".";
        enabled = cfg.getBoolean(path + "enabled", true);
        damage = positive(cfg.getDouble(path + "damage", defaults.damage()), defaults.damage(), "damage");
        range = positive(cfg.getDouble(path + "range", defaults.range()), defaults.range(), "range");
        minDamage = positive(cfg.getDouble(path + "min-damage", defaults.minDamage()),
                defaults.minDamage(), "min-damage");
        spread = Math.max(0, cfg.getDouble(path + "spread", defaults.spread()));
        bloomPerShot = Math.max(0, cfg.getDouble(path + "bloom-per-shot", defaults.bloomPerShot()));
        bloomMax = automatic
                ? Math.max(0, cfg.getDouble(path + "max-spread", defaults.maxSpread())) : 0.0;
        bloomResetTicks = Math.max(1, cfg.getInt(path + "bloom-reset-ticks", defaults.bloomResetTicks()));
        interval = Math.max(1, cfg.getInt(path + "fire-interval-ticks", defaults.fireIntervalTicks()));
        int magazine = Math.max(1, cfg.getInt(path + "magazine", defaults.magazine()));
        int reserve = Math.max(0, cfg.getInt(path + "reserve-ammo", defaults.reserve()));
        double supply = positive(cfg.getDouble(path + "supply-per-round", defaults.supplyPerRound()),
                defaults.supplyPerRound(), "supply-per-round");
        double reload = positive(cfg.getDouble(path + "reload-seconds", defaults.reloadSeconds()),
                defaults.reloadSeconds(), "reload-seconds");
        spec = new AmmoSpec(magazine, reserve,
                (int) Math.round(supply * 100), (int) Math.round(reload * 20));
        arsenal.register(this);
    }

    /** Rejects non-finite/non-positive values with a warning, falling back to the catalogue (#161). */
    private double positive(double value, double fallback, String key) {
        if (Double.isFinite(value) && value > 0) return value;
        plugin.getLogger().warning("weapons." + id + "." + key + "='" + value
                + "' is not a positive number; using catalogue default " + fallback);
        return fallback;
    }

    @Override public String id() { return id; }
    @Override public String label() { return label; }
    @Override public boolean enabled() { return enabled; }
    @Override public AmmoSpec spec() { return spec; }

    @Override
    public ItemStack item() {
        ItemStack item = new ItemStack(material);
        item.editMeta(meta -> {
            meta.displayName(WeaponItems.title(label, color));
            meta.setMaxStackSize(1);
            WeaponItems.model(meta, modelKey, usePack);
        });
        arsenal.write(this, item, Rounds.full(spec));
        return item;
    }

    /** A right-click, block or entity. Semi guns fire now; automatic guns start or refresh a burst. */
    public void trigger(Player player) {
        if (automatic) triggerAuto(player);
        else fire(player);
    }

    private void fire(Player player) {
        if (!enabled || !canFire.test(player)) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (arsenal.gun(held) != this || arsenal.reloading(player.getUniqueId())) return;
        Rounds rounds = arsenal.rounds(held);
        if (rounds.magazine() <= 0) {
            dry(player, rounds);
            return;
        }
        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(player.getUniqueId());
        // One right-click can arrive as two events: ignore the second silently, even at interval 1.
        if (last != null && last == now) return;
        if (last != null && !GunRules.ready(last, now, interval)) return;
        Rounds left = shoot(player, held, rounds, spread, now);
        lastShot.put(player.getUniqueId(), now);
        if (left.magazine() == 0) dry(player, left);
    }

    private void triggerAuto(Player player) {
        sawUse(player.getUniqueId()); // before the guards: repeats refresh the hold
        if (!enabled || !canFire.test(player)) return;
        UUID id = player.getUniqueId();
        if (bursts.containsKey(id) || arsenal.reloading(id)) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (arsenal.gun(held) != this) return;
        Rounds rounds = arsenal.rounds(held);
        if (rounds.magazine() <= 0) {
            dry(player, rounds);
            return;
        }
        Burst burst = new Burst();
        bursts.put(id, burst);
        burst.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(player, burst), 0, 1);
    }

    private void tick(Player player, Burst burst) {
        UUID id = player.getUniqueId();
        if (!player.isOnline()) {
            finish(id);
            return;
        }
        ItemStack held = player.getInventory().getItemInMainHand();
        long grace = TimeUnit.MILLISECONDS.toNanos(50L * holdGraceTicks());
        boolean stop = arsenal.gun(held) != this || !canFire.test(player) || arsenal.reloading(id)
                || !HoldRule.holding(lastUseNanos.getOrDefault(id, 0L), System.nanoTime(), grace);
        if (stop) {
            finish(id);
            return;
        }
        if (burst.age++ % interval != 0) return;
        Rounds rounds = arsenal.rounds(held);
        if (rounds.magazine() <= 0) {
            finish(id);
            dry(player, rounds);
            return;
        }
        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(id);
        double current = GunRules.bloomAt(bloom.getOrDefault(id, 0.0),
                last == null ? Integer.MAX_VALUE : now - last, bloomResetTicks);
        Rounds left = shoot(player, held, rounds, GunRules.spread(spread, current), now);
        bloom.put(id, GunRules.bloomAfterShot(current, bloomPerShot, bloomMax));
        lastShot.put(id, now);
        if (left.magazine() == 0) {
            finish(id);
            dry(player, left);
        }
    }

    /** A use was seen for this player, from a packet thread or the main thread. */
    public void sawUse(UUID id) {
        lastUseNanos.put(id, System.nanoTime());
    }

    /** Consumes one round, fires the ray and writes the item back. */
    private Rounds shoot(Player player, ItemStack held, Rounds rounds, double spreadDegrees, long now) {
        Rounds left = rounds.withMagazine(GunRules.ammoAfterShot(rounds.magazine()));
        arsenal.write(this, held, left);
        player.getInventory().setItemInMainHand(held);
        fireRay(player, spreadDegrees);
        arsenal.announce(player, this, left);
        return left;
    }

    private void fireRay(Player player, double spreadDegrees) {
        Location eye = player.getEyeLocation();
        Vector dir = aimed(eye.getDirection(), spreadDegrees);
        World world = player.getWorld();
        double reach = range;
        RayTraceResult block = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (block != null) reach = Math.min(reach, block.getHitPosition().distance(eye.toVector()));
        RayTraceResult hit = world.rayTraceEntities(eye, dir, reach, 0.0,
                entity -> entity instanceof Zombie z && zombies.isTargetable(z));
        Vector end = eye.toVector().add(dir.clone().multiply(reach));
        boolean struck = false;
        if (hit != null && hit.getHitEntity() instanceof Zombie zombie) {
            end = hit.getHitPosition();
            double distance = end.distance(eye.toVector());
            double dealt = GunRules.damageAt(damage, distance, range, minDamage);
            if (dealt > 0) {
                dealt *= PerkRules.multiplier(marksman.applyAsDouble(player));
                zombie.damage(dealt, player);
                struck = true;
            }
        }
        vfx.shot(style, world, eye, dir, end);
        if (block != null || struck) vfx.impact(style, world, end.toLocation(world), dir, struck);
        if (struck) vfx.confirm(player);
    }

    /** Uniform sample in a spread cone around the aim. Built on an orthonormal basis with a
     *  fallback axis: looking straight up/down makes the cross product with UP vanish, which
     *  previously collapsed all spread and made vertical aim perfectly accurate (#178). */
    private Vector aimed(Vector base, double spreadDegrees) {
        Vector dir = base.clone().normalize();
        if (spreadDegrees <= 0) return dir;
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(dir).normalize();
        double half = Math.toRadians(spreadDegrees);
        double angle = random.nextDouble() * half;
        double phase = random.nextDouble() * 2 * Math.PI;
        return dir.clone()
                .add(side.clone().multiply(Math.cos(phase) * Math.sin(angle)))
                .add(up.clone().multiply(Math.sin(phase) * Math.sin(angle)))
                .normalize();
    }

    private void dry(Player player, Rounds rounds) {
        if (rounds.canReload(spec)) {
            arsenal.reload(player);
            return;
        }
        notice.accept(player, WeaponItems.line("Out of ammo - use the ammo box", NamedTextColor.RED));
        vfx.dryFire(player);
    }

    /** The client repeats use every 4 ticks; one tick of jitter on top of the fire interval. */
    private int holdGraceTicks() {
        return Math.max(6, interval + 1);
    }

    private void finish(UUID id) {
        Burst burst = bursts.remove(id);
        if (burst != null) burst.task.cancel();
        lastUseNanos.remove(id);
        bloom.remove(id);
    }

    /** Stops every burst and forgets cooldowns, for a match end or disable. */
    public void clear() {
        bursts.values().forEach(burst -> burst.task.cancel());
        bursts.clear();
        lastUseNanos.clear();
        bloom.clear();
        lastShot.clear();
        vfx.clear();
    }

    @Override
    public void decorate(ItemMeta meta, Rounds rounds) {
        meta.lore(WeaponItems.lore("Ammo", rounds.magazine(), spec.magazine(), color,
                "Reserve " + rounds.reserve() + "/" + spec.reserve(),
                (automatic ? "Hold" : "Right") + "-click to fire, F to reload",
                "Refill at the ammo box"));
        WeaponItems.stage(meta, rounds.magazine(), spec.magazine());
    }

    @Override
    public void reloadSound(Player player) {
        vfx.reload(style, player);
    }
}
