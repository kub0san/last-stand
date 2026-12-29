package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.Objects;

/**
 * One declared objective in map.yml ({@code objectives:} list entry).
 * The first objective is the core (the shop/base); later entries are additional
 * objectives whose gameplay is owned by dedicated systems (see the design record
 * in {@code .planning/phase-c-objective-design.md}).
 *
 * @param id    unique objective id
 * @param at    block position, inside map bounds
 * @param reach how far a zombie paths to this objective; must be > 0
 */
public record Objective(String id, BlockPos at, double reach) {
    public Objective {
        Objects.requireNonNull(id, "id");
        if (id.isBlank()) throw new IllegalArgumentException("objective id must not be blank");
        Objects.requireNonNull(at, "at");
        if (!(reach > 0)) throw new IllegalArgumentException("objective reach must be > 0");
    }
}
