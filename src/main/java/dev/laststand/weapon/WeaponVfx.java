package dev.laststand.weapon;

import dev.laststand.model.ModelManager;
import dev.laststand.weapon.effect.WeaponStyle;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;

/**
 * Shared weapon VFX service: BetterModel bursts with particle fallbacks and pack sounds with vanilla
 * fallbacks. One instance is shared by every weapon; main thread only. A new gun only needs a
 * {@link WeaponStyle} and a call to {@link #shot}, {@link #muzzle} or {@link #reload}.
 */
public final class WeaponVfx {
    private static final int TRACER_CAP = 28;
    /** Length in blocks of a tracer model at scale 1 (32 blocks * 16 units). */
    private static final double TRACER_MODEL_LENGTH = 32.0;

    private final ModelEffects effects;
    private final boolean customSounds;

    public WeaponVfx(Plugin plugin, ModelManager models) {
        this.effects = new ModelEffects(plugin, models);
        this.customSounds = WeaponItems.usesPack(plugin);
    }

    /** Muzzle flash, sparks and fire sound for a shot. */
    public void muzzle(WeaponStyle style, World world, Location eye, Vector dir) {
        Location at = muzzle(eye, dir);
        Location aimed = facing(at, dir);
        if (style.muzzleModel() != null) {
            effects.burst(style.muzzleModel(), "flash", aimed, style.muzzleScale(), 4);
        }
        world.spawnParticle(Particle.SMALL_FLAME, at, 3, 0.03, 0.03, 0.03, 0.01);
        world.spawnParticle(Particle.SMOKE, at, 2, 0.04, 0.04, 0.04, 0.01);
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 4, 0.08, 0.08, 0.08, 0.02, style.dust());
        sound(style.fireSound(), style.fireFallback(), at, style.fireVolume(), style.firePitch());
    }

    /** Muzzle plus a blazing tracer from the muzzle to {@code end}. */
    public void shot(WeaponStyle style, World world, Location eye, Vector dir, Vector end) {
        muzzle(style, world, eye, dir);
        Location from = muzzle(eye, dir);
        Vector span = end.clone().subtract(from.toVector());
        double length = span.length();
        if (length <= 0.01) return;
        Vector unit = span.clone().multiply(1.0 / length);
        boolean modelled = style.tracerModel() != null && effects.burst(style.tracerModel(), "blaze",
                facing(from, unit), (float) Math.max(0.12, length / TRACER_MODEL_LENGTH), 4);
        if (!modelled) {
            double step = Math.max(0.05, style.particleStep());
            int points = Math.min(TRACER_CAP, Math.max(1, (int) Math.ceil(length / step)));
            for (int i = 1; i <= points; i++) {
                Location at = from.clone().add(span.clone().multiply((double) i / points));
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0, 0, 0, 0, style.dust());
            }
        } else if (length > 2) {
            // A few sparks riding the model beam keep it from reading as a flat bar.
            for (int i = 0; i < 3; i++) {
                double t = 0.2 + 0.6 * (i + 0.5) / 3;
                Location at = from.clone().add(span.clone().multiply(t));
                world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0.02, 0.02, 0.02, 0.01, style.dust());
            }
        }
    }

    /** Spark burst where the shot lands. */
    public void impact(WeaponStyle style, World world, Location at, Vector dir, boolean flesh) {
        if (style.impactModel() != null) {
            effects.burst(style.impactModel(), "burst", facing(at, dir), style.impactScale(), 5);
        }
        world.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 6, 0.12, 0.12, 0.12, 0.02, style.dust());
        if (flesh) world.spawnParticle(Particle.CRIT, at, 4, 0.12, 0.2, 0.12, 0.15);
    }

    /** Gun-specific reload sound; falls back to the vanilla cue without the pack. */
    public void reload(WeaponStyle style, Player player) {
        sound(style.reloadSound(), style.reloadFallback(), player.getLocation(),
                style.reloadVolume(), style.reloadPitch());
    }

    public void sound(String custom, String fallback, Location at, float volume, float pitch) {
        if (at.getWorld() == null) return;
        if (customSounds && custom != null && !custom.isEmpty()) {
            at.getWorld().playSound(at, custom, volume, pitch);
        } else if (fallback != null && !fallback.isEmpty()) {
            at.getWorld().playSound(at, fallback, volume, pitch);
        }
    }

    public void confirm(Player shooter) {
        shooter.playSound(shooter.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.45f, 1.3f);
    }

    public void dryFire(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.2f);
    }

    /** Stops every live effect burst (match end / disable). */
    public void clear() {
        effects.clear();
    }

    private static Location muzzle(Location eye, Vector dir) {
        return eye.clone().add(dir.clone().normalize().multiply(0.9)).subtract(0, 0.18, 0);
    }

    private static Location facing(Location at, Vector dir) {
        Location out = at.clone();
        if (dir.lengthSquared() > 1e-8) out.setDirection(dir);
        return out;
    }
}
