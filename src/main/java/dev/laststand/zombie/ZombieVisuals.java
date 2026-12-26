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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;

/**
 * BetterModel visuals for managed zombies. The vanilla zombie stays invisible and keeps AI, hitbox,
 * pathing and damage; the model follows it and plays the animations named in its .bbmodel.
 * Main thread only.
 */
final class ZombieVisuals {
    private static final int TICK_PERIOD = 2;
    private static final int CORPSE_TICKS = 24;
    private static final double VIEW_RANGE_SQUARED = 48 * 48;

    private static final class Visual {
        final Zombie zombie;
        final ZombieType type;
        final ModelInstance model;
        Location last;
        String current = "";
        /** Tick until which a one-shot action owns the animation; locomotion waits. */
        long busyUntil;

        Visual(Zombie zombie, ZombieType type, ModelInstance model) {
            this.zombie = zombie;
            this.type = type;
            this.model = model;
            this.last = zombie.getLocation();
        }
    }

    private final Plugin plugin;
    private final ModelManager models;
    private final boolean enabled;
    private final Map<UUID, Visual> live = new HashMap<>();
    private final Set<Integer> modelledEntityIds = ConcurrentHashMap.newKeySet();
    private boolean warned;

    ZombieVisuals(Plugin plugin, ModelManager models) {
        this.plugin = plugin;
        this.models = models;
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
     * @return true when the zombie is drawn with a model (the caller keeps the vanilla body invisible)
     */
    boolean attach(Zombie zombie, ZombieType type) {
        UUID id = zombie.getUniqueId();
        if (live.containsKey(id)) return true;
        if (!enabled || !models.isAvailable()) return false;
        try {
            ModelInstance model = models.attach(modelId(type), zombie);
            for (Player p : Bukkit.getOnlinePlayers()) model.showTo(p);
            Visual v = new Visual(zombie, type, model);
            live.put(id, v);
            modelledEntityIds.add(zombie.getEntityId());
            play(v, "idle");
            return true;
        } catch (RuntimeException e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("[models] zombie model failed, using the vanilla look: " + e);
            }
            return false;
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
    }

    /** Thread-safe: read from the PacketEvents network thread. */
    boolean isModelledEntityId(int entityId) {
        return modelledEntityIds.contains(entityId);
    }

    private void tick() {
        long now = Bukkit.getCurrentTick();
        Iterator<Visual> it = live.values().iterator();
        while (it.hasNext()) {
            Visual v = it.next();
            if (!v.zombie.isValid() || v.model.isClosed()) {
                modelledEntityIds.remove(v.zombie.getEntityId());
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
