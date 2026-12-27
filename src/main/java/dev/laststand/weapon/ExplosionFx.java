package dev.laststand.weapon;

import dev.laststand.core.WeaponVisuals;
import dev.laststand.weapon.effect.WeaponStyles;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

/**
 * Shared explosive look for every launcher: one palette, one timeline, one sound. Beats run from
 * 0 (flash, fireball, shockwave start) through fire columns and embers to lingering smoke.
 */
final class ExplosionFx {
    private ExplosionFx() {}

    static final int TRAIL_CAP = 8;
    static final int LAST_BEAT = 13;
    private static final int RING_BEATS = 7;

    private static final Particle.DustTransition WAVE = new Particle.DustTransition(
            WeaponStyles.EXPLOSION.core(), WeaponStyles.EXPLOSION.edge(), 1.35f);
    private static final Particle.DustTransition EMBER = new Particle.DustTransition(
            WeaponStyles.EXPLOSION.mid(), WeaponStyles.EXPLOSION.smoke(), 0.85f);
    private static final Particle.DustTransition CORE = new Particle.DustTransition(
            WeaponStyles.EXPLOSION.core(), WeaponStyles.EXPLOSION.mid(), 1.1f);

    /** A glowing ribbon: shared by both launchers' shells in flight. */
    static void trail(Snowball shell) {
        if (shell.getTicksLived() < 3) return; // not in the shooter's face
        World world = shell.getWorld();
        Location head = shell.getLocation();
        Vector velocity = shell.getVelocity();
        for (int i = 0; i < 5; i++) {
            Location at = head.clone().subtract(velocity.clone().multiply(i * 0.42));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0, i < 2 ? CORE : EMBER);
        }
        world.spawnParticle(Particle.SMOKE, head, 1, 0, 0, 0, 0);
        if (shell.getTicksLived() % 4 == 0) {
            world.spawnParticle(Particle.SMALL_FLAME, head, 1, 0.02, 0.02, 0.02, 0);
        }
    }

    static void struck(Zombie zombie) {
        Location at = zombie.getLocation().add(0, 1.2, 0);
        zombie.getWorld().spawnParticle(Particle.CRIT, at, 5, 0.2, 0.3, 0.2, 0.2);
        zombie.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 4, 0.25, 0.35, 0.25, 0.05, EMBER);
    }

    /** One beat of the shared explosive timeline. */
    static void impactBeat(WeaponVfx vfx, World world, Location at, double radius, BlockData debris,
                           int beat, boolean modelled) {
        if (beat == 0) {
            Location center = at.clone().add(0, 0.45, 0);
            world.spawnParticle(Particle.FLASH, center, 1, Color.fromRGB(WeaponStyles.EXPLOSION.coreRgb()));
            world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
            vfx.sound(WeaponStyles.EXPLOSION.fireSound(), WeaponStyles.EXPLOSION.fireFallback(), at,
                    WeaponStyles.EXPLOSION.fireVolume(), WeaponStyles.EXPLOSION.firePitch());
            world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST_FAR, 2f, 0.6f);
            world.spawnParticle(Particle.BLOCK, at, 40, radius * 0.35, 0.25, radius * 0.35, 0.15, debris);
            // White-hot fireball shell.
            for (int i = 0; i < 28; i++) {
                double rise = 1 - 2 * (i + 0.5) / 28;
                double around = Math.sqrt(Math.max(0, 1 - rise * rise));
                double angle = i * 2.399963;
                double r = radius * 0.36;
                Location p = at.clone().add(Math.cos(angle) * around * r, 0.45 + rise * r * 0.8,
                        Math.sin(angle) * around * r);
                world.spawnParticle(Particle.FLAME, p, 1, 0.05, 0.05, 0.05, 0.01);
                if (i % 2 == 0) {
                    world.spawnParticle(Particle.DUST_COLOR_TRANSITION, p, 1, 0.06, 0.06, 0.06, 0.02, CORE);
                }
            }
            ring(world, at, radius * 0.28, 22, 0.12, WAVE);
            ring(world, at, radius * 0.2, 14, 0.4, CORE);
        }
        if (beat >= 1 && beat <= RING_BEATS) {
            double eased = WeaponVisuals.easeOut((double) beat / RING_BEATS);
            double r = radius * eased;
            // Emit the shockwave ring for everyone; the BetterModel effect is additive, so late
            // viewers still get the particle ring instead of a half-invisible explosion.
            ring(world, at, r, 18 + beat * 2, 0.1, WAVE);
            // A second, higher wave lags the ground ring.
            if (beat >= 2) ring(world, at, r * 0.72, 14 + beat, 0.35, CORE);
            if (beat <= 3) {
                // Vertical fire columns pushed out around the blast.
                for (int i = 0; i < 10; i++) {
                    double angle = Math.TAU * i / 10 + beat * 0.18;
                    Location base = at.clone().add(Math.cos(angle) * radius * 0.42, 0.25,
                            Math.sin(angle) * radius * 0.42);
                    world.spawnParticle(Particle.FLAME, base, 2, 0.1, 0.35 + 0.12 * beat, 0.1, 0.02);
                    if (i % 2 == 0) {
                        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, base.clone().add(0, 0.3, 0),
                                1, 0.08, 0.25, 0.08, 0.02, EMBER);
                    }
                }
            }
        }
        if (beat >= 2 && beat <= 9) {
            // Embers shower outward and fall.
            double spread = radius * (0.3 + beat * 0.055);
            for (int i = 0; i < 10; i++) {
                double angle = i * 2.399963 + beat * 0.7;
                double r = spread * (0.35 + ((i * 37) % 100) / 150.0);
                Location p = at.clone().add(Math.cos(angle) * r, 0.35 + ((i * 13) % 5) * 0.2 + beat * 0.04,
                        Math.sin(angle) * r);
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, p, 1, 0.04, 0.04, 0.04, 0.01, EMBER);
            }
        }
        if (beat == 4 || beat == 7 || beat == 10 || beat == LAST_BEAT) {
            double smokeRadius = radius * (0.35 + 0.05 * beat);
            Location smokeAt = at.clone().add(0, 0.35 + beat * 0.08, 0);
            world.spawnParticle(Particle.LARGE_SMOKE, smokeAt, 10, smokeRadius * 0.55, 0.28,
                    smokeRadius * 0.55, 0.02);
            world.spawnParticle(Particle.SMOKE, smokeAt, 8, smokeRadius * 0.45, 0.2, smokeRadius * 0.45, 0.015);
        }
        if (beat == 4) world.playSound(at, Sound.BLOCK_GRAVEL_BREAK, 1f, 0.6f);
    }

    private static void ring(World world, Location at, double radius, int points, double y,
                             Particle.DustTransition dust) {
        for (int i = 0; i < points; i++) {
            double angle = Math.TAU * i / points;
            Location p = at.clone().add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, p, 1, 0.02, 0.02, 0.02, 0.01, dust);
            if (i % 4 == 0) {
                world.spawnParticle(Particle.SMALL_FLAME, p.clone().add(0, 0.08, 0), 1, 0.02, 0.02, 0.02, 0);
            }
        }
    }
}
