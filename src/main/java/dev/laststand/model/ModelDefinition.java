package dev.laststand.model;

import java.util.Objects;
import java.util.Set;

/**
 * Immutable metadata for one registered model: its namespaced id and the animation names
 * BetterModel reported after import.
 *
 * <p>Animations are known only after BetterModel imports the asset, so a definition is completed
 * post-reload (see {@code BetterModelBootstrap}). Once built it is treated as immutable. The flat
 * BetterModel name is derived from the id rather than stored, so the two can never disagree.</p>
 */
public record ModelDefinition(ModelId id, Set<String> animations) {

    public ModelDefinition {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(animations, "animations");
        animations = Set.copyOf(animations);
    }

    /** The flat, pack-compliant BetterModel name this model maps to. */
    public String betterModelName() {
        return id.betterModelName();
    }
}
