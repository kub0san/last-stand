package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.Objects;

/**
 * One declared objective in map.yml ({@code objectives:} list entry).
 * The first objective is the core (the shop/base); later entries are additional
 * objectives whose gameplay is owned by the match objective registry (issue #51).
 *
 * @param id     unique objective id
 * @param at     block position, inside map bounds
 * @param reach  how far a zombie paths to this objective; must be > 0
 * @param role   {@link Role} of this objective; controls defeat/victory semantics
 * @param health maximum health for objectives with their own health pool;
 *               -1 = inherit the shop's health (the configured shop-max)
 */
public record Objective(String id, BlockPos at, double reach, Role role, int health) {
    /** Gameplay semantics of an objective (issue #51). */
    public enum Role {
        /** Must be destroyed for defeat; the first objective is always CORE (the shop). */
        CORE,
        /** Must stay alive for victory, but does not end the match alone. */
        SECONDARY,
        /** Declared for authoring/preview only; no gameplay gating. */
        OPTIONAL
    }

    public Objective {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        Objects.requireNonNull(at, "at");
        if (!(reach > 0)) throw new IllegalArgumentException("objective reach must be > 0");
        Objects.requireNonNull(role, "role");
    }

    /** Legacy three-arg form: the implicit single core objective. */
    public Objective(String id, BlockPos at, double reach) {
        this(id, at, reach, Role.CORE, -1);
    }

    /** True when this objective participates in victory gating (every role except OPTIONAL). */
    public boolean isRequired() { return role != Role.OPTIONAL; }
}
