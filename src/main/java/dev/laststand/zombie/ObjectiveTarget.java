package dev.laststand.zombie;

import java.util.Objects;
import org.bukkit.Location;

/**
 * One attackable objective a zombie can path to (issue #51): the match objective
 * registry resolves the nearest alive required objective; the reach comes from the
 * map declaration instead of the legacy hardcoded constant.
 *
 * @param id       objective id in the match registry; damage routes through {@code hitObjective(id, ..)}
 * @param location objective center in the map world
 * @param reach    distance at which a zombie stops and attacks, from the map's {@code reach} value
 */
public record ObjectiveTarget(String id, Location location, double reach) {
    public ObjectiveTarget {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        Objects.requireNonNull(location, "location");
        if (!(reach > 0)) throw new IllegalArgumentException("objective reach must be > 0");
    }
}
