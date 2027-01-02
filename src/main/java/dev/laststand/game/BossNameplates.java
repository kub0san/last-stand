package dev.laststand.game;

import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Zombie;

/**
 * Keeps each Brute boss's live HP on its own nameplate. Boss HP never moves to the shared bar.
 * Extracted from {@code Game.nameBosses()} (issue #150).
 */
final class BossNameplates {

    private BossNameplates() {}

    static void update(ZombieSpawner zombies) {
        for (Zombie z : zombies.alive()) {
            if (zombies.type(z) != ZombieType.BOSS) continue;
            // Skip the metadata packet when the nameplate is already current (#196).
            Component wanted = Component.text("Brute " + (int) Math.ceil(z.getHealth()) + " HP");
            if (!wanted.equals(z.customName())) z.customName(wanted);
        }
    }
}
