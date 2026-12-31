package dev.laststand.zombie;

import dev.laststand.core.ZombieAnim;
import dev.laststand.model.ModelId;
import dev.laststand.model.ModelInstance;
import dev.laststand.model.ModelManager;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;

/**
 * BetterModel visuals for managed zombies. The vanilla zombie keeps AI, hitbox, pathing and damage.
 * BetterModel itself hides the vanilla body per viewer (EntityHideOption.DEFAULT), so this class must
 * NEVER set a modelled zombie invisible: BetterModel copies that flag onto the model
 * (follow-mob-invisibility) and the model disappears. Main thread only.
 */
final class ZombieVisuals {
    private static final int TICK_PERIOD = 2;
    private static final int CORPSE_TICKS = 24;
    private static final double VIEW_RANGE_SQUARED = 48 * 48;

    enum AttachResult { MODELLED, NOT_AVAILABLE, FAILED }

    private static final class Visual {
        final Zombie zombie;
        final ZombieType type;
        final ModelInstance model;
        Location last;
        String current = "";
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
    private boolean enabled;
    private org.bukkit.scheduler.BukkitTask ticker;
    private final Map<UUID, Visual> live = new HashMap<>();
    /** Corpse models currently playing their death animation, with their scheduled close tasks. */
    private final Map<ModelInstance, org.bukkit.scheduler.BukkitTask> corpses = new java.util.LinkedHashMap<>();
    private boolean warned;

    ZombieVisuals(Plugin plugin, ModelManager models) {
        this.plugin = plugin;
        this.models = models;
        this.enabled = plugin.getConfig().getBoolean("zombies.models", true);
    }

    void start() {
        // Keep the handle so the task can be cancelled on disable (#197): previously it ran
        // forever, even with no match and no corpses, and could only be swept by Paper.
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, TICK_PERIOD, TICK_PERIOD);
    }

    void stop() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        clear();
    }

    /** Refreshes the zombies.models toggle for future attachments after a config reload (#118). */
    void reloadConfig(org.bukkit.configuration.Configuration cfg) {
        this.enabled = cfg.getBoolean("zombies.models", true);
    }

    boolean isModelled(UUID id) { return live.containsKey(id); }

    AttachResult attach(Zombie zombie, ZombieType type) {
        UUID id = zombie.getUniqueId();
        if (live.containsKey(id)) return AttachResult.MODELLED;
        if (!enabled || !models.isAvailable()) return AttachResult.NOT_AVAILABLE;

        boolean wasInvisible = zombie.isInvisible();
        ModelInstance model = null;
        try {
            zombie.setInvisible(false); // before attaching, so the model starts visible
            // No showTo(): marking players restricts the model to only those players.
            model = models.attach(modelId(type), zombie);
            Visual v = new Visual(zombie, type, model);
            live.put(id, v);
            play(v, "idle");
            return AttachResult.MODELLED;
        } catch (RuntimeException e) {
            if (model != null) model.close();
            live.remove(id);
            zombie.setInvisible(wasInvisible);
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("[models] zombie model " + type + " failed, using the vanilla look: " + e);
            }
            return AttachResult.FAILED;
        }
    }

    /** Plays a one-shot (or held) animation for {@code ticks}; locomotion resumes afterwards. */
    void action(UUID id, String animation, int ticks) {
        Visual v = live.get(id);
        if (v == null) return;
        long now = Bukkit.getCurrentTick();
        // A hit flinch must not cancel a telegraphed wind-up, fuse or spawn.
        if (animation.equals("damage") && now < v.busyUntil) return;
        v.busyUntil = now + ticks;
        play(v, animation);
    }

    void release(UUID id) {
        Visual v = live.remove(id);
        if (v != null) v.model.close();
    }

    /** A standalone model where a modelled zombie died; plays its death animation, then closes. */
    void corpse(Location at, ZombieType type, String animation) {
        if (!enabled || !models.isAvailable()) return;
        try {
            ModelInstance body = models.spawn(modelId(type), at);
            body.setFacing(at.getYaw(), 0f);
            for (Player p : at.getWorld().getPlayers()) {
                if (p.getLocation().distanceSquared(at) <= VIEW_RANGE_SQUARED) body.spawnFor(p);
            }
            String anim = animation == null || animation.isBlank() ? "death" : animation;
            body.playAnimationOnce(anim);
            corpses.put(body, Bukkit.getScheduler().runTaskLater(plugin, () -> {
                corpses.remove(body);
                body.close();
            }, CORPSE_TICKS));
        } catch (RuntimeException e) {
            plugin.getLogger().fine("[models] corpse model failed: " + e.getMessage());
        }
    }

    void clear() {
        live.values().forEach(v -> {
            try { v.model.close(); } catch (RuntimeException e) {
                plugin.getLogger().fine("[models] close failed: " + e.getMessage());
            }
        });
        live.clear();
        // Corpse models close on their own timer; close them now and cancel the timers so
        // nothing is left behind after a stop or plugin disable.
        corpses.forEach((body, task) -> {
            task.cancel();
            try { body.close(); } catch (RuntimeException e) {
                plugin.getLogger().fine("[models] corpse close failed: " + e.getMessage());
            }
        });
        corpses.clear();
    }

    /** Bookkeeping-only clear for an unloaded world: cancel timers and drop maps, but do not
     *  call BetterModel despawns on display entities in the unloaded world (#169). */
    void clearMemoryOnly() {
        live.clear();
        corpses.forEach((body, task) -> task.cancel());
        corpses.clear();
    }

    private void tick() {
        long now = Bukkit.getCurrentTick();
        Iterator<Visual> it = live.values().iterator();
        while (it.hasNext()) {
            Visual v = it.next();
            if (!v.zombie.isValid() || v.model.isClosed()) {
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