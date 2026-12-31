package dev.laststand.game;

import dev.laststand.store.StateStore;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;

/**
 * Bukkit attribute writes used by match exit and crash recovery. Kept out of the pure persistence
 * layer because {@link Attribute} is registry-backed and cannot be initialised in plain unit
 * tests. Every method is total: an attribute failure must not abort inventory recovery.
 */
final class PlayerAttributes {
    private PlayerAttributes() {}

    /** Restores the pre-match max-health base and walk speed persisted with the backup (#144). */
    static void restore(Player player, double maxHealthBase, float walkSpeed) {
        double health = maxHealthBase;
        if (!Double.isFinite(health) || health < 1.0) health = StateStore.DEFAULT_MAX_HEALTH_BASE;
        var maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(health);
            try {
                if (player.getHealth() > health) player.setHealth(health);
            } catch (RuntimeException ignored) {
                // Clamping current health is best-effort; the base value is what persists.
            }
        }
        float speed = walkSpeed;
        if (!Float.isFinite(speed)) speed = StateStore.DEFAULT_WALK_SPEED;
        try {
            player.setWalkSpeed(Math.max(-1f, Math.min(1f, speed)));
        } catch (RuntimeException ignored) {
            // An out-of-range speed cannot block recovery.
        }
    }
}
