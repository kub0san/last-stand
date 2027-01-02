package dev.laststand.map;

import java.util.List;

/** Names of the built-in map structures a generated world can be populated with. */
public final class MapStructures {
    /** Large roofed warehouse hall: south gate, central aisle, shelving rows, raised base platform. */
    public static final String WAREHOUSE = "warehouse";
    /** Underground mine cavern: tall skylight shaft, shop hall, three lanes, elevated centre viaduct. */
    public static final String MINE = "mine";
    public static final List<String> ALL = List.of(WAREHOUSE, MINE);

    private MapStructures() {}

    public static boolean known(String name) {
        return canonical(name) != null;
    }

    /** Canonical structure id for a name (case-insensitive), or null when unknown. */
    public static String canonical(String name) {
        if (name == null) return null;
        for (String id : ALL) if (id.equalsIgnoreCase(name.trim())) return id;
        return null;
    }
}
