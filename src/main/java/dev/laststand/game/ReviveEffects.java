package dev.laststand.game;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Bukkit presentation for the downed/revive loop, kept out of {@link ReviveService} so the orchestration is unit-testable. */
final class ReviveEffects {

    /** A shrinking red ring at the feet: the closer to bleed-out, the tighter it gets. */
    void bleedRing(Location at, double fraction) {
        double radius = 0.4 + 1.2 * fraction;
        World world = at.getWorld();
        for (int i = 0; i < 10; i++) {
            double angle = Math.PI * 2 * i / 10;
            Location point = at.clone().add(Math.cos(angle) * radius, 0.15, Math.sin(angle) * radius);
            world.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0, new Particle.DustOptions(Color.RED, 1f));
        }
    }

    /** Dots from the helper to the downed player, a heart at the end. */
    void reviveLine(Location fromAt, Location toAt) {
        Location from = fromAt.clone().add(0, 1, 0);
        Location to = toAt.clone().add(0, 1, 0);
        World world = to.getWorld();
        for (int i = 1; i <= 4; i++) {
            double t = i / 5.0;
            Location point = from.clone().add((to.getX() - from.getX()) * t,
                    (to.getY() - from.getY()) * t, (to.getZ() - from.getZ()) * t);
            world.spawnParticle(Particle.END_ROD, point, 1, 0.05, 0.05, 0.05, 0);
        }
        world.spawnParticle(Particle.HEART, to, 1, 0.2, 0.2, 0.2, 0);
    }

    void revivePling(Location at, int progress) {
        at.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_PLING, 0.7f, 1f + 0.1f * progress);
    }

    void revived(Player downed, Player helper) {
        Location at = downed.getLocation().clone().add(0, 1, 0);
        World world = at.getWorld();
        world.spawnParticle(Particle.TOTEM_OF_UNDYING, at, 30, 0.4, 0.5, 0.4, 0.2);
        world.playSound(at, Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
        world.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);
        title(downed, "Revived", NamedTextColor.GREEN);
        title(helper, "Revived", NamedTextColor.GREEN);
    }

    void interrupted(Location at) {
        Location point = at.clone().add(0, 1, 0);
        point.getWorld().spawnParticle(Particle.SMOKE, point, 8, 0.3, 0.3, 0.3, 0.02);
        point.getWorld().playSound(point, Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.6f);
    }

    void bleedOut(Player player) {
        Location at = player.getLocation();
        title(player, "OUT", NamedTextColor.RED);
        at.getWorld().playSound(at, Sound.ENTITY_WITHER_AMBIENT, 0.8f, 0.6f);
    }

    void heartbeat(Location at, int bleedLeft, int bleedSeconds) {
        at.getWorld().playSound(at, Sound.ENTITY_WARDEN_HEARTBEAT, 0.6f,
                dev.laststand.core.ReviveRule.heartbeatPitch(bleedLeft, bleedSeconds));
    }

    private static void title(Player player, String text, NamedTextColor color) {
        player.showTitle(Title.title(Component.text(text, color), Component.empty()));
    }
}
