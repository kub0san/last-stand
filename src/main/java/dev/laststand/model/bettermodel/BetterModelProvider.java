package dev.laststand.model.bettermodel;

import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelProvider;
import dev.laststand.model.ModelRegistry;
import kr.toxicity.model.api.BetterModel;
import kr.toxicity.model.api.bukkit.platform.BukkitAdapter;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.Objects;
import java.util.Optional;

/**
 * {@link ModelProvider} backed by BetterModel. Translates our namespaced {@link ModelId}s to the flat
 * BetterModel names held in the {@link ModelRegistry} and creates {@code DummyTracker}s (spawn) or
 * {@code EntityTracker}s (attach). This is the only provider; all {@code kr.toxicity.model.api.*}
 * use stays inside this package.
 */
public final class BetterModelProvider implements ModelProvider {

    private final ModelRegistry registry;

    public BetterModelProvider(ModelRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    @Override
    public Optional<ModelInstance> spawn(ModelId id, Location location) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(location, "location");
        requireMainThread();
        return registry.betterModelName(id)
                .flatMap(BetterModel::model)
                .map(renderer -> new BetterModelInstance(
                        id, renderer.create(BukkitAdapter.adapt(location))));
    }

    @Override
    public Optional<ModelInstance> attach(ModelId id, Entity entity) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(entity, "entity");
        requireMainThread();
        return registry.betterModelName(id)
                .flatMap(BetterModel::model)
                .map(renderer -> new BetterModelInstance(
                        id, renderer.getOrCreate(BukkitAdapter.adapt(entity))));
    }

    /** Tracker creation touches the Bukkit world, so it is main-thread-only. */
    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("Models must be spawned or attached on the main thread");
        }
    }

    @Override
    public boolean isAvailable() {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("BetterModel");
        return plugin != null && plugin.isEnabled();
    }

    @Override
    public void shutdown() {
        // Instances are closed by ModelManager; nothing provider-level to release.
    }
}