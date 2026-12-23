package dev.laststand.zombie;

import com.destroystokyo.paper.entity.ai.GoalKey;
import dev.laststand.arena.Arena;
import dev.laststand.core.IdleTracker;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Zombie;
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

    public ZombieSpawner(Plugin plugin, Arena arena) {
        this.arena = arena;
        this.goalKey = GoalKey.of(Zombie.class, new NamespacedKey(plugin, "zombie_ai"));
    }

    private ZombieHooks hooks = new ZombieHooks() {
        @Override public boolean canTarget(org.bukkit.entity.Player p) { return true; }
        @Override public void hitShop() {}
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
            if (z.getVehicle() != null) z.getVehicle().remove();
            z.getEquipment().clear();
            if (type == ZombieType.CLIMBER) {
                z.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
            }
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
    }

    private static void set(Zombie z, Attribute attribute, double value) {
        var instance = z.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    public Collection<Zombie> alive() {
        alive.values().removeIf(z -> {
            if (z.isValid()) return false;
            idle.remove(z.getUniqueId());
            return true;
        });
        return alive.values();
    }

    /** Ticks since this zombie last moved, broke a block, hit a player or hit the shop. */
    public long idleTicks(Zombie zombie) {
        return idle.idleTicks(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    public void clear() {
        alive.values().forEach(Zombie::remove);
        alive.clear();
        idle.clear();
    }

    @EventHandler
    public void onCombust(EntityCombustEvent e) {
        // Paper 26.3 has no SUNBURN damage cause; sunlight ignition is the plain combust event.
        if (e instanceof EntityCombustByBlockEvent || e instanceof EntityCombustByEntityEvent) return;
        if (arena.world().isDayTime() && alive.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (alive.remove(e.getEntity().getUniqueId()) != null) {
            idle.remove(e.getEntity().getUniqueId());
            e.getDrops().clear();
            e.setDroppedExp(0);
        }
    }
}
