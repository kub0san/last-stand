package dev.laststand.model;

import org.bukkit.Location;
import org.bukkit.entity.Entity;

import java.util.Optional;

/**
 * Creates model instances behind a neutral interface, so the rest of the plugin never depends on the
 * rendering backend (BetterModel). The BetterModel implementation lives in the adapter package.
 */
public interface ModelProvider {

    /** Spawns a standalone model at a location. */
    Optional<ModelInstance> spawn(ModelId id, Location location);

    /** Attaches a model to an existing entity. */
    Optional<ModelInstance> attach(ModelId id, Entity entity);

    boolean isAvailable();

    /** Releases provider-level resources. Instances are closed by the manager. */
    void shutdown();
}