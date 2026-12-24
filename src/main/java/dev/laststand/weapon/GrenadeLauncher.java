package dev.laststand.weapon;

import dev.laststand.core.GrenadeRules;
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
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

/** The grenade launcher: a crossbow that lobs explosive snowballs at the horde. */
public final class GrenadeLauncher {
    public static final String WEAPON_ID = "grenade-launcher";

    private final ZombieSpawner zombies;
    private final Predicate<Player> canFire;
    private final BiConsumer<Player, Component> notice;
    private final NamespacedKey weaponKey, ammoKey, grenadeKey, shooterKey, modelKey, shellKey;
    private final Plugin plugin;
    private final boolean usePack;
    private final ModelEffects effects;

    private final boolean enabled;
    private final double projectileSpeed, damage, radius, knockback;
    private final int cooldownTicks, initialAmmo, dawnAmmo;

    private final Map<UUID, GrenadeProjectile> inFlight = new HashMap<>();
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private BukkitTask trailTask;
    private long trailTick;
    /** Bumped by clear(): a scheduled impact beat checks it and skips after a match end. */
    private int fxGeneration;

    public GrenadeLauncher(Plugin plugin, ZombieSpawner zombies, Predicate<Player> canFire,
                           BiConsumer<Player, Component> notice, ModelManager models) {
        this.effects = new ModelEffects(plugin, models);
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.notice = notice;
        weaponKey = new NamespacedKey(plugin, "weapon");
        ammoKey = new NamespacedKey(plugin, "ammo");
        grenadeKey = new NamespacedKey(plugin, "grenade");
        shooterKey = new NamespacedKey(plugin, "shooter");
        modelKey = new NamespacedKey(plugin, "grenade_launcher");
        shellKey = new NamespacedKey(plugin, "grenade_shell");
        usePack = WeaponItems.usesPack(plugin);

        var cfg = plugin.getConfig();
        String path = "weapons.grenade-launcher.";
        enabled = cfg.getBoolean(path + "enabled", true);
        projectileSpeed = cfg.getDouble(path + "projectile-speed", 1.25);
        damage = cfg.getDouble(path + "damage", 45.0);
        radius = cfg.getDouble(path + "radius", 4.0);
        knockback = cfg.getDouble(path + "knockback", 0.8);
        cooldownTicks = cfg.getInt(path + "cooldown-ticks", 30);
        initialAmmo = cfg.getInt(path + "initial-ammo", 4);
        dawnAmmo = cfg.getInt(path + "dawn-ammo", 2);
    }

    public boolean enabled() { return enabled; }

    public ItemStack item() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        item.editMeta(meta -> {
            meta.displayName(WeaponItems.title("Grenade Launcher", WeaponItems.ORDNANCE));
            WeaponItems.model(meta, modelKey, usePack);
            meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, WEAPON_ID);
        });
        setAmmo(item, initialAmmo);
        return item;
    }

    public boolean isLauncher(ItemStack item) {
        if (item == null || item.getType() != Material.CROSSBOW || !item.hasItemMeta()) return false;
        return WEAPON_ID.equals(item.getItemMeta().getPersistentDataContainer()
                .get(weaponKey, PersistentDataType.STRING));
    }

    public void fire(Player player) {
        if (!enabled || !canFire.test(player)) return;
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!isLauncher(held)) return;
        int ammo = ammo(held);
        if (ammo <= 0) {
            notice.accept(player, WeaponItems.line("Out of ammo  " + WeaponItems.meter(0, initialAmmo),
                    NamedTextColor.RED));
            GrenadeFx.dryFire(player);
            return;
        }
        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(player.getUniqueId());
        // One right-click can arrive as two events: ignore the second silently, even at cooldown 0.
        if (last != null && last == now) return;
        if (last != null && !GrenadeRules.ready(last, now, cooldownTicks)) {
            notice.accept(player, WeaponItems.line("Reloading " + WeaponVisuals.meter(
                    (int) (now - last), cooldownTicks, 8, '|', '·'), WeaponItems.MUTED));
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

        int left = GrenadeRules.ammoAfterShot(ammo);
        setAmmo(held, left);
        player.getInventory().setItemInMainHand(held);
        lastShot.put(player.getUniqueId(), now);
        GrenadeFx.muzzle(player.getWorld(), eye, eye.getDirection());
        effects.burst("muzzle_flash", "flash", eye.clone().add(eye.getDirection().multiply(1.2))
                .subtract(0, 0.2, 0), 1f, 4);
        notice.accept(player, WeaponItems.line("Grenades " + WeaponItems.meter(left, initialAmmo),
                WeaponItems.ORDNANCE));
        startTrail();
    }

    private ItemStack shell() {
        ItemStack shell = new ItemStack(Material.SNOWBALL);
        shell.editMeta(meta -> meta.setItemModel(shellKey));
        return shell;
    }

    /** Tops up the launcher the player carries (main hand first) by {@code dawn-ammo}, never past full. */
    public void refill(Player player) {
        if (!enabled) return;
        PlayerInventory inventory = player.getInventory();
        int slot = -1;
        if (isLauncher(inventory.getItemInMainHand())) {
            slot = inventory.getHeldItemSlot();
        } else {
            for (int i = 0; i < inventory.getSize(); i++) {
                if (isLauncher(inventory.getItem(i))) { slot = i; break; }
            }
        }
        if (slot < 0) return;
        ItemStack launcher = inventory.getItem(slot);
        setAmmo(launcher, Math.min(initialAmmo, ammo(launcher) + dawnAmmo));
        inventory.setItem(slot, launcher);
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
            if (!zombies.isManaged(zombie) || zombie.getWorld() != world) continue;
            if (zombie.getLocation().distance(at) <= radius) hit.add(zombie);
        }
        for (Zombie zombie : hit) {
            double distance = zombie.getLocation().distance(at);
            Vector away = zombie.getLocation().toVector().subtract(at.toVector());
            if (away.lengthSquared() > 0) away.normalize();
            double push = GrenadeRules.knockback(knockback, distance, radius);
            // Knockback first: a lethal hit must not write velocity to a dead entity.
            zombie.setVelocity(zombie.getVelocity().add(away.multiply(push)));
            if (shooter != null) zombie.damage(damage, shooter);
            else zombie.damage(damage);
        }

        if (shooter != null && !hit.isEmpty()) GrenadeFx.confirm(shooter);
        hit.forEach(GrenadeFx::struck);

        // Debris reads as the ground the shell hit; air below the impact falls back to stone.
        Block ground = at.getBlock();
        if (ground.isEmpty()) ground = ground.getRelative(BlockFace.DOWN);
        BlockData debris = ground.isEmpty() ? Material.STONE.createBlockData() : ground.getBlockData();
        // The generation guard stops the timeline at a match end; each beat is a one-shot.
        int generation = fxGeneration;
        Location flat = at.clone();
        flat.setYaw(0);
        flat.setPitch(0);
        // The model draws the shockwave; particles only do when it could not be spawned.
        boolean modelled = effects.burst("grenade_blast", "burst", flat, (float) (radius / 4.0), 11);
        for (int beat = 0; beat <= GrenadeFx.LAST_BEAT; beat++) {
            int step = beat;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (generation == fxGeneration) GrenadeFx.impactBeat(world, at, radius, debris, step, modelled);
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
            if (drawn++ >= GrenadeFx.TRAIL_CAP) break;
            GrenadeFx.trail(grenade.snowball());
        }
    }

    /** Drops grenades whose snowball despawned or unloaded, so tracking does not grow until clear(). */
    private void prune() {
        inFlight.values().removeIf(grenade -> !grenade.snowball().isValid());
    }

    private int ammo(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return 0;
        Integer ammo = item.getItemMeta().getPersistentDataContainer()
                .get(ammoKey, PersistentDataType.INTEGER);
        return ammo == null ? 0 : ammo;
    }

    private void setAmmo(ItemStack item, int ammo) {
        item.editMeta(meta -> {
            meta.getPersistentDataContainer().set(ammoKey, PersistentDataType.INTEGER, ammo);
            meta.lore(WeaponItems.lore("Ammo", ammo, initialAmmo, WeaponItems.ORDNANCE,
                    "Right-click to lob a grenade", "Restocks at dawn"));
            WeaponItems.stage(meta, ammo, initialAmmo);
        });
    }
}
