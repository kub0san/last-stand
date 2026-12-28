package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.Objects;

/**
 * Descriptive base (shop/core) metadata for a map. The base is the defendable structure
 * zombies attack; its health defaults to the configured match shop health when {@code health < 0}.
 *
 * @param health        shop health override, or {@code < 0} to use the configured default
 * @param repairRadius  radius around the core in which players may repair the base
 * @param noBuildPad    radius of the automatic no-build pad around the core (0 = none)
 */
public record MapBase(int health, int repairRadius, int noBuildPad) {
    public MapBase {
        if (repairRadius < 0) throw new IllegalArgumentException("base repair-radius must be >= 0");
        if (noBuildPad < 0) throw new IllegalArgumentException("base no-build-pad must be >= 0");
    }

    public static MapBase defaults() {
        return new MapBase(-1, 0, 0);
    }

    /** @return true when this base overrides the configured shop health. */
    public boolean hasHealthOverride() {
        return health >= 0;
    }

    /** Inclusive no-build cuboid around the core, or null when no pad is configured. */
    public Cuboid noBuildPadAround(BlockPos core) {
        if (noBuildPad <= 0) return null;
        return new Cuboid(
                new BlockPos(core.x() - noBuildPad, core.y() - 2, core.z() - noBuildPad),
                new BlockPos(core.x() + noBuildPad, core.y() + 4, core.z() + noBuildPad));
    }
}