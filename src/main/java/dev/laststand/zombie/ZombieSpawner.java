package dev.laststand.zombie;

import com.destroystokyo.paper.entity.ai.GoalKey;
import dev.laststand.arena.Arena;
import dev.laststand.core.IdleTracker;
import dev.laststand.core.PathRoute;
import dev.laststand.core.SpawnAnimation;
import dev.laststand.map.MapPath;
import dev.laststand.model.ModelManager;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.IntPredicate;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityCombustByEntityEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

public final class ZombieSpawner implements Listener {
    private final Arena arena;
    private volatile int spawnNight = 1;
    private volatile String spawnModifier = "NONE";

    public void context(int night, String modifier) { this.spawnNight = Math.max(1, night); this.spawnModifier = modifier == null ? "NONE" : modifier; }
    private final GoalKey<Zombie> goalKey;
    private final Map<UUID, Zombie> alive = new LinkedHashMap<>();
    private final Set<BukkitTask> pendingExplosions = new HashSet<>();
    private final IdleTracker idle = new IdleTracker();
    private final Map<UUID, ZombieType> types = new HashMap<>();
    private final Map<UUID, String> groupOf = new HashMap<>();
    private final Map<UUID, Emerge> emerging = new HashMap<>();
    /** Zombies that belong to the current assault group. Only their deaths count toward wave progress. */
    private final Set<UUID> waveOwned = new HashSet<>();
    private BukkitTask emergeTask;
    private int emergeTicks;
    private boolean warnedNoGround;
    private boolean sunburn;
    private double bossScale = 1.4;
    private final Plugin plugin;
    private final ZombieVisuals visuals;
    private final List<AreaEffectCloud> clouds = new ArrayList<>();
    /** Cause tags from custom weapons so the death animation matches how the zombie died. */
    private final Map<UUID, CauseTag> recentCauses = new HashMap<>();
    private record CauseTag(String cause, long expiresAt) {}
    private static final int CAUSE_TAG_TICKS = 4;
    /** Custom death source tags understood by {@link dev.laststand.core.ZombieAnim#deathAnimation(String)}. */
    public static final String CAUSE_BURN = "BURN";
    public static final String CAUSE_EXPLODE = "EXPLODE";

    /**
     * Records the source of damage a custom weapon is about to deal (burn, explosion) so a
     * lethal hit picks the matching death animation; expires after a few ticks.
     */
    public void noteDamageCause(Zombie zombie, String cause) {
        if (zombie == null || cause == null) return;
        recentCauses.put(zombie.getUniqueId(), new CauseTag(cause, Bukkit.getCurrentTick() + CAUSE_TAG_TICKS));
    }

    private String consumeDeathCause(Zombie zombie) {
        CauseTag tag = recentCauses.remove(zombie.getUniqueId());
        if (tag != null && Bukkit.getCurrentTick() <= tag.expiresAt()) return tag.cause();
        EntityDamageEvent last = zombie.getLastDamageCause();
        return last == null || last.getCause() == null ? null : last.getCause().name();
    }

    /** Drops expired cause tags for zombies that survive; keeps the map bounded (#195). */
    private void pruneExpiredCauses() {
        long now = Bukkit.getCurrentTick();
        recentCauses.values().removeIf(tag -> now > tag.expiresAt());
    }

    public void bossScale(double scale) { this.bossScale = scale; }

    /** Refreshes constructor-cached zombie tuning after a config reload (#118). */
    public void reloadConfig(org.bukkit.configuration.Configuration cfg) {
        this.emergeTicks = Math.max(0, cfg.getInt("zombies.spawn-animation-ticks", 20));
        this.visuals.reloadConfig(cfg);
    }

    /** Plugin-disable cleanup: cancels the visuals ticker (match stops keep it running). */
    public void shutdown() {
        visuals.stop();
    }

    /** During sunrise the horde is meant to burn: stop cancelling daylight combustion. */
    public void sunburn(boolean sunburn) { this.sunburn = sunburn; }

    public ZombieSpawner(Plugin plugin, Arena arena, ModelManager modelManager) {
        this.arena = arena;
        this.plugin = plugin;
        this.emergeTicks = plugin.getConfig().getInt("zombies.spawn-animation-ticks", 20);
        this.goalKey = GoalKey.of(Zombie.class, new NamespacedKey(plugin, "zombie_ai"));
        this.visuals = new ZombieVisuals(plugin, modelManager);
        this.visuals.start();
    }

    /** One zombie mid-emerge: where it must surface and what the floor looks like. */
    private static final class Emerge {
        final Zombie zombie;
        final ZombieType type;
        final int groundY;
        final double depth;
        final long start;
        final BlockData groundData;
        final Sound breakSound;
        final PathRoute route;
        boolean revealed;

        Emerge(Zombie zombie, ZombieType type, int groundY, double depth, long start,
               BlockData groundData, Sound breakSound, PathRoute route) {
            this.zombie = zombie;
            this.type = type;
            this.groundY = groundY;
            this.depth = depth;
            this.start = start;
            this.groundData = groundData;
            this.breakSound = breakSound;
            this.route = route;
        }
    }

    private ZombieHooks hooks = new ZombieHooks() {
        @Override public boolean canTarget(org.bukkit.entity.Player p) { return true; }
        @Override public void hitShop(int multiplier) {}
        @Override public void onKill(org.bukkit.entity.Player killer, ZombieType type) {}
    };

    public void hooks(ZombieHooks hooks) { this.hooks = hooks; }

    public boolean spawn(ZombieType type, double healthMultiplier) {
        return spawn(type, healthMultiplier, false);
    }

    /**
     * @param owned true when this zombie belongs to the current assault group: only
     *              wave-owned deaths decrement the WaveDirector's alive count.
     * @return true when the zombie was created and registered
     */
    /** Convenience: no player-count condition. */
    public boolean spawn(ZombieType type, double healthMultiplier, boolean owned) {
        return spawn(type, healthMultiplier, owned, -1);
    }

    public boolean spawn(ZombieType type, double healthMultiplier, boolean owned, int players) {
        double health = type.health * healthMultiplier;
        var random = ThreadLocalRandom.current();
        dev.laststand.map.SpawnGroup group = dev.laststand.map.SpawnSelector.groupFor(
                arena.definition(), spawnNight, spawnModifier, type.name(), players);
        if (group == null) {
            Bukkit.getLogger().warning("No eligible spawn group for night=" + spawnNight
                    + " modifier=" + spawnModifier + " type=" + type.name());
            return false;
        }
        // Count only zombies still in the live map: groupOf also retains associations for
        // zombies removed by death until their event runs, and counting every historical spawn
        // permanently filled a max-alive group after its cap had once been reached (#123).
        int groupAlive = countGroupAlive(alive.keySet(), groupOf, group.id());
        if (!group.eligible(players, groupAlive)) {
            Bukkit.getLogger().warning("Spawn group " + group.id() + " not eligible for players=" + players
                    + " groupAlive=" + groupAlive + " night=" + spawnNight + " type=" + type.name());
            return false;
        }
        PathRoute route = routeFor(group);
        dev.laststand.core.BlockPos base = dev.laststand.map.SpawnSelector.location(group);
        int r = Math.max(0, group.radius());
        int rx = base.x() + (r == 0 ? 0 : random.nextInt(-r, r + 1));
        int rz = base.z() + (r == 0 ? 0 : random.nextInt(-r, r + 1));
        var b = arena.rules().arena();
        rx = Math.max(b.min().x(), Math.min(b.max().x(), rx));
        rz = Math.max(b.min().z(), Math.min(b.max().z(), rz));
        Location at = new Location(arena.world(), rx + 0.5, base.y(), rz + 0.5);
        Zombie zombie;
        try {
            zombie = arena.world().spawn(at, Zombie.class, z -> {
                z.setAdult();
                z.setPersistent(false);
                z.setRemoveWhenFarAway(false);
                z.setShouldBurnInDay(false);
                z.setCanPickupItems(false);
                z.setCanBreakDoors(false);
                z.addScoreboardTag("laststand");
                z.getEquipment().clear();
                shape(z, type);
                z.customName(Component.text(type.label));
                if (type == ZombieType.BOSS) z.setCustomNameVisible(true); // HP lives on the nameplate
                set(z, Attribute.MAX_HEALTH, health);
                set(z, Attribute.MOVEMENT_SPEED, type.speed);
                set(z, Attribute.FOLLOW_RANGE, 64);
                set(z, Attribute.STEP_HEIGHT, plugin.getConfig().getDouble("zombies.step-height", 1.0));
                set(z, Attribute.SPAWN_REINFORCEMENTS, 0);
                z.setHealth(health);
                z.setInvisible(true);
                z.setSilent(true);
                z.setInvulnerable(true);
                z.setAI(false);
                z.setGravity(false);
                z.setCollidable(false);
                z.setArmsRaised(true);
            });
        } catch (RuntimeException e) {
            // A throw inside the consumer (config-driven attributes, API drift) previously
            // aborted the whole spawn tick; degrade to a skipped slot instead (#181).
            Bukkit.getLogger().warning("Spawning " + type.name() + " at " + at + " failed: " + e);
            return false;
        }
        if (zombie == null) {
            Bukkit.getLogger().warning("Could not spawn zombie at " + at + " (world unloaded or peaceful?)");
            return false;
        }
        groupOf.put(zombie.getUniqueId(), group.id());
        Bukkit.getMobGoals().removeAllGoals(zombie);
        idle.track(zombie.getUniqueId(), Bukkit.getCurrentTick());
        alive.put(zombie.getUniqueId(), zombie);
        types.put(zombie.getUniqueId(), type);

        int headroom = Math.max(group.headroom(), (int) Math.ceil(zombie.getHeight()));
        int groundY = groundAt(at, headroom, group.maxRise(), group.maxDrop());
        if (groundY == SpawnAnimation.NO_GROUND) {
            zombie.remove();
            alive.remove(zombie.getUniqueId());
            idle.remove(zombie.getUniqueId());
            types.remove(zombie.getUniqueId());
            groupOf.remove(zombie.getUniqueId());
            emerging.remove(zombie.getUniqueId());
            Bukkit.getLogger().warning("Skipped zombie spawn (no safe surface) for type=" + type.name() + " at " + at);
            return false;
        }
        if (emergeTicks <= 0) {
            if (owned) waveOwned.add(zombie.getUniqueId());
            finish(zombie, type, groundY, route);
            return true;
        }
        if (owned) waveOwned.add(zombie.getUniqueId());
        beginEmerge(zombie, type, groundY, route);
        return true;
    }

    /** Fresh route state per zombie when its spawn group is bound to a map path. */
    private PathRoute routeFor(dev.laststand.map.SpawnGroup group) {
        String pathId = group.path();
        if (pathId == null || pathId.isBlank()) return null;
        MapPath path = arena.definition().path(pathId);
        if (path == null) {
            Bukkit.getLogger().warning("Spawn group " + group.id() + " references unknown path '" + pathId + "'");
            return null;
        }
        return new PathRoute(path.waypoints(), path.advanceRadius());
    }

    /** Surfaces the zombie and hands it to its goal. The old spawn tail, shared by instant spawns. */
    private void finish(Zombie zombie, ZombieType type, double surfaceY, PathRoute route) {
        if (!zombie.isValid()) return;
        ZombieVisuals.AttachResult result = visuals.attach(zombie, type);
        zombie.teleport(atY(zombie.getLocation(), surfaceY));
        zombie.setAI(true);
        zombie.setGravity(true);
        zombie.setCollidable(true);
        zombie.setSilent(false);
        switch (result) {
            case MODELLED -> {
                // ZombieVisuals already hid the vanilla body when every player has the pack;
                // otherwise the body stays visible until pack load completes. The model draws gear.
            }
            case NOT_AVAILABLE, FAILED -> {
                zombie.setInvisible(false);
                dress(zombie, type); // no model: show the vanilla look with type-appropriate gear
            }
        }
        zombie.setInvulnerable(false);
        zombie.setFallDistance(0);
        zombie.setFireTicks(0);
        zombie.setArmsRaised(false);
        Bukkit.getMobGoals().addGoal(zombie, 1,
                new ZombieGoal(goalKey, zombie, type, arena, hooks, idle, visuals, route));
        idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    private void beginEmerge(Zombie zombie, ZombieType type, int groundY, PathRoute route) {
        // Keep zombie invisible during emergence regardless of pack status.
        zombie.setInvisible(true);
        ZombieVisuals.AttachResult result = visuals.attach(zombie, type);
        if (result == ZombieVisuals.AttachResult.MODELLED) visuals.action(zombie.getUniqueId(), "spawn", 20);
        int lower = Math.max(arena.rules().arena().min().y(), arena.world().getMinHeight()) + 1;
        double depth = SpawnAnimation.depth(zombie.getHeight(), groundY - lower);
        if (depth < 0.25) {
            finish(zombie, type, groundY, route);
            return;
        }
        Block ground = arena.world().getBlockAt(zombie.getLocation().getBlockX(), groundY - 1,
                zombie.getLocation().getBlockZ());
        Emerge e = new Emerge(zombie, type, groundY, depth, Bukkit.getCurrentTick(),
                ground.getBlockData(), ground.getBlockData().getSoundGroup().getBreakSound(), route);
        emerging.put(zombie.getUniqueId(), e);
        zombie.teleport(atY(zombie.getLocation(), groundY - depth)); // hidden already: no visible frame
        emergeParticles(e, 0);
        if (emergeTask == null) emergeTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickEmerge, 1, 1);
    }

    private void tickEmerge() {
        long now = Bukkit.getCurrentTick();
        Iterator<Map.Entry<UUID, Emerge>> it = emerging.entrySet().iterator();
        while (it.hasNext()) {
            Emerge e = it.next().getValue();
            Zombie z = e.zombie;
            if (!z.isValid() || z.isDead() || !z.getWorld().equals(arena.world())) {
                it.remove();
                continue;
            }
            int elapsed = (int) (now - e.start);
            if (elapsed >= emergeTicks || elapsed > emergeTicks + 20) {
                it.remove();
                finish(z, e.type, e.groundY, e.route);
                continue;
            }
            z.teleport(atY(z.getLocation(),
                    e.groundY + SpawnAnimation.offsetY(elapsed, emergeTicks, e.depth)));
            if (!e.revealed && SpawnAnimation.revealed(elapsed, emergeTicks)) {
                e.revealed = true;
                if (!visuals.isModelled(z.getUniqueId())) z.setInvisible(false);
            }
            emergeParticles(e, elapsed);
            idle.progress(z.getUniqueId(), now);
        }
        if (emerging.isEmpty() && emergeTask != null) {
            emergeTask.cancel();
            emergeTask = null;
        }
    }

    private void emergeParticles(Emerge e, int elapsed) {
        Location at = atY(e.zombie.getLocation(), e.groundY + 0.05);
        if (!nearPlayers(at, 32)) return;
        arena.world().spawnParticle(Particle.BLOCK, at, 8, 0.3, 0.05, 0.3, e.groundData);
        if (elapsed == 0 || elapsed == emergeTicks / 2 || elapsed == emergeTicks - 1) {
            arena.world().playSound(at, e.breakSound, 0.8f,
                    0.6f + 0.2f * elapsed / Math.max(1, emergeTicks));
        }
    }

    /** Feet Y of the nearest standable spot, or NO_GROUND when none is found. */
    private int groundAt(Location at, int headroom, int maxRise, int maxDrop) {
        World world = at.getWorld();
        int x = at.getBlockX();
        int z = at.getBlockZ();
        IntPredicate solid = y -> {
            Block b = world.getBlockAt(x, y, z);
            return b.getType().isSolid() && !b.isLiquid();
        };
        IntPredicate clear = y -> {
            Block b = world.getBlockAt(x, y, z);
            return b.isPassable() && !b.isLiquid();
        };
        int start = at.getBlockY();
        int lower = Math.max(arena.rules().arena().min().y(), world.getMinHeight()) + 1;
        int groundY = SpawnAnimation.ground(start, Math.max(2, Math.min(maxDrop, start - lower)), Math.max(2, maxRise),
                Math.max(headroom, 2), solid, clear);
        if (groundY == SpawnAnimation.NO_GROUND) {
            if (!warnedNoGround) {
                warnedNoGround = true;
                Bukkit.getLogger().warning("A zombie spawn at " + at + " has no usable ground.");
            }
        }
        return groundY;
    }

    private boolean nearPlayers(Location at, double range) {
        double squared = range * range;
        for (Player p : at.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(at) <= squared) return true;
        }
        return false;
    }

    private static Location atY(Location from, double y) {
        Location l = from.clone();
        l.setY(y);
        return l;
    }

    private static void set(Zombie z, Attribute attribute, double value) {
        var instance = z.getAttribute(attribute);
        if (instance != null) instance.setBaseValue(value);
    }

    /**
     * Counts live zombies belonging to one spawn group. The count is derived from the live
     * entity id set joined to the group association map so it can never drift from lifecycle
     * removals the way a raw count of {@code groupOf.values()} did.
     */
    static int countGroupAlive(Set<UUID> liveIds, Map<UUID, String> groupOf, String groupId) {
        int count = 0;
        for (UUID id : liveIds) {
            if (groupId.equals(groupOf.get(id))) count++;
        }
        return count;
    }

    public Collection<Zombie> alive() {
        pruneExpiredCauses();
        alive.values().removeIf(z -> {
            if (z.isValid()) return false;
            UUID id = z.getUniqueId();
            emerging.remove(id);
            idle.remove(id);
            types.remove(id);
            groupOf.remove(id);
            visuals.release(id);
            if (waveOwned.remove(id)) hooks.onZombieDeath();
            return true;
        });
        return alive.values();
    }

    /** Drops a zombie the game removed itself: Entity#remove() fires no death event. */
    public void forget(Zombie zombie) {
        UUID id = zombie.getUniqueId();
        alive.remove(id);
        emerging.remove(id);
        idle.remove(id);
        types.remove(id);
        groupOf.remove(id);
        visuals.release(id);
        if (waveOwned.remove(id)) hooks.onZombieDeath();
    }

    /** Vanilla looks that tell the specials apart. */
    private void dress(Zombie z, ZombieType type) {
        var gear = z.getEquipment();
        switch (type) {
            case CLIMBER -> gear.setHelmet(new ItemStack(Material.LEATHER_HELMET));
            case BOMBER -> gear.setHelmet(new ItemStack(Material.CREEPER_HEAD));
            case BOSS -> {
                gear.setHelmet(new ItemStack(Material.IRON_HELMET));
                gear.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
            }
            case ARMORED -> {
                gear.setHelmet(new ItemStack(Material.IRON_HELMET));
                gear.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
                gear.setBoots(new ItemStack(Material.IRON_BOOTS));
            }
            case SPITTER -> gear.setHelmet(new ItemStack(Material.SLIME_BLOCK));
            case BOOMER -> gear.setHelmet(new ItemStack(Material.TNT));
            case TOXIC -> gear.setHelmet(new ItemStack(Material.LIME_STAINED_GLASS));
            case LONGARM -> gear.setItemInMainHand(new ItemStack(Material.BONE));
            case RIOT -> {
                gear.setHelmet(new ItemStack(Material.CHAINMAIL_HELMET));
                gear.setItemInOffHand(new ItemStack(Material.SHIELD));
            }
            case FLAMER -> gear.setHelmet(new ItemStack(Material.MAGMA_BLOCK));
            case ELECTRIC -> gear.setHelmet(new ItemStack(Material.SEA_LANTERN));
            case GUARDIAN -> {
                gear.setHelmet(new ItemStack(Material.GOLDEN_HELMET));
                gear.setChestplate(new ItemStack(Material.GOLDEN_CHESTPLATE));
            }
            default -> {}
        }
    }

    /** Attributes set at spawn: they do not render but the ground search reads the resulting height. */
    private void shape(Zombie z, ZombieType type) {
        switch (type) {
            case CRAWLER -> set(z, Attribute.SCALE, 0.6);
            case ARMORED -> set(z, Attribute.ARMOR, 14);
            case BOOMER -> set(z, Attribute.SCALE, 1.25);
            case LONGARM -> set(z, Attribute.SCALE, 1.15);
            case BOSS -> {
                set(z, Attribute.SCALE, bossScale);
                set(z, Attribute.KNOCKBACK_RESISTANCE, 0.8);
            }
            default -> {}
        }
    }

    /** What a zombie leaves behind when killed (not when the game removes it). */
    private void deathEffect(Zombie zombie, ZombieType type) {
        Location at = zombie.getLocation();
        if (type == ZombieType.BOOMER) {
            // Next tick: exploding inside a death event re-enters damage handling.
            // Track the task so clear()/stop can cancel it instead of leaving a blast
            // scheduled against a cleaned-up world.
            BukkitTask[] task = new BukkitTask[1];
            task[0] = Bukkit.getScheduler().runTask(plugin, () -> {
                pendingExplosions.remove(task[0]);
                if (at.getWorld() == null) return;
                at.getWorld().createExplosion(at.clone().add(0, 1, 0), 2.2f, false, true, zombie);
            });
            pendingExplosions.add(task[0]);
        } else if (type == ZombieType.TOXIC) {
            cloud(at, 3f, 140);
        } else if (type == ZombieType.SPITTER) {
            cloud(at, 1.8f, 80);
        }
    }

    private void cloud(Location at, float radius, int ticks) {
        clouds.removeIf(c -> !c.isValid());
        clouds.add(at.getWorld().spawn(at, AreaEffectCloud.class, c -> {
            c.setRadius(radius);
            c.setDuration(ticks);
            c.setRadiusPerTick(0);
            c.setWaitTime(10);
            c.setReapplicationDelay(20);
            c.setColor(Color.LIME);
            c.addCustomEffect(new PotionEffect(PotionEffectType.POISON, 60, 1), true);
            // Vanilla persists area_effect_cloud entities; without these a restart inside the
            // cloud's short lifetime leaves an orphaned, untraceable poison cloud (#168).
            c.setPersistent(false);
            c.addScoreboardTag("laststand");
        }));
    }

    @EventHandler(ignoreCancelled = true)
    public void onSpit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Snowball spit) || !(spit.getShooter() instanceof Zombie source)) return;
        if (!types.containsKey(source.getUniqueId()) && !source.getScoreboardTags().contains("laststand")) return;
        if (e.getHitEntity() instanceof org.bukkit.entity.Player player && hooks.canTarget(player)) {
            player.damage(3, source);
            player.addPotionEffect(new PotionEffect(PotionEffectType.POISON, 60, 0));
        }
    }

    /** A riot shield stops arrows and bolts from the front; hit it in the back or in melee. */
    @EventHandler(ignoreCancelled = true)
    public void onShield(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Projectile shot)
                || types.get(e.getEntity().getUniqueId()) != ZombieType.RIOT) return;
        var facing = ((Zombie) e.getEntity()).getEyeLocation().getDirection().setY(0);
        var incoming = shot.getVelocity().setY(0);
        if (facing.lengthSquared() > 0 && incoming.lengthSquared() > 0
                && facing.normalize().dot(incoming.normalize()) < -0.3) {
            e.setCancelled(true);
            e.getEntity().getWorld().playSound(e.getEntity().getLocation(), Sound.ITEM_SHIELD_BLOCK, 1f, 1f);
        }
    }

    public ZombieType type(Zombie zombie) { return types.get(zombie.getUniqueId()); }

    /** True for zombies this spawner manages, so weapons only damage the horde. */
    public boolean isManaged(Zombie zombie) {
        UUID id = zombie.getUniqueId();
        return alive.containsKey(id) || types.containsKey(id);
    }

    /** A surfaced, damageable horde member: utilities ignore zombies still emerging underground. */
    public boolean isTargetable(Zombie zombie) {
        return isManaged(zombie) && !emerging.containsKey(zombie.getUniqueId())
                && zombie.isValid() && !zombie.isDead() && !zombie.isInvulnerable();
    }

    /** Sends a stuck boss back to a spawn instead of deleting it. */
    public void relocate(Zombie zombie) {
        dev.laststand.map.SpawnGroup g = dev.laststand.map.SpawnSelector.groupFor(
                arena.definition(), spawnNight, spawnModifier, ZombieType.BOSS.name());
        if (g == null) {
            Bukkit.getLogger().warning("No eligible boss spawn group for night=" + spawnNight + " modifier=" + spawnModifier + "; keeping boss in place");
            idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
            return;
        }
        dev.laststand.core.BlockPos base = dev.laststand.map.SpawnSelector.location(g);
        int y = dev.laststand.map.MapWorldSupport.surfaceY(arena.world(), base.x(), base.z(), base.y(),
                g.maxDrop(), g.maxRise(), Math.max(g.headroom(), 3));
        if (y == Integer.MIN_VALUE) {
            Bukkit.getLogger().warning("No safe surface for boss relocation at " + base + "; keeping boss in place");
            idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
            return;
        }
        zombie.teleport(new Location(arena.world(), base.x() + 0.5, y, base.z() + 0.5));
        idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    /** Ticks since this zombie last moved, broke a block, hit a player or hit the shop. */
    public long idleTicks(Zombie zombie) {
        return idle.idleTicks(zombie.getUniqueId(), Bukkit.getCurrentTick());
    }

    public void clear() {
        if (emergeTask != null) {
            emergeTask.cancel();
            emergeTask = null;
        }
        // Cancel any boomer explosions still scheduled against this world.
        for (BukkitTask t : pendingExplosions) {
            if (t != null) t.cancel();
        }
        pendingExplosions.clear();
        // Wave-owned removals must reach the director or the running assault can never complete.
        int waveCount = waveOwned.size();
        emerging.clear();
        alive.values().forEach(Zombie::remove);
        clouds.forEach(AreaEffectCloud::remove);
        clouds.clear();
        alive.clear();
        idle.clear();
        types.clear();
        groupOf.clear();
        recentCauses.clear();
        waveOwned.clear();
        visuals.clear();
        for (int i = 0; i < waveCount; i++) hooks.onZombieDeath();
    }

    /** Bookkeeping-only clear for an already-unloaded world: cancels tasks and drops all maps
     *  without calling Entity#remove or BetterModel despawns against invalid entities (#169). */
    public void clearMemoryOnly() {
        if (emergeTask != null) {
            emergeTask.cancel();
            emergeTask = null;
        }
        for (BukkitTask t : pendingExplosions) {
            if (t != null) t.cancel();
        }
        pendingExplosions.clear();
        emerging.clear();
        clouds.clear();
        alive.clear();
        idle.clear();
        types.clear();
        groupOf.clear();
        recentCauses.clear();
        waveOwned.clear();
        visuals.clearMemoryOnly();
    }

    /** Turns daylight burning on/off for every living zombie. Zombies spawn with it off so they
     *  cannot burn before sunrise; sunrise enables it so the horde burns visibly instead of
     *  being swept away by the cleanup. */
    public void setBurnInDay(boolean burnInDay) {
        for (Zombie zombie : alive.values()) {
            if (zombie.isValid()) zombie.setShouldBurnInDay(burnInDay);
        }
    }

    /** Emerging zombies cannot be hurt: they are buried and defenceless. */
    @EventHandler
    public void onEmergeDamage(EntityDamageEvent e) {
        if (emerging.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onCombust(EntityCombustEvent e) {
        // Paper 26.3 has no SUNBURN damage cause; sunlight ignition is the plain combust event.
        if (e instanceof EntityCombustByBlockEvent || e instanceof EntityCombustByEntityEvent) return;
        if (!sunburn && arena.world().isDayTime() && alive.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    /** Bomber blasts do not thin out the horde or break map decorations. */
    @EventHandler(ignoreCancelled = true)
    public void onBlast(org.bukkit.event.entity.EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Zombie source && source.getScoreboardTags().contains("laststand")
                && types.containsKey(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecoration(org.bukkit.event.hanging.HangingBreakEvent e) {
        if (e.getCause() == org.bukkit.event.hanging.HangingBreakEvent.RemoveCause.EXPLOSION
                && e.getEntity().getWorld().equals(arena.world())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlinch(EntityDamageEvent e) {
        if (e.getEntity() instanceof Zombie z && alive.containsKey(z.getUniqueId())) {
            visuals.action(z.getUniqueId(), "damage", 5);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        UUID id = e.getEntity().getUniqueId();
        if (alive.remove(id) == null) return;
        boolean wasWaveOwned = waveOwned.remove(id);
        // Release the group association too, otherwise max-alive caps count this kill forever.
        groupOf.remove(id);
        ZombieType type = types.remove(id);
        boolean modelled = visuals.isModelled(id);
        String deathAnimation = dev.laststand.core.ZombieAnim.deathAnimation(
                e.getEntity() instanceof Zombie dead ? consumeDeathCause(dead) : null);
        if (type != null && modelled) visuals.corpse(e.getEntity().getLocation(), type, deathAnimation);
        visuals.release(id);
        // Safe only AFTER release: stops the vanilla death animation showing over the corpse model.
        if (modelled) e.getEntity().setInvisible(true);
        idle.remove(id);
        emerging.remove(id);
        e.getDrops().clear();
        e.setDroppedExp(0);
        var killer = e.getEntity().getKiller();
        if (type != null && killer != null) hooks.onKill(killer, type);
        if (type != null && e.getEntity() instanceof Zombie dead) deathEffect(dead, type);
        if (wasWaveOwned) hooks.onZombieDeath();
    }
}
