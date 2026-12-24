package dev.laststand.weapon;

import dev.laststand.core.WeaponVisuals;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

/**
 * Grenade launcher cosmetics only. One palette (amber into smoke), one idea per beat:
 * flash, shockwave, debris, smoke. All tuning numbers live here.
 */
final class GrenadeFx {
    private GrenadeFx() {}

    static final int TRAIL_CAP = 8;
    static final int LAST_BEAT = 10;
    private static final int RING_BEATS = 6;

    private static final Particle.DustTransition WAVE = new Particle.DustTransition(
            Color.fromRGB(255, 190, 70), Color.fromRGB(120, 60, 30), 1.3f);
    private static final Particle.DustTransition TRACER = new Particle.DustTransition(
            Color.fromRGB(255, 150, 40), Color.fromRGB(90, 96, 105), 0.8f);

    static void muzzle(World world, Location eye, Vector direction) {
        Vector aim = direction.clone().normalize();
        Location at = eye.clone().add(aim.clone().multiply(0.9)).subtract(0, 0.2, 0);
        for (int i = 0; i < 5; i++) {
            Vector v = aim.clone().add(Vector.getRandom().subtract(new Vector(0.5, 0.5, 0.5)).multiply(0.5));
            world.spawnParticle(Particle.SMOKE, at, 0, v.getX(), v.getY(), v.getZ(), 0.18);
        }
        world.spawnParticle(Particle.SMALL_FLAME, at, 4, 0.05, 0.05, 0.05, 0.02);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.9f, 0.6f);   // thump
        world.playSound(at, Sound.ITEM_CROSSBOW_SHOOT, 0.8f, 0.6f);            // mechanism
        world.playSound(at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.5f, 1.4f);      // clack
    }

    static void dryFire(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.2f);
    }

    /** A continuous ribbon: back-fill along the velocity since the last draw. */
    static void trail(Snowball shell) {
        if (shell.getTicksLived() < 3) return; // not in the shooter's face
        World world = shell.getWorld();
        Location head = shell.getLocation();
        Vector velocity = shell.getVelocity();
        for (int i = 0; i < 4; i++) {
            Location at = head.clone().subtract(velocity.clone().multiply(i * 0.5));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0, TRACER);
        }
        world.spawnParticle(Particle.SMOKE, head, 1, 0, 0, 0, 0);
    }

    /** Hit marker heard by the shooter only. */
    static void confirm(Player shooter) {
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.6f, 0.7f);
    }

    static void struck(Zombie zombie) {
        zombie.getWorld().spawnParticle(Particle.CRIT, zombie.getLocation().add(0, 1.2, 0), 5, 0.2, 0.3, 0.2, 0.2);
    }

    static void impactBeat(World world, Location at, double radius, BlockData debris, int beat,
                           boolean modelled) {
        if (beat == 0) {
            world.spawnParticle(Particle.FLASH, at.clone().add(0, 0.3, 0), 1, Color.fromRGB(255, 180, 80));
            world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
            world.spawnParticle(Particle.BLOCK, at, 24, 0.6, 0.2, 0.6, 0, debris);
            world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.75f);
            world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST_FAR, 2f, 0.6f); // carries further
        }
        if (!modelled && beat >= 1 && beat <= RING_BEATS) {
            double r = radius * WeaponVisuals.easeOut((double) beat / RING_BEATS);
            int points = 14 + beat * 3;
            for (int i = 0; i < points; i++) {
                double angle = 2 * Math.PI * i / points;
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at.getX() + Math.cos(angle) * r,
                        at.getY() + 0.15, at.getZ() + Math.sin(angle) * r, 1, 0, 0, 0, 0, WAVE);
            }
        }
        if (beat == 2) {
            for (int i = 0; i < 14; i++) {
                double angle = 2 * Math.PI * i / 14;
                world.spawnParticle(Particle.FLAME, at, 0, Math.cos(angle), 0.35, Math.sin(angle), 0.25);
            }
        }
        if (beat == 4) world.playSound(at, Sound.BLOCK_GRAVEL_BREAK, 1f, 0.6f);
        if (beat == 4 || beat == 7 || beat == LAST_BEAT) {
            world.spawnParticle(Particle.LARGE_SMOKE, at.clone().add(0, beat * 0.12, 0), 6, 0.6, 0.3, 0.6, 0.02);
        }
    }
}
