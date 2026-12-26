package dev.laststand.zombie;

import java.util.Comparator;
import java.util.function.Predicate;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** One per zombie: the active power of the special types. Timing uses server ticks. */
final class Abilities {
    private final Zombie zombie;
    private final ZombieType type;
    private final ZombieVisuals visuals;
    private long next, windup;
    private Player aim;

    Abilities(Zombie zombie, ZombieType type, ZombieVisuals visuals) {
        this.zombie = zombie;
        this.type = type;
        this.visuals = visuals;
        this.next = Bukkit.getCurrentTick() + 60; // never act the moment it spawns
    }

    /** @return true while the zombie must hold still */
    boolean tick(long now, Predicate<Player> attackable, Location goal) {
        if (windup > 0) {
            if (now < windup) {
                if (aim != null) zombie.lookAt(aim);
                return true;
            }
            windup = 0;
            if (aim != null && attackable.test(aim) && zombie.hasLineOfSight(aim)) release(aim);
            return false;
        }
        if (now < next) return false;
        switch (type) {
            case SPITTER -> { return aimAt(now, attackable, 14, 80, 10); }
            case ELECTRIC -> { return aimAt(now, attackable, 8, 120, 20); }
            case FLAMER -> { return aimAt(now, attackable, 5, 60, 15); }
            case CRAWLER -> leap(now, goal);
            case GUARDIAN -> protect(now);
            default -> next = Long.MAX_VALUE;
        }
        return false;
    }

    private boolean aimAt(long now, Predicate<Player> attackable, double range, int cooldown, int warning) {
        aim = zombie.getWorld().getPlayers().stream()
                .filter(attackable)
                .filter(p -> p.getLocation().distanceSquared(zombie.getLocation()) <= range * range)
                .filter(zombie::hasLineOfSight)
                .min(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(zombie.getLocation())))
                .orElse(null);
        if (aim == null) {
            next = now + 20;
            return false;
        }
        next = now + cooldown;
        windup = now + warning;
        visuals.action(zombie.getUniqueId(), "windup", warning);
        zombie.getPathfinder().stopPathfinding();
        zombie.getWorld().playSound(zombie.getLocation(), Sound.ENTITY_CREEPER_PRIMED, 0.8f, 1.6f);
        return true;
    }

    private void release(Player target) {
        visuals.action(zombie.getUniqueId(), "release", 8);
        Location from = zombie.getEyeLocation();
        Vector to = target.getEyeLocation().toVector().subtract(from.toVector());
        double distance = to.length();
        if (distance < 0.1) return;
        switch (type) {
            case SPITTER -> {
                Vector velocity = to.normalize().multiply(1.1).add(new Vector(0, distance * 0.015, 0));
                Snowball spit = zombie.launchProjectile(Snowball.class, velocity);
                spit.setItem(new ItemStack(Material.SLIME_BALL));
                zombie.getWorld().playSound(from, Sound.ENTITY_LLAMA_SPIT, 1f, 0.8f);
            }
            case ELECTRIC -> {
                Vector step = to.clone().normalize().multiply(0.4);
                Location point = from.clone();
                for (double d = 0; d < distance; d += 0.4) {
                    zombie.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, point.add(step), 2, 0, 0, 0, 0);
                }
                zombie.getWorld().playSound(from, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 0.6f, 1.8f);
                target.damage(3, zombie);
                target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 1));
            }
            case FLAMER -> {
                Vector step = to.clone().normalize().multiply(0.4);
                Location point = from.clone();
                for (double d = 0; d < distance; d += 0.4) {
                    zombie.getWorld().spawnParticle(Particle.FLAME, point.add(step), 5, 0.15, 0.15, 0.15, 0.01);
                }
                zombie.getWorld().playSound(from, Sound.ENTITY_BLAZE_SHOOT, 1f, 0.8f);
                target.damage(2, zombie);
                target.setFireTicks(60);
            }
            default -> {}
        }
    }

    private void leap(long now, Location goal) {
        next = now + 20;
        Vector to = goal.toVector().subtract(zombie.getLocation().toVector()).setY(0);
        double distance = to.length();
        if (distance < 3 || distance > 9 || !zombie.isOnGround()) return;
        next = now + 80;
        zombie.setVelocity(to.normalize().multiply(0.7).setY(0.48));
        visuals.action(zombie.getUniqueId(), "leap", 16);
    }

    private void protect(long now) {
        next = now + 40;
        visuals.action(zombie.getUniqueId(), "pulse", 20);
        for (Entity near : zombie.getNearbyEntities(6, 3, 6)) {
            if (!(near instanceof Zombie ally)) continue;
            ally.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, 60, 0));
            var max = ally.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
            if (max != null) ally.setHealth(Math.min(max.getValue(), ally.getHealth() + 2));
            ally.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, ally.getLocation().add(0, 1.8, 0), 4, 0.3, 0.3, 0.3, 0);
        }
    }
}
