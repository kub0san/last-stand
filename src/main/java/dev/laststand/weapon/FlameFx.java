package dev.laststand.weapon;

import dev.laststand.weapon.effect.WeaponStyles;
import java.util.Random;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** Flamethrower cosmetics only: a moving jet (hot core, ember shell, smoke tip), sounds and burns. */
final class FlameFx {
    private FlameFx() {}

    private static final Particle.DustTransition HOT = new Particle.DustTransition(
            WeaponStyles.FLAME.core(), WeaponStyles.FLAME.mid(), 1.1f);
    private static final Particle.DustTransition COOLING = new Particle.DustTransition(
            WeaponStyles.FLAME.mid(), WeaponStyles.FLAME.smoke(), 1.0f);

    /** The spray reads inside the damage cone, not beyond it. */
    private static final double VISUAL_CONE = 0.6;
    /** Vanilla flame drag makes a particle travel about 14x its start speed in its short life. */
    private static final double TRAVEL = 14.0;

    /** Length in blocks of the flame_jet model at scale 1. */
    static final double MODEL_LENGTH = 7.0;

    /** Just ahead of the right hand, aimed like the player. */
    static Location nozzle(Player player) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection();
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(dir).normalize();
        return eye.clone().add(dir.clone().multiply(0.9)).add(side.multiply(0.25)).subtract(up.multiply(0.25));
    }

    /** How far the jet reaches before the first block, at most {@code range}. */
    static double reach(Player player, double range) {
        Location eye = player.getEyeLocation();
        RayTraceResult hit = player.getWorld().rayTraceBlocks(eye, eye.getDirection(), range,
                FluidCollisionMode.NEVER, true);
        return hit == null ? range : Math.max(1, hit.getHitPosition().distance(eye.toVector()));
    }

    /** Called every tick of a burst. With the model showing, particles are only accents. */
    static void jet(Player player, double range, double spread, int age, Random random, boolean modelled,
                    WeaponVfx vfx) {
        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Vector side = dir.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 1e-6) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(dir).normalize();
        Location nozzle = nozzle(player);
        double speed = range / TRAVEL;

        // Always run the full particle set: the BetterModel effect is additive, so late viewers
        // (who never saw the model spawned) still get the complete visual instead of a thin one.
        for (int i = 0; i < 6; i++) {
            double cone = spread * VISUAL_CONE * (i < 2 ? 0.25 : 1.0); // two core streaks, four outer
            Vector v = direction(dir, side, up, cone, random);
            world.spawnParticle(i < 2 ? Particle.SMALL_FLAME : Particle.FLAME, nozzle, 0,
                    v.getX(), v.getY(), v.getZ(), speed * (0.75 + random.nextDouble() * 0.35));
        }
        for (int i = 0; i < 3; i++) {
            double along = 1 + random.nextDouble() * Math.max(0, range - 1);
            Location at = eye.clone().add(direction(dir, side, up, spread * VISUAL_CONE, random).multiply(along));
            world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0,
                    along < range * 0.5 ? HOT : COOLING);
        }
        if (age % 3 == 0) {
            Location tip = eye.clone().add(dir.clone().multiply(range * 0.85));
            world.spawnParticle(Particle.SMOKE, tip, 3, 0.4, 0.3, 0.4, 0.02);
        }
        if (age % 4 == 0) scorch(world, eye, dir, range);
        // A one-second loop retriggered every second; the crackle overlays it.
        if (age % 20 == 0) vfx.sound(WeaponStyles.FLAME.ambientSound(), "block.fire.ambient", nozzle,
                WeaponStyles.FLAME.ambientVolume(), WeaponStyles.FLAME.ambientPitch());
        if (age % 14 == 7) world.playSound(nozzle, Sound.BLOCK_CAMPFIRE_CRACKLE, 0.7f, 0.8f);
    }

    private static Vector direction(Vector dir, Vector side, Vector up, double cone, Random random) {
        double radius = Math.sqrt(random.nextDouble()) * cone;
        double angle = random.nextDouble() * Math.PI * 2;
        return dir.clone().add(side.clone().multiply(Math.cos(angle) * radius))
                .add(up.clone().multiply(Math.sin(angle) * radius));
    }

    /** Embers and smoke where the jet meets the map. Never places fire. */
    private static void scorch(World world, Location eye, Vector dir, double range) {
        RayTraceResult hit = world.rayTraceBlocks(eye, dir, range, FluidCollisionMode.NEVER, true);
        if (hit == null) return;
        Location at = hit.getHitPosition().toLocation(world).subtract(dir.clone().multiply(0.15));
        world.spawnParticle(Particle.SMOKE, at, 3, 0.25, 0.05, 0.25, 0.01);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 4, 0.3, 0.1, 0.3, 0, COOLING);
    }

    static void sputter(Player player) {
        Location eye = player.getEyeLocation();
        player.getWorld().spawnParticle(Particle.SMOKE,
                eye.add(eye.getDirection()).subtract(0, 0.25, 0), 4, 0.08, 0.08, 0.08, 0.01);
        player.getWorld().playSound(eye, Sound.BLOCK_FIRE_EXTINGUISH, 0.35f, 1.4f);
    }

    static void struck(Zombie zombie) {
        Location at = zombie.getLocation().add(0, 1, 0);
        zombie.getWorld().spawnParticle(Particle.LAVA, at, 1);
        zombie.getWorld().spawnParticle(Particle.FLAME, at, 8, 0.35, 0.25, 0.35, 0.01);
    }

    /** Burn indicator above the head and around the body, thinning from flame to smoke as fade goes 1 -> 0. */
    static void burn(Zombie zombie, double fade) {
        World world = zombie.getWorld();
        Location at = zombie.getLocation().add(0, zombie.getHeight() + 0.15, 0);
        world.spawnParticle(Particle.SMALL_FLAME, at, 1 + (int) Math.round(3 * fade), 0.18, 0.1, 0.18, 0.01);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at.clone().subtract(0, 0.7, 0),
                2, 0.25, 0.4, 0.25, 0, fade > 0.5 ? HOT : COOLING);
        if (fade <= 0.33) world.spawnParticle(Particle.SMOKE, at, 2, 0.15, 0.1, 0.15, 0.01);
        // Body-level flames so the burn reads on the zombie, not just above its head.
        Location center = zombie.getLocation().add(0, zombie.getHeight() * 0.5, 0);
        double width = zombie.getWidth();
        world.spawnParticle(Particle.FLAME, center, 2, width * 0.45, 0.35, width * 0.45, 0.01);
        world.spawnParticle(Particle.FLAME, center.clone().subtract(width * 0.3, 0, 0), 1,
                width * 0.2, 0.2, width * 0.2, 0);
        world.spawnParticle(Particle.FLAME, center.clone().add(width * 0.3, 0, 0), 1,
                width * 0.2, 0.2, width * 0.2, 0);
    }
}
