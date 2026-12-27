package dev.laststand.core;

import java.util.Optional;

/** Stable utility identifiers. The shop id is also the item's persistent data value. */
public enum UtilityType {
    SENTRY_GUN("sentry_gun", "sentry", "Sentry Gun"),
    TRIPMINE("tripmine", "tripmine", "Tripmine"),
    FLOODLIGHT("floodlight", "floodlight", "Floodlight");

    private final String id;
    private final String configKey;
    private final String displayName;

    UtilityType(String id, String configKey, String displayName) {
        this.id = id;
        this.configKey = configKey;
        this.displayName = displayName;
    }

    public String id() { return id; }
    public String configKey() { return configKey; }
    public String displayName() { return displayName; }

    public static Optional<UtilityType> byId(String id) {
        if (id == null) return Optional.empty();
        for (UtilityType type : values()) {
            if (type.id.equals(id)) return Optional.of(type);
        }
        return Optional.empty();
    }
}
