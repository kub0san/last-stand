package dev.laststand.weapon;

import dev.laststand.core.AmmoSpec;
import dev.laststand.core.GrenadeRules;
import dev.laststand.core.PerkRules;
import dev.laststand.core.Rounds;
import dev.laststand.core.WeaponVisuals;
import dev.laststand.model.ModelManager;
import dev.laststand.zombie.ZombieSpawner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.ToDoubleFunction;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** A launcher that lobs explosive snowballs; one instance per {@link LauncherSpec} (Grenade Launcher, M203). */
public final class GrenadeLauncher implements Gun {
    private final ZombieSpawner zombies;
    private final Predicate<Player> canFire;
    private final ToDoubleFunction<Player> demolitionist;
    private final BiConsumer<Player, Component> notice;
    private final Arsenal arsenal;
    private final LauncherSpec launcher;
    private final AmmoSpec spec;
    private final NamespacedKey weaponKey, grenadeKey, shooterKey, modelKey, shellKey;
    private final Plugin plugin;
    private final boolean usePack;
    private final ModelEffects effects;
    private final WeaponVfx vfx;

    private final boolean enabled;
    private final boolean autoReload;
    private final double projectileSpeed, damage, radius, knockback;
    private final int cooldownTicks;

    private final Map<UUID, GrenadeProjectile> inFlight = new HashMap<>();
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private BukkitTask trailTask;
    private long trailTick;
    /** Bumped by clear(): a scheduled impact beat checks it and skips after a match end. */
    private int fxGeneration;

    public GrenadeLauncher(Plugin plugin, ZombieSpawner zombies, Predicate<Player> canFire,
                           BiConsumer<Player, Component> notice, ModelManager models, Arsenal arsenal,
                            WeaponVfx vfx, LauncherSpec launcher, ToDoubleFunction<Player> demolitionist) {
        this.launcher = launcher;
        this.arsenal = arsenal;
        this.effects = new ModelEffects(plugin, models);
        this.vfx = vfx;
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.demolitionist = demolitionist;
        this.notice = notice;
        weaponKey = new NamespacedKey(plugin, "weapon");
        grenadeKey = new NamespacedKey(plugin, launcher.id() + "_grenade");
        shooterKey = new NamespacedKey(plugin, "shooter");
        modelKey = new NamespacedKey(plugin, launcher.modelKey());
        shellKey = new NamespacedKey(plugin, "grenade_shell");
        usePack = WeaponItems.usesPack(plugin);

        var cfg = plugin.getConfig();
        String path = "weapons." + launcher.configKey() + ".";
        enabled = cfg.getBoolean(path + "enabled", true);
        autoReload = cfg.getBoolean(path + "auto-reload", true);
        // LauncherSpec carries the per-launcher catalogue values; raw config reads are clamped so
        // a negative or NaN key cannot produce healing damage or inverted physics (#161).
        projectileSpeed = positive(cfg.getDouble(path + "projectile-speed", launcher.projectileSpeed()),
                launcher.projectileSpeed(), "projectile-speed");
        damage = positive(cfg.getDouble(path + "damage", launcher.damage()),
                launcher.damage(), "damage");
        radius = positive(cfg.getDouble(path + "radius", launcher.radius()),
                launcher.radius(), "radius");
        knockback = Math.max(0, cfg.getDouble(path + "knockback", launcher.knockback()));
        cooldownTicks = Math.max(1, cfg.getInt(path + "cooldown-ticks", launcher.cooldownTicks()));
        spec = new AmmoSpec(
                Math.max(1, cfg.getInt(path + "magazine", launcher.magazine())),
                Math.max(0, cfg.getInt(path + "reserve-ammo", launcher.reserve())),
                (int) Math.round(positive(cfg.getDouble(path + "supply-per-round", launcher.supplyPerRound()),
                        launcher.supplyPerRound(), "supply-per-round") * 100),
                (int) Math.round(positive(cfg.getDouble(path + "reload-seconds", launcher.reloadSeconds()),
                        launcher.reloadSeconds(), "reload-seconds") * 20));
        arsenal.register(this);
    }

    /** Rejects non-finite/non-positive values with a warning, falling back to the catalogue (#161). */
    private double positive(double value, double fallback, String key) {
        if (Double.isFinite(value) && value > 0) return value;
        plugin.getLogger().warning("weapons." + launcher.configKey() + "." + key + "='" + value
                + "' is not a positive number; using catalogue default " + fallback);
        return fallback;
    }

    @Override public String id() { return launcher.id(); }
    @Override public String label() { return launcher.label(); }
    @Override public boolean enabled() { return enabled; }
    @Override public AmmoSpec spec() { return spec; }

    @Override
    public ItemStack item() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        item.editMeta(meta -> {
            meta.displayName(WeaponItems.title(launcher.label(), WeaponItems.ORDNANCE));
            WeaponItems.model(meta, modelKey, usePack);
            meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, launcher.id());
        });
        arsenal.write(this, item, Rounds.full(spec));
        return item;
    }

    public boolean isLauncher(ItemStack item) {
        if (item == null || item.getType() != Material.CROSSBOW || !item.hasItemMeta()) return false;
        return launcher.id().equals(item.getItemMeta().getPersistentDataContainer()
                .get(weaponKey, PersistentDataType.STRING));
    }

    public void fire(Player player) {
        if (!enabled || !canFire.test(player)) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!isLauncher(held)) return;
        if (arsenal.reloading(player.getUniqueId())) return;
        Rounds rounds = arsenal.rounds(held);
        if (rounds.magazine() <= 0) {
            handleEmpty(player, true);
            return;
        }
        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(player.getUniqueId());
        // One right-click can arrive as two events: ignore the second silently, even at cooldown 0.
        if (last != null && last == now) return;
        if (last != null && !GrenadeRules.ready(last, now, cooldownTicks)) {
            notice.accept(player, WeaponItems.line("Reloading " + WeaponVisuals.meter(
                    (int) (now - last), cooldownTicks, 8, '|', 'A'), WeaponItems.MUTED));
            return;
        }
        prune();

        Location eye = player.getEyeLocation();
        Snowball grenade = player.getWorld().spawn(eye, Snowball.class);
        grenade.setShooter(player);
        grenade.setVelocity(eye.getDirection().multiply(projectileSpeed));
        if (usePack) grenade.setItem(shell());
        var data = grenade.getPersistentDataContainer();
        data.set(grenadeKey, PersistentDataType.BYTE, (byte) 1);
        data.set(shooterKey, PersistentDataType.STRING, player.getUniqueId().toString());
        inFlight.put(grenade.getUniqueId(), new GrenadeProjectile(grenade, player.getUniqueId()));

        Rounds left = rounds.withMagazine(GrenadeRules.ammoAfterShot(rounds.magazine()));
        arsenal.write(this, held, left);
        player.getInventory().setItemInMainHand(held);
        lastShot.put(player.getUniqueId(), now);
        vfx.muzzle(launcher.style(), player.getWorld(), eye, eye.getDirection());
        arsenal.announce(player, this, left);
        if (left.magazine() == 0) handleEmpty(player, false);
        startTrail();
    }

    /** Deals with an empty magazine: auto-reload when enabled, otherwise tell the player to
     *  press F. A failed reload (no reserve) reports why instead of failing silently. */
    private void handleEmpty(Player player, boolean dryFire) {
        if (!autoReload) {
            notice.accept(player, WeaponItems.line("Empty magazine - press F to reload", NamedTextColor.YELLOW));
            if (dryFire) vfx.dryFire(player);
            return;
        }
        if (arsenal.reloading(player.getUniqueId())) return;
        if (!arsenal.reload(player)) {
            notice.accept(player, WeaponItems.line("Out of ammo - use the ammo box", NamedTextColor.RED));
            if (dryFire) vfx.dryFire(player);
        }
    }

    private ItemStack shell() {
        ItemStack shell = new ItemStack(Material.SNOWBALL);
        shell.editMeta(meta -> meta.setItemModel(shellKey));
        return shell;
    }

    public void onHit(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Snowball snowball)) return;
        if (!snowball.getPersistentDataContainer().has(grenadeKey, PersistentDataType.BYTE)) return;
        // Untrack first: a grenade detonates once, whatever else hits it later.
        GrenadeProjectile grenade = inFlight.remove(snowball.getUniqueId());
        prune();
        if (grenade == null) return;

        Location at = snowball.getLocation();
        World world = at.getWorld();
        snowball.remove();
        Player shooter = Bukkit.getPlayer(grenade.shooter());

        List<Zombie> hit = new ArrayList<>();
        for (Zombie zombie : zombies.alive()) {
            // isTargetable (not just isManaged): buried/emerging zombies must not be pushed,
            // damaged or count toward hit confirmation (#176).
            if (!zombies.isTargetable(zombie) || zombie.getWorld() != world) continue;
            if (zombie.getLocation().distance(at) > radius) continue;
            // Occlusion: a blast does not reach through walls, matching the hitscan rules (#177).
            if (!zombie.hasLineOfSight(at)) continue;
            hit.add(zombie);
        }
        double blastMultiplier = shooter == null ? 1
                : PerkRules.multiplier(demolitionist.applyAsDouble(shooter));
        for (Zombie zombie : hit) {
            double distance = zombie.getLocation().distance(at);
            Vector away = zombie.getLocation().toVector().subtract(at.toVector());
            if (away.lengthSquared() > 0) away.normalize();
            double push = GrenadeRules.knockback(knockback, distance, radius);
            // Knockback first: a lethal hit must not write velocity to a dead entity.
            zombie.setVelocity(zombie.getVelocity().add(away.multiply(push)));
            double dmg = damage * blastMultiplier;
            zombies.noteDamageCause(zombie, ZombieSpawner.CAUSE_EXPLODE);
            if (shooter != null) zombie.damage(dmg, shooter);
            else zombie.damage(dmg);
        }

        if (shooter != null && !hit.isEmpty()) vfx.confirm(shooter);
        hit.forEach(ExplosionFx::struck);

        // Debris reads as the ground the shell hit; air below the impact falls back to stone.
        Block ground = at.getBlock();
        if (ground.isEmpty()) ground = ground.getRelative(BlockFace.DOWN);
        BlockData debris = ground.isEmpty() ? Material.STONE.createBlockData() : ground.getBlockData();
        // The generation guard stops the timeline at a match end; each beat is a one-shot.
        int generation = fxGeneration;
        Location flat = at.clone();
        flat.setYaw(0);
        flat.setPitch(0);
        // One shared blast model for both launchers; particles only draw the ring when it is missing.
        boolean modelled = effects.burst("explosion_blast", "burst", flat, (float) (radius / 4.0), 14);
        for (int beat = 0; beat <= ExplosionFx.LAST_BEAT; beat++) {
            int step = beat;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (generation == fxGeneration) {
                    ExplosionFx.impactBeat(vfx, world, at, radius, debris, step, modelled);
                }
            }, beat);
        }
    }

    /** Removes every grenade still in flight and forgets cooldowns (match end / plugin disable). */
    public void clear() {
        fxGeneration++;
        effects.clear();
        if (trailTask != null) {
            trailTask.cancel();
            trailTask = null;
        }
        for (GrenadeProjectile grenade : inFlight.values()) grenade.snowball().remove();
        inFlight.clear();
        lastShot.clear();
    }

    /** One trail task for every grenade in flight: prunes each tick, draws every second. */
    private void startTrail() {
        if (trailTask != null) return;
        trailTick = 0;
        trailTask = Bukkit.getScheduler().runTaskTimer(plugin, this::trailTick, 0L, 1L);
    }

    private void trailTick() {
        prune();
        if (inFlight.isEmpty()) {
            if (trailTask != null) {
                trailTask.cancel();
                trailTask = null;
            }
            return;
        }
        if (trailTick++ % 2 != 0) return;
        int drawn = 0;
        for (GrenadeProjectile grenade : inFlight.values()) {
            if (drawn++ >= ExplosionFx.TRAIL_CAP) break;
            ExplosionFx.trail(grenade.snowball());
        }
    }

    /** Drops grenades whose snowball despawned or unloaded, so tracking does not grow until clear(). */
    private void prune() {
        inFlight.values().removeIf(grenade -> !grenade.snowball().isValid());
    }

    @Override
    public void decorate(ItemMeta meta, Rounds rounds) {
        meta.lore(WeaponItems.lore("Ammo", rounds.magazine(), spec.magazine(), WeaponItems.ORDNANCE,
                "Reserve " + rounds.reserve() + "/" + spec.reserve(),
                "Right-click to fire, F to reload", "Refill at the ammo box"));
        WeaponItems.stage(meta, rounds.magazine(), spec.magazine());
    }

    @Override
    public void reloadSound(Player player) {
        vfx.reload(launcher.style(), player);
    }
}
