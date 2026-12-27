package dev.laststand.utility;

import dev.laststand.core.UtilityType;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.util.Vector;

/** Particle and sound feedback for utilities. The deployable models are optional; these never are. */
final class UtilityVfx {
    private static final Particle.DustOptions AMBER = new Particle.DustOptions(Color.fromRGB(255, 176, 48), 1.0f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(255, 244, 190), 1.1f);
    private static final Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(255, 55, 45), 0.9f);
    private static final Particle.DustOptions STEEL = new Particle.DustOptions(Color.fromRGB(120, 135, 150), 0.9f);

    private UtilityVfx() {}

    static void deploy(World world, Location at, UtilityType type) {
        world.spawnParticle(Particle.SMOKE, at.clone().add(0, 0.2, 0), 10, 0.3, 0.1, 0.3, 0.015);
        world.spawnParticle(Particle.CLOUD, at.clone().add(0, 0.15, 0), 6, 0.3, 0.05, 0.3, 0.01);
        switch (type) {
            case SENTRY_GUN -> {
                world.spawnParticle(Particle.DUST, at.clone().add(0, 0.9, 0), 16, 0.35, 0.35, 0.35, 0, AMBER);
                world.playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.55f, 1.4f);
                world.playSound(at, Sound.BLOCK_DISPENSER_DISPENSE, 0.5f, 1.6f);
            }
            case TRIPMINE -> {
                world.spawnParticle(Particle.DUST, at.clone().add(0, 0.15, 0), 12, 0.35, 0.05, 0.35, 0, RED);
                world.playSound(at, Sound.BLOCK_STONE_PLACE, 0.8f, 1.25f);
                world.playSound(at, Sound.BLOCK_TRIPWIRE_ATTACH, 1.0f, 1.0f);
            }
            case FLOODLIGHT -> {
                world.spawnParticle(Particle.DUST, at.clone().add(0, 1.7, 0), 20, 0.25, 0.25, 0.25, 0, PALE);
                world.spawnParticle(Particle.GLOW, at.clone().add(0, 1.7, 0), 8, 0.25, 0.2, 0.25, 0);
                world.playSound(at, Sound.BLOCK_LANTERN_PLACE, 0.9f, 1.2f);
                world.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.35f, 1.7f);
            }
        }
    }

    static void armed(World world, Location at) {
        world.spawnParticle(Particle.DUST, at.clone().add(0, 0.2, 0), 6, 0.22, 0.03, 0.22, 0, RED);
        world.playSound(at, Sound.BLOCK_TRIPWIRE_CLICK_ON, 0.55f, 1.5f);
    }

    /** A short, bright slug from the turret muzzle to the zombie's chest. */
    static void sentryShot(World world, Location muzzle, Location target) {
        Vector span = target.toVector().subtract(muzzle.toVector());
        double length = span.length();
        if (length < 0.05) return;
        Vector step = span.clone().multiply(1.0 / length);
        int points = Math.min(24, Math.max(3, (int) Math.ceil(length / 0.8)));
        for (int i = 0; i <= points; i++) {
            Location at = muzzle.clone().add(step.clone().multiply(length * i / points));
            world.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, i < 2 ? PALE : AMBER);
        }
        world.spawnParticle(Particle.SMALL_FLAME, muzzle, 2, 0.02, 0.02, 0.02, 0.005);
        world.spawnParticle(Particle.SMOKE, muzzle, 2, 0.03, 0.03, 0.03, 0.005);
        world.spawnParticle(Particle.CRIT, target, 3, 0.12, 0.18, 0.12, 0.1);
        world.playSound(muzzle, Sound.BLOCK_DISPENSER_LAUNCH, 0.5f, 1.9f);
        world.playSound(muzzle, Sound.ENTITY_IRON_GOLEM_ATTACK, 0.45f, 1.8f);
    }

    static void floodPulse(World world, Location lamp, int phase) {
        double angle = phase * 0.55;
        for (int i = 0; i < 4; i++) {
            double a = angle + i * Math.PI / 2;
            Location at = lamp.clone().add(Math.cos(a) * 0.22, 0.05, Math.sin(a) * 0.22);
            world.spawnParticle(Particle.DUST, at, 1, 0.05, 0.05, 0.05, 0, PALE);
            if (i % 2 == 0) world.spawnParticle(Particle.GLOW, at, 1, 0.02, 0.02, 0.02, 0);
        }
    }

    /** Tripmine blast: flash, expanding steel ring, embers and a low, sharp bang. */
    static void tripBlast(World world, Location at, double radius) {
        Location centre = at.clone().add(0, 0.35, 0);
        world.spawnParticle(Particle.FLASH, centre, 2, 0, 0, 0, 0, Color.fromRGB(255, 198, 110));
        world.spawnParticle(Particle.EXPLOSION_EMITTER, centre, 1);
        world.spawnParticle(Particle.EXPLOSION, centre, 1);
        world.spawnParticle(Particle.LARGE_SMOKE, centre, 14, radius * 0.28, 0.3, radius * 0.28, 0.02);
        world.spawnParticle(Particle.SMOKE, centre, 18, radius * 0.32, 0.2, radius * 0.32, 0.025);
        for (int ring = 0; ring < 3; ring++) {
            double r = radius * (0.3 + ring * 0.3);
            int points = 18 + ring * 8;
            for (int i = 0; i < points; i++) {
                double a = Math.TAU * i / points;
                Location p = at.clone().add(Math.cos(a) * r, 0.12 + ring * 0.1, Math.sin(a) * r);
                world.spawnParticle(Particle.DUST, p, 1, 0.02, 0.02, 0.02, 0, ring == 0 ? PALE : STEEL);
                if (i % 4 == 0) world.spawnParticle(Particle.SMALL_FLAME, p, 1, 0.02, 0.03, 0.02, 0.005);
            }
        }
        for (int i = 0; i < 24; i++) {
            double a = i * 2.399963;
            double r = radius * (0.25 + (i % 7) * 0.1);
            Location p = at.clone().add(Math.cos(a) * r, 0.3 + (i % 5) * 0.18, Math.sin(a) * r);
            world.spawnParticle(Particle.DUST, p, 1, 0.04, 0.04, 0.04, 0, AMBER);
        }
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.5f, 1.35f);
        world.playSound(at, Sound.ITEM_TRIDENT_THUNDER, 0.45f, 1.8f);
    }

    static void remove(World world, Location at, UtilityType type) {
        world.spawnParticle(Particle.SMOKE, at.clone().add(0, 0.4, 0), 8, 0.25, 0.2, 0.25, 0.015);
        world.spawnParticle(Particle.CLOUD, at.clone().add(0, 0.3, 0), 4, 0.2, 0.1, 0.2, 0.01);
        world.playSound(at, Sound.BLOCK_STONE_BREAK, 0.45f,
                type == UtilityType.SENTRY_GUN ? 1.4f : 1.1f);
    }
}
