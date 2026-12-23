package dev.laststand.weapon;

import dev.laststand.core.GrenadeRules;
import dev.laststand.zombie.ZombieSpawner;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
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
    private final NamespacedKey weaponKey, ammoKey, grenadeKey, shooterKey, modelKey;
    private final Plugin plugin;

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
                           BiConsumer<Player, Component> notice) {
        this.plugin = plugin;
        this.zombies = zombies;
        this.canFire = canFire;
        this.notice = notice;
        weaponKey = new NamespacedKey(plugin, "weapon");
        ammoKey = new NamespacedKey(plugin, "ammo");
        grenadeKey = new NamespacedKey(plugin, "grenade");
        shooterKey = new NamespacedKey(plugin, "shooter");
        modelKey = new NamespacedKey(plugin, "grenade_launcher");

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
            meta.displayName(Component.text("Grenade Launcher"));
            meta.setEnchantmentGlintOverride(true);
            meta.setItemModel(modelKey);
        });
        setAmmo(item, initialAmmo);
        item.editMeta(meta -> meta.getPersistentDataContainer()
                .set(weaponKey, PersistentDataType.STRING, WEAPON_ID));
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
            notice.accept(player, Component.text("Out of ammo"));
            return;
        }
        long now = Bukkit.getCurrentTick();
        Long last = lastShot.get(player.getUniqueId());
        // Same tick as the last shot is always refused: one right-click can arrive as two events
        // and cooldown-ticks may be 0.
        if (last != null && (last == now || !GrenadeRules.ready(last, now, cooldownTicks))) {
            notice.accept(player, Component.text("Reloading..."));
            return;
        }
        prune();

        Location eye = player.getEyeLocation();
        Snowball grenade = player.getWorld().spawn(eye, Snowball.class);
        grenade.setShooter(player);
        grenade.setVelocity(eye.getDirection().multiply(projectileSpeed));
        var data = grenade.getPersistentDataContainer();
        data.set(grenadeKey, PersistentDataType.BYTE, (byte) 1);
        data.set(shooterKey, PersistentDataType.STRING, player.getUniqueId().toString());
        inFlight.put(grenade.getUniqueId(), new GrenadeProjectile(grenade, player.getUniqueId()));

        setAmmo(held, GrenadeRules.ammoAfterShot(ammo));
        player.getInventory().setItemInMainHand(held);
        lastShot.put(player.getUniqueId(), now);
        GrenadeFx.muzzle(player.getWorld(), eye, eye.getDirection());
        startTrail();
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

        // Debris reads as the ground the shell hit; air below the impact falls back to stone.
        Block ground = at.getBlock();
        if (ground.isEmpty()) ground = ground.getRelative(BlockFace.DOWN);
        BlockData debris = ground.isEmpty() ? Material.STONE.createBlockData() : ground.getBlockData();
        // A short beat timeline (flash, ring 1 -> 4, debris, fade). The generation guard stops it
        // at a match end; each beat is a one-shot, so nothing is left tracked.
        int generation = fxGeneration;
        for (int beat = 0; beat <= 4; beat++) {
            int step = beat;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (generation == fxGeneration) GrenadeFx.impactBeat(world, at, debris, step);
            }, beat);
        }
    }

    /** Removes every grenade still in flight and forgets cooldowns (match end / plugin disable). */
    public void clear() {
        fxGeneration++;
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
            Snowball snowball = grenade.snowball();
            GrenadeFx.trail(snowball.getWorld(), snowball.getLocation().add(0, 0.1, 0));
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
            meta.lore(List.of(Component.text("Ammo: " + ammo), Component.text("Right-click to fire")));
        });
    }
}
