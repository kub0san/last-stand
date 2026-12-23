package dev.laststand.weapon;

import java.util.Random;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.util.Vector;

/**
 * Flamethrower cosmetics only: the cone spray, the loop sound and the per-zombie burn indicator.
 * No fire blocks are ever created and no damage is applied here.
 */
final class FlameFx {
    private FlameFx() {}

    // Cached dust stages: hot core -> ember -> ash as a burn runs out.
    static final Particle.DustOptions YELLOW = new Particle.DustOptions(Color.fromRGB(255, 210, 80), 1.1f);
    static final Particle.DustOptions EMBER = new Particle.DustOptions(Color.fromRGB(255, 120, 20), 1.2f);
    static final Particle.DustOptions ASH = new Particle.DustOptions(Color.fromRGB(120, 40, 20), 0.9f);

    /** Spread here is a fraction of the damage cone, so the spray reads inside where it hurts. */
    private static final double VISUAL_CONE = 0.6;

    /**
     * Samples the same cone the damage rule uses, with a lateral jitter that widens with
     * distance, so the spray looks like the hit volume instead of a straight line.
     */
    static void cone(World world, Location eye, Vector dir, double range, double spread, Random random) {
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = dir.clone().crossProduct(new Vector(1, 0, 0));
        side.normalize();
        Vector up = side.clone().crossProduct(dir).normalize();

        for (double along = 0.5; along <= range; along += 0.5) {
            double radius = Math.sqrt(random.nextDouble()) * spread * along * VISUAL_CONE;
            double angle = random.nextDouble() * Math.PI * 2;
            Location at = eye.clone()
                    .add(dir.clone().multiply(along))
                    .add(side.clone().multiply(Math.cos(angle) * radius))
                    .add(up.clone().multiply(Math.sin(angle) * radius));
            world.spawnParticle(Particle.FLAME, at, 2, 0.04, 0.04, 0.04, 0.01);
            world.spawnParticle(Particle.DUST, at, 1, 0.04, 0.04, 0.04, 0, ember(along / range));
            if (((int) (along * 2)) % 2 == 0) {
                world.spawnParticle(Particle.SMOKE, at, 1, 0.08, 0.08, 0.08, 0.01);
            }
            // Ground scorch, never fire: one smoke puff where the jet meets a solid floor.
            Block below = at.getBlock().getRelative(BlockFace.DOWN);
            if (below.getType().isSolid()) {
                world.spawnParticle(Particle.SMOKE,
                        at.getX(), below.getY() + 1.02, at.getZ(), 1, 0.1, 0.01, 0.1, 0.01);
            }
        }
    }

    /** Alternates pitch per interval and adds an ambient crackle every fourth, to the shooter only. */
    static void loopSound(Player player, Location eye, int step) {
        player.playSound(eye, Sound.ENTITY_BLAZE_SHOOT, 0.5f, step % 2 == 0 ? 1.2f : 1.5f);
        if (step % 4 == 3) player.playSound(eye, Sound.BLOCK_FIRE_AMBIENT, 0.4f, 0.8f);
    }

    /** Embers above a burning zombie; density and colour follow the burn fade (1 fresh, 0 expiring). */
    static void burn(Zombie zombie, double fade) {
        World world = zombie.getWorld();
        Location at = zombie.getLocation().add(0, zombie.getBoundingBox().getHeight() + 0.1, 0);
        int embers = 1 + (int) Math.round(3 * fade);
        world.spawnParticle(Particle.SMALL_FLAME, at, embers, 0.22, 0.12, 0.22, 0.01);
        world.spawnParticle(Particle.DUST, at, embers, 0.25, 0.15, 0.25, 0, stage(fade));
    }

    private static Particle.DustOptions ember(double heat) {
        return heat > 0.5 ? YELLOW : EMBER;
    }

    private static Particle.DustOptions stage(double fade) {
        if (fade > 0.66) return YELLOW;
        return fade > 0.33 ? EMBER : ASH;
    }
}
