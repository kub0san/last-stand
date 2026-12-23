package dev.laststand.zombie;

import com.destroystokyo.paper.entity.ai.GoalKey;
import dev.laststand.arena.Arena;
import dev.laststand.core.IdleTracker;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

public final class ZombieSpawner implements Listener {
    private final Arena arena;
    private final GoalKey<Zombie> goalKey;
    private final Map<UUID, Zombie> alive = new LinkedHashMap<>();
    private final IdleTracker idle = new IdleTracker();
    private final Map<UUID, ZombieType> types = new HashMap<>();
    private double bossScale = 1.4;
    private final Plugin plugin;
    private final List<AreaEffectCloud> clouds = new ArrayList<>();

    public void bossScale(double scale) { this.bossScale = scale; }

    public ZombieSpawner(Plugin plugin, Arena arena) {
        this.arena = arena;
        this.plugin = plugin;
        this.goalKey = GoalKey.of(Zombie.class, new NamespacedKey(plugin, "zombie_ai"));
    }

    private ZombieHooks hooks = new ZombieHooks() {
        @Override public boolean canTarget(org.bukkit.entity.Player p) { return true; }
        @Override public void hitShop(int multiplier) {}
        @Override public void onKill(org.bukkit.entity.Player killer, ZombieType type) {}
    };

    public void hooks(ZombieHooks hooks) { this.hooks = hooks; }

    public void spawn(ZombieType type, double healthMultiplier) {
        double health = type.health * healthMultiplier;
        var spawns = arena.spawns();
        var random = ThreadLocalRandom.current();
        Location at = arena.center(spawns.get(random.nextInt(spawns.size())))
                .add(random.nextDouble(-1.5, 1.5), 0, random.nextDouble(-1.5, 1.5));
        Zombie zombie = arena.world().spawn(at, Zombie.class, z -> {
            z.setAdult();
            z.setPersistent(false);
            z.setRemoveWhenFarAway(false);
            z.setShouldBurnInDay(false);
            z.setCanPickupItems(false);
            z.setCanBreakDoors(false);
            z.addScoreboardTag("laststand");
            if (z.getVehicle() != null) z.getVehicle().remove();
            z.getEquipment().clear();
            if (type == ZombieType.CLIMBER) {
                z.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
            }
            if (type == ZombieType.BOMBER) {
                z.getEquipment().setHelmet(new ItemStack(Material.CREEPER_HEAD));
            }
            if (type == ZombieType.BOSS) {
                z.getEquipment().setHelmet(new ItemStack(Material.IRON_HELMET));
                z.getEquipment().setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
                set(z, Attribute.SCALE, bossScale);
                set(z, Attribute.KNOCKBACK_RESISTANCE, 0.8);
            }
            dress(z, type);
            z.customName(Component.text(type.label));
            set(z, Attribute.MAX_HEALTH, health);
            set(z, Attribute.MOVEMENT_SPEED, type.speed);
            set(z, Attribute.FOLLOW_RANGE, 64);
            set(z, Attribute.SPAWN_REINFORCEMENTS, 0);
            z.setHealth(health);
        });
        if (zombie == null) {
            Bukkit.getLogger().warning("Could not spawn zombie at " + at + " (world unloaded or peaceful?)");
            return;
        }
        Bukkit.getMobGoals().removeAllGoals(zombie);
        idle.track(zombie.getUniqueId(), Bukkit.getCurrentTick());
        Bukkit.getMobGoals().addGoal(zombie, 1, new ZombieGoal(goalKey, zombie, type, arena, hooks, idle));
        alive.put(zombie.getUniqueId(), zombie);
        types.put(zombie.getUniqueId(), type);
    }

    private static void set(Zombie z, Attribute attribute, double value) {
        var instance = z.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    public Collection<Zombie> alive() {
        alive.values().removeIf(z -> {
            if (z.isValid()) return false;
            idle.remove(z.getUniqueId());
            types.remove(z.getUniqueId());
            return true;
        });
        return alive.values();
    }

    /** Drops a zombie the game removed itself: Entity#remove() fires no death event. */
    public void forget(Zombie zombie) {
        UUID id = zombie.getUniqueId();
        alive.remove(id);
        idle.remove(id);
        types.remove(id);
    }

    /** Vanilla looks that tell the specials apart. */
    private void dress(Zombie z, ZombieType type) {
        var gear = z.getEquipment();
        switch (type) {
            case CRAWLER -> set(z, Attribute.SCALE, 0.6);
            case ARMORED -> {
                gear.setHelmet(new ItemStack(Material.IRON_HELMET));
                gear.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
                gear.setBoots(new ItemStack(Material.IRON_BOOTS));
                set(z, Attribute.ARMOR, 14);
            }
            case SPITTER -> gear.setHelmet(new ItemStack(Material.SLIME_BLOCK));
            case BOOMER -> {
                gear.setHelmet(new ItemStack(Material.TNT));
                set(z, Attribute.SCALE, 1.25);
            }
            case TOXIC -> gear.setHelmet(new ItemStack(Material.LIME_STAINED_GLASS));
            case LONGARM -> {
                gear.setItemInMainHand(new ItemStack(Material.BONE));
                set(z, Attribute.SCALE, 1.15);
            }
            case RIOT -> {
                gear.setHelmet(new ItemStack(Material.CHAINMAIL_HELMET));
                gear.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case FLAMER -> gear.setHelmet(new ItemStack(Material.MAGMA_BLOCK));
            case ELECTRIC -> gear.setHelmet(new ItemStack(Material.SEA_LANTERN));
            case GUARDIAN -> {
                gear.setHelmet(new ItemStack(Material.GOLDEN_HELMET));
                gear.setChestplate(new ItemStack(Material.GOLDEN_CHESTPLATE));
            }
            default -> {}
        }
    }

    /** What a zombie leaves behind when killed (not when the game removes it). */
    private void deathEffect(Zombie zombie, ZombieType type) {
        Location at = zombie.getLocation();
        if (type == ZombieType.BOOMER) {
            // Next tick: exploding inside a death event re-enters damage handling.
            Bukkit.getScheduler().runTask(plugin, () ->
                    at.getWorld().createExplosion(at.clone().add(0, 1, 0), 2.2f, false, true, zombie));
        } else if (type == ZombieType.TOXIC) {
            cloud(at, 3f, 140);
        } else if (type == ZombieType.SPITTER) {
            cloud(at, 1.8f, 80);
        }
    }

    private void cloud(Location at, float radius, int ticks) {
        clouds.removeIf(c -> !c.isValid());
        clouds.add(at.getWorld().spawn(at, AreaEffectCloud.class, c -> {
            c.setRadius(radius);
            c.setDuration(ticks);
            c.setRadiusPerTick(0);
            c.setWaitTime(10);
            c.setReapplicationDelay(20);
            c.setColor(Color.LIME);
            c.addCustomEffect(new PotionEffect(PotionEffectType.POISON, 60, 1), true);
        }));
    }

    @EventHandler
    public void onSpit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball spit) || !(spit.getShooter() instanceof Zombie source)) return;
        if (!types.containsKey(source.getUniqueId()) && !source.getScoreboardTags().contains("laststand")) return;
        if (e.getHitEntity() instanceof org.bukkit.entity.Player player && hooks.canTarget(player)) {
            player.damage(3, source);
            player.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0));
        }
    }

    /** A riot shield stops arrows and bolts from the front; hit it in the back or in melee. */
    @EventHandler(ignoreCancelled = true)
    public void onShield(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Projectile shot)
                || types.get(e.getEntity().getUniqueId()) != ZombieType.RIOT) return;
        var facing = ((Zombie) e.getEntity()).getEyeLocation().getDirection().setY(0);
        var incoming = shot.getVelocity().setY(0);
        if (facing.lengthSquared() > 0 && incoming.lengthSquared() > 0
                && facing.normalize().dot(incoming.normalize()) < -0.3) {
            e.setCancelled(true);
            e.getEntity().getWorld().playSound(e.getEntity().getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1f);
        }
    }

    public ZombieType type(Zombie zombie) { return types.get(zombie.getUniqueId()); }

    /** True for zombies this spawner manages, so weapons only damage the horde. */
    public boolean isManaged(Zombie zombie) {
        UUID id = zombie.getUniqueId();
        return alive.containsKey(id) || types.containsKey(id);
    }

    /** Sends a stuck boss back to a spawn instead of deleting it. */
    public void relocate(Zombie zombie) {
        zombie.teleport(arena.center(arena.spawns().get(0)));
        idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    /** Ticks since this zombie last moved, broke a block, hit a player or hit the shop. */
    public long idleTicks(Zombie zombie) {
        return idle.idleTicks(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    public void clear() {
        alive.values().forEach(Zombie::remove);
        clouds.forEach(AreaEffectCloud::remove);
        clouds.clear();
        alive.clear();
        idle.clear();
        types.clear();
    }

    @EventHandler
    public void onCombust(EntityCombustEvent e) {
        // Paper 26.3 has no SUNBURN damage cause; sunlight ignition is the plain combust event.
        if (e instanceof EntityCombustByBlockEvent || e instanceof EntityCombustByEntityEvent) return;
        if (arena.world().isDayTime() && alive.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    /** Bomber blasts do not thin out the horde or break map decorations. */
    @EventHandler(ignoreCancelled = true)
    public void onBlast(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Zombie source && source.getScoreboardTags().contains("laststand")
                && types.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecoration(org.bukkit.event.hanging.HangingBreakEvent e) {
        if (e.getCause() == org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION
                && e.getEntity().getWorld().equals(arena.world())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (alive.remove(e.getEntity().getUniqueId()) != null) {
            idle.remove(e.getEntity().getUniqueId());
            e.getDrops().clear();
            e.setDroppedExp(0);
            ZombieType type = types.remove(e.getEntity().getUniqueId());
            var killer = e.getEntity().getKiller();
            if (type != null && killer != null) hooks.onKill(killer, type);
            if (type != null && e.getEntity() instanceof Zombie dead) deathEffect(dead, type);
        }
    }
}
