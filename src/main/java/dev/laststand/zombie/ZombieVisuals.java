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
import org.bukkit.Bukkit;import org.bukkit.Location;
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
 * unloaded player loads the pack, modelled-but-visible zombies are hidden.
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
        try {
            ModelInstance model = models.attach(modelId(type), zombie);
            for (Player p : Bukkit.getOnlinePlayers()) model.showTo(p);
            Visual v = new Visual(zombie, type, model);
            live.put(id, v);
            modelledEntityIds.add(zombie.getEntityId());
            play(v, "idle");

            if (allPackLoaded()) {
                // Every player has the pack: hide the vanilla body, the model renders for everyone.
                zombie.setInvisible(true);
                v.vanillaHidden = true;
            } else {
                // Some player has not loaded the pack: keep the vanilla body visible so nobody sees
                // an invisible zombie. Hide it once that player loads.
                modelledButVisible.add(id);
            }
            return AttachResult.MODELLED;
        } catch (RuntimeException e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("[models] zombie model failed, using the vanilla look: " + e);
            }
            return AttachResult.FAILED;
        }
    }

    /**
     * Re-evaluates vanilla-body visibility for every modelled zombie whose pack-load state may have
     * changed. Call this when a player loads or unloads the resource pack.
     */
    void packStatusChanged() {
        if (!allPackLoaded()) return;
        // Everyone now has the pack: hide vanilla bodies for modelled zombies still showing them.
        for (UUID id : modelledButVisible) {
            Visual v = live.get(id);
            if (v != null && !v.vanillaHidden && v.zombie.isValid()) {
                v.zombie.setInvisible(true);
                v.vanillaHidden = true;
            }
        }
        modelledButVisible.clear();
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

    /** Shows every live model to a player who just joined. */
    void showAll(Player player) {
        for (Visual v : live.values()) v.model.showTo(player);
    }

    /** Closes every model. */
    void clear() {
        live.values().forEach(v -> v.model.close());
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
