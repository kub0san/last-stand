package dev.laststand.core;

import java.util.List;
import java.util.Set;

public record BuildRules(Cuboid arena, List<Cuboid> noBuild, Set<String> materials, int maxBuildY) {
    public BuildRules {
        // Defensive copies: callers must not be able to mutate the "pure" rules through the
        // collections passed in or returned by accessors (#183).
        noBuild = List.copyOf(noBuild);
        materials = Set.copyOf(materials);
    }
    public BuildRules(Cuboid arena, List<Cuboid> noBuild, Set<String> materials) {
        this(arena, noBuild, materials, arena.max().y());
    }

    public enum Verdict { OK, OUTSIDE_ARENA, TOO_HIGH, NO_BUILD_ZONE, MATERIAL_NOT_ALLOWED }

    /** Checks only where a block or deployable may go, ignoring its material. */
    public Verdict position(BlockPos p) {
        if (p.x() < arena.min().x() || p.x() > arena.max().x()
                || p.z() < arena.min().z() || p.z() > arena.max().z()
                || p.y() < arena.min().y()) return Verdict.OUTSIDE_ARENA;
        if (p.y() > maxBuildY) return Verdict.TOO_HIGH;
        if (noBuild.stream().anyMatch(z -> z.contains(p))) return Verdict.NO_BUILD_ZONE;
        return Verdict.OK;
    }

    public Verdict check(BlockPos p, String material) {
        Verdict position = position(p);
        if (position != Verdict.OK) return position;
        if (!materials.contains(material)) return Verdict.MATERIAL_NOT_ALLOWED;
        return Verdict.OK;
    }
}
