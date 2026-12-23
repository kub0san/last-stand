package dev.laststand.weapon;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.util.Vector;

/**
 * Grenade launcher cosmetics only: muzzle, in-flight trail and the impact beat timeline.
 * Nothing here touches damage, radius or knockback, so a cosmetic failure cannot undo a shot.
 * Emission counts sit next to the palette so a full wave can be tuned in one place.
 */
final class GrenadeFx {
    private GrenadeFx() {}

    // One cached palette per weapon identity: no allocation per tick.
    static final Particle.DustOptions ORANGE = new Particle.DustOptions(Color.fromRGB(255, 140, 40), 1.2f);
    static final Particle.DustOptions GUNMETAL = new Particle.DustOptions(Color.fromRGB(90, 96, 105), 1.0f);

    static final int MUZZLE_SMOKE = 6;
    static final int MUZZLE_FLAME = 3;
    static final int TRAIL_CAP = 8; // never trail more than this many grenades at once

    /** The flash just past the eye, so the shell seems to leave the barrel. */
    static void muzzle(World world, Location eye, Vector direction) {
        Location at = eye.clone().add(direction.clone().multiply(0.6));
        world.spawnParticle(Particle.SMOKE, at, MUZZLE_SMOKE, 0.1, 0.1, 0.1, 0.02);
        world.spawnParticle(Particle.FLAME, at, MUZZLE_FLAME, 0.06, 0.06, 0.06, 0.01);
        world.spawnParticle(Particle.DUST, at, 2, 0.08, 0.08, 0.08, GUNMETAL);
        world.playSound(at, Sound.ITEM_CROSSBOW_SHOOT, 0.8f, 0.8f);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.6f, 1.3f);
    }

    /** One grenade's slice of the trail: a thin smoke ribbon with a hot core. */
    static void trail(World world, Location at) {
        world.spawnParticle(Particle.SMOKE, at, 1, 0.01, 0.01, 0.01, 0.0);
        world.spawnParticle(Particle.END_ROD, at, 1, 0.02, 0.02, 0.02, 0.0);
    }

    /**
     * One beat of the four-tick impact timeline: 0 flash, 1-3 the ground ring growing
     * 1 -> 4 blocks, 4 the fade. {@code debris} is the block under the hit.
     */
    static void impactBeat(World world, Location at, BlockData debris, int beat) {
        switch (beat) {
            case 0 -> {
                world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
                world.spawnParticle(Particle.LARGE_SMOKE, at, 10, 0.6, 0.4, 0.6, 0.03);
                blastSound(world, at);
            }
            case 1 -> ring(world, at, 1.5, 12);
            case 2 -> {
                ring(world, at, 3.0, 20);
                world.spawnParticle(Particle.LARGE_SMOKE, at, 8, 0.5, 0.8, 0.5, 0.02);
            }
            case 3 -> {
                ring(world, at, 4.0, 24);
                world.spawnParticle(Particle.BLOCK, at, 14, 0.8, 0.3, 0.8, 0, debris);
            }
            default -> world.spawnParticle(Particle.DUST, at, 6, 0.9, 0.2, 0.9, GUNMETAL);
        }
    }

    /** A flat ring of dust on the ground plane, one particle per point. */
    private static void ring(World world, Location center, double radius, int points) {
        for (int i = 0; i < points; i++) {
            double angle = 2 * Math.PI * i / points;
            world.spawnParticle(Particle.DUST,
                    center.getX() + Math.cos(angle) * radius, center.getY() + 0.05,
                    center.getZ() + Math.sin(angle) * radius,
                    1, 0, 0, 0, 0, ORANGE);
        }
    }

    /** Two explosion layers: a low boom and a high crack, positional so nearby players hear both. */
    private static void blastSound(World world, Location at) {
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.8f);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 0.8f, 1.4f);
    }
}
