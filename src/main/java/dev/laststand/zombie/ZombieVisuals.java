package dev.laststand.zombie;

import dev.laststand.core.ZombieAnim;
import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelManager;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;

/**
 * BetterModel visuals for managed zombies. The vanilla zombie stays invisible and keeps AI, hitbox,
 * pathing and damage; the model follows it and plays the animations named in its .bbmodel.
 * Main thread only.
 *
 * <p>Visibility lifecycle: the vanilla body is hidden only when the model was attached AND every
 * online player has loaded the resource pack. If any player has not loaded the pack, the vanilla
 * body stays visible (dressed) so that no player ever sees an invisible zombie. When the last
 * unloaded player loads the pack, modelled-but-visible zombies are hidden. When a player joins or
 * quits or a pack status becomes invalid, visibility is reconciled in both directions.
 */
final class ZombieVisuals {
    private static final int TICK_PERIOD = 2;
    private static final int CORPSE_TICKS = 24;
    private static final double VIEW_RANGE_SQUARED = 48 * 48;

    /** Result of attaching a model to a zombie. */
    public enum AttachResult {
        /** Model instance created; vanilla body hidden once every player has loaded the pack. */
        MODELLED,
        /** Models disabled or provider unavailable; vanilla body stays visible. */
        NOT_AVAILABLE,
        /** Attachment threw; vanilla body stays visible, logged. */
        FAILED,
    }

    private static final class Visual {
        final Zombie zombie;
        final ZombieType type;
        final ModelInstance model;
        Location last;
        String current = "";
        /** Tick until which a one-shot action owns the animation; locomotion waits. */
        long busyUntil;
        /** True once the vanilla body has been hidden (model confirmed visible to all players). */
        boolean vanillaHidden;

        Visual(Zombie zombie, ZombieType type, ModelInstance model) {
            this.zombie = zombie;
            this.type = type;
            this.model = model;
            this.last = zombie.getLocation();
        }
    }

    private final Plugin plugin;
    private final ModelManager models;
    private final Predicate<UUID> packLoaded;
    private final boolean enabled;
    private final Map<UUID, Visual> live = new HashMap<>();
    private final Set<Integer> modelledEntityIds = ConcurrentHashMap.newKeySet();
    /** Modelled zombies whose vanilla body is still visible while waiting for pack load. */
    private final Set<UUID> modelledButVisible = ConcurrentHashMap.newKeySet();
    private boolean warned;

    ZombieVisuals(Plugin plugin, ModelManager models, Predicate<UUID> packLoaded) {
        this.plugin = plugin;
        this.models = models;
        this.packLoaded = packLoaded;
        this.enabled = plugin.getConfig().getBoolean("zombies.models", true);
    }

    /** Starts the locomotion sampler. Bukkit cancels it when the plugin disables. */
    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD, TICK_PERIOD);
    }

    boolean isModelled(UUID id) {
        return live.containsKey(id);
    }

    /**
     * Attaches the type's model to the zombie once.
     *
     * <p>Attachment is transactional: if any step fails, the partially created model is closed
     * and all associated state is cleaned up before returning {@link AttachResult#FAILED}.
     *
     * @return {@link AttachResult#MODELLED} when the model instance was created, {@link
     *     AttachResult#NOT_AVAILABLE} when models are disabled or the provider is unavailable, or
     *     {@link AttachResult#FAILED} when attachment threw.
     */
    AttachResult attach(Zombie zombie, ZombieType type) {
        UUID id = zombie.getUniqueId();
        if (live.containsKey(id)) return AttachResult.MODELLED;
        if (!enabled || !models.isAvailable()) {
            return AttachResult.NOT_AVAILABLE;
        }

        ModelInstance model = null;
        try {
            // Step 1: Create the model instance.
            model = models.attach(modelId(type), zombie);

            // Step 2: Show it to all online players.
            for (Player p : Bukkit.getOnlinePlayers()) {
                model.showTo(p);
            }

            // Step 3: Initialize initial animation.
            // (done after creating Visual, but before committing)

            // Step 4: Commit — register in live and modelledEntityIds.
            Visual v = new Visual(zombie, type, model);
            live.put(id, v);
            modelledEntityIds.add(zombie.getEntityId());
            play(v, "idle");

            // Step 5: Reconcile visibility based on pack load state.
            reconcileVisibility(zombie, v);

            return AttachResult.MODELLED;
        } catch (RuntimeException e) {
            // Rollback: close the partially created model and clean up.
            if (model != null) {
                try {
                    model.close();
                } catch (RuntimeException ignored) {
                    // Best effort cleanup.
                }
            }
            live.remove(id);
            modelledEntityIds.remove(zombie.getEntityId());
            modelledButVisible.remove(id);

            if (!warned) {
                warned = true;
                plugin.getLogger().warning("[models] zombie model failed, using the vanilla look: " + e);
            }
            return AttachResult.FAILED;
        }
    }

    /**
     * Reconciles the vanilla body visibility for a single zombie based on pack load state.
     */
    private void reconcileVisibility(Zombie zombie, Visual v) {
        if (allPackLoaded()) {
            zombie.setInvisible(true);
            v.vanillaHidden = true;
            modelledButVisible.remove(zombie.getUniqueId());
        } else {
            zombie.setInvisible(false);
            v.vanillaHidden = false;
            modelledButVisible.add(zombie.getUniqueId());
        }
    }

    /**
     * Reconciles vanilla-body visibility for every modelled zombie in both directions.
     * Called when a player joins, quits, or a resource-pack status changes.
     */
    void packStatusChanged() {
        boolean allLoaded = allPackLoaded();
        for (Map.Entry<UUID, Visual> entry : live.entrySet()) {
            Visual v = entry.getValue();
            if (!v.zombie.isValid()) continue;
            if (allLoaded && !v.vanillaHidden) {
                // Transition: not all loaded → all loaded. Hide vanilla body.
                v.zombie.setInvisible(true);
                v.vanillaHidden = true;
                modelledButVisible.remove(entry.getKey());
            } else if (!allLoaded && v.vanillaHidden) {
                // Transition: all loaded → not all loaded. Show vanilla body.
                v.zombie.setInvisible(false);
                v.vanillaHidden = false;
                modelledButVisible.add(entry.getKey());
            }
        }
    }

    /**
     * Shows every live model to a player who just joined.
     */
    void showAll(Player player) {
        for (Visual v : live.values()) {
            v.model.showTo(player);
        }
    }

    /** Plays a one-shot animation for {@code ticks}; locomotion resumes afterwards. */
    void action(UUID id, String animation, int ticks) {
        Visual v = live.get(id);
        if (v == null) return;
        v.busyUntil = Bukkit.getCurrentTick() + ticks;
        play(v, animation);
    }

    /** Closes a zombie's attached model. Safe to call for unmodelled zombies. */
    void release(UUID id) {
        Visual v = live.remove(id);
        modelledButVisible.remove(id);
        if (v != null) {
            modelledEntityIds.remove(v.zombie.getEntityId());
            // Restore vanilla visibility if zombie is still valid.
            if (v.zombie.isValid()) {
                v.zombie.setInvisible(false);
            }
            v.model.close();
        }
    }

    /** A standalone model left where a modelled zombie died; it plays the death animation, then closes. */
    void corpse(Location at, ZombieType type) {
        if (!enabled || !models.isAvailable()) return;
        try {
            ModelInstance body = models.spawn(modelId(type), at);
            for (Player p : at.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(at) <= VIEW_RANGE_SQUARED) body.spawnFor(p);
            }
            body.playAnimationOnce("death");
            Bukkit.getScheduler().runTaskLater(plugin, body::close, CORPSE_TICKS);
        } catch (RuntimeException e) {
            plugin.getLogger().fine("[models] corpse model failed: " + e.getMessage());
        }
    }

    /** Closes every model. */
    void clear() {
        for (Visual v : live.values()) {
            if (v.zombie.isValid()) {
                v.zombie.setInvisible(false);
            }
            v.model.close();
        }
        live.clear();
        modelledEntityIds.clear();
        modelledButVisible.clear();
    }

    /** Thread-safe: read from the PacketEvents network thread. */
    boolean isModelledEntityId(int entityId) {
        return modelledEntityIds.contains(entityId);
    }

    private boolean allPackLoaded() {
        if (packLoaded == null) return false;
        if (Bukkit.getOnlinePlayers().isEmpty()) return false; // zero players = vanilla visible
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!packLoaded.test(p.getUniqueId())) return false;
        }
        return true;
    }

    private void tick() {
        long now = Bukkit.getCurrentTick();
        Iterator<Visual> it = live.values().iterator();
        while (it.hasNext()) {
            Visual v = it.next();
            if (!v.zombie.isValid() || v.model.isClosed()) {
                modelledEntityIds.remove(v.zombie.getEntityId());
                modelledButVisible.remove(v.zombie.getUniqueId());
                v.model.close();
                it.remove();
                continue;
            }
            Location here = v.zombie.getLocation();
            double dx = here.getX() - v.last.getX();
            double dy = here.getY() - v.last.getY();
            double dz = here.getZ() - v.last.getZ();
            v.last = here;
            if (now < v.busyUntil) continue;
            String want = ZombieAnim.locomotion(Math.hypot(dx, dz), dy, v.type == ZombieType.CLIMBER);
            if (!want.equals(v.current)) play(v, want);
        }
    }

    private static void play(Visual v, String animation) {
        v.current = animation;
        if (ZombieAnim.loops(animation)) v.model.playAnimation(animation);
        else v.model.playAnimationOnce(animation);
    }

    private static ModelId modelId(ZombieType type) {
        return new ModelId("laststand", ZombieAnim.modelName(type.name()));
    }
}
