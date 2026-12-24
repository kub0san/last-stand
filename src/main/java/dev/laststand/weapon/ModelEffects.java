package dev.laststand.weapon;

import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelManager;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Short-lived BetterModel effects. Every method is safe when models are unavailable and then reports
 * false, so the caller keeps its particle fallback. Main thread only.
 */
final class ModelEffects {
    private static final double VIEW_RANGE_SQUARED = 48 * 48;

    private final Plugin plugin;
    private final ModelManager models;
    private final boolean enabled;
    private final Set<ModelInstance> bursts = new HashSet<>();
    private final Map<UUID, ModelInstance> jets = new HashMap<>();
    private boolean warned;

    ModelEffects(Plugin plugin, ModelManager models) {
        this.plugin = plugin;
        this.models = models;
        this.enabled = plugin.getConfig().getBoolean("weapons.model-effects", true);
    }

    /** Plays a one-shot model and removes it after {@code life} ticks. */
    boolean burst(String name, String animation, Location at, float scale, long life) {
        ModelInstance model = open(name, animation, at, scale);
        if (model == null) return false;
        bursts.add(model);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            bursts.remove(model);
            model.close();
        }, life);
        return true;
    }

    /** Creates or moves the player's flame jet. The location's yaw and pitch aim it. */
    boolean jet(UUID owner, Location nozzle, float scale) {
        ModelInstance jet = jets.get(owner);
        if (jet != null && jet.isClosed()) jet = null;
        if (jet == null) {
            jet = open("flame_jet", "burn", nozzle, scale);
            if (jet == null) return false;
            jets.put(owner, jet);
        }
        jet.moveTo(nozzle);
        jet.setFacing(nozzle.getYaw(), nozzle.getPitch());
        jet.scale(scale);
        return true;
    }

    void stopJet(UUID owner) {
        ModelInstance jet = jets.remove(owner);
        if (jet != null) jet.close();
    }

    void clear() {
        bursts.forEach(ModelInstance::close);
        bursts.clear();
        jets.values().forEach(ModelInstance::close);
        jets.clear();
    }

    private ModelInstance open(String name, String animation, Location at, float scale) {
        if (!enabled || !models.isAvailable()) return null;
        ModelInstance model = null;
        try {
            model = models.spawn(new ModelId("laststand", name), at);
            model.scale(scale);
            model.setFacing(at.getYaw(), at.getPitch());
            model.playAnimation(animation);
            // A standalone model is invisible until it is spawned for each viewer.
            for (Player viewer : at.getWorld().getPlayers()) {
                if (viewer.getLocation().distanceSquared(at) <= VIEW_RANGE_SQUARED) model.spawnFor(viewer);
            }
            return model;
        } catch (RuntimeException e) {
            if (model != null) model.close();
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("[models] effect " + name + " failed, using particles: " + e);
            }
            return null;
        }
    }
}
