package dev.laststand.weapon;

import java.util.UUID;
import org.bukkit.entity.Snowball;

/** One grenade in flight: the snowball entity and who fired it. */
public final class GrenadeProjectile {
    private final Snowball snowball;
    private final UUID shooter;

    public GrenadeProjectile(Snowball snowball, UUID shooter) {
        this.snowball = snowball;
        this.shooter = shooter;
    }

    public Snowball snowball() { return snowball; }

    public UUID shooter() { return shooter; }
}
