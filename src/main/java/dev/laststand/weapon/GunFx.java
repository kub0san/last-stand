package dev.laststand.weapon;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

/** Hitscan gun cosmetics only: muzzle flash, tracer, impact and shot sounds. */
final class GunFx {
    private static final int TRACER_CAP = 28;

    private GunFx() {}

    static void shot(World world, Location eye, Vector dir, Vector end, Color tracer, float pitch) {
        Location muzzle = eye.clone().add(dir.clone().multiply(0.9)).subtract(0, 0.18, 0);
        world.spawnParticle(Particle.SMALL_FLAME, muzzle, 2, 0.03, 0.03, 0.03, 0.01);
        world.spawnParticle(Particle.SMOKE, muzzle, 2, 0.04, 0.04, 0.04, 0.01);
        Vector span = end.clone().subtract(muzzle.toVector());
        double length = span.length();
        if (length > 0.01) {
            int points = Math.min(TRACER_CAP, Math.max(1, (int) Math.ceil(length * 1.5)));
            Particle.DustOptions dust = new Particle.DustOptions(tracer, 0.55f);
            for (int i = 1; i <= points; i++) {
                Location at = muzzle.clone().add(span.clone().multiply((double) i / points));
                world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
            }
        }
        world.playSound(muzzle, Sound.ITEM_CROSSBOW_SHOOT, 0.85f, pitch);
        world.playSound(muzzle, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.35f, pitch);
    }

    static void hit(Zombie zombie) {
        zombie.getWorld().spawnParticle(Particle.CRIT, zombie.getLocation().add(0, 1.1, 0),
                4, 0.15, 0.25, 0.15, 0.15);
    }

    static void confirm(Player shooter) {
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.45f, 1.3f);
    }
}
