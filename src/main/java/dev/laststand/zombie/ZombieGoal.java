package dev.laststand.zombie;

import com.destroystokyo.paper.entity.Pathfinder;
import com.destroystokyo.paper.entity.ai.Goal;
import com.destroystokyo.paper.entity.ai.GoalKey;
import com.destroystokyo.paper.entity.ai.GoalType;
import dev.laststand.arena.Arena;
import dev.laststand.core.BlockPos;
import dev.laststand.core.IdleTracker;
import dev.laststand.core.PathPolicy;
import dev.laststand.core.PathRoute;
import dev.laststand.core.StepProgress;
import dev.laststand.core.StuckDetector;
import java.util.Comparator;
import java.util.EnumSet;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

/** The only AI a Last Stand zombie has. Timing uses server ticks, not goal calls. */
final class ZombieGoal implements Goal<Zombie> {
    private static final double AGGRO = 10, CORE_REACH = 1.8, PROGRESS_DISTANCE = 0.75;

    private final GoalKey<Zombie> key;
    private final Zombie zombie;
    private final ZombieType type;
    private final Arena arena;
    private final IdleTracker idle;
    private final ZombieVisuals visuals;
    private final StuckDetector stuck = new StuckDetector(0.75, 60);
    private Player target;
    private long nextPath, nextAttack, nextClaw, nextShopHit;
    private final ZombieHooks hooks;
    private boolean climbing;
    private long fuse; // 0 = not lit
    private final Abilities abilities;
    private double sampleX, sampleZ;
    private boolean sampled;
    private double lastGroundY = Double.NaN;
    private Location lastGoal;
    private long lastRepath = Long.MIN_VALUE / 2;
    private boolean targetChanged = true;
    private final PathRoute route;

    ZombieGoal(GoalKey<Zombie> key, Zombie zombie, ZombieType type, Arena arena,
               ZombieHooks hooks, IdleTracker idle, ZombieVisuals visuals, PathRoute route) {
        this.hooks = hooks;
        this.idle = idle;
        this.key = key;
        this.zombie = zombie;
        this.type = type;
        this.visuals = visuals;
        this.abilities = new Abilities(zombie, type, visuals);
        this.arena = arena;
        this.route = route;
    }

    @Override public boolean shouldActivate() { return true; }
    @Override public GoalKey<Zombie> getKey() { return key; }
    @Override public EnumSet<GoalType> getTypes() { return EnumSet.of(GoalType.MOVE, GoalType.LOOK); }

    @Override
    public void tick() {
        long now = Bukkit.getCurrentTick();
        if (fuse > 0) {
            idle.progress(zombie.getUniqueId(), now);
            if (now >= fuse) explode();
            return;
        }
        boolean repathDue = now >= nextPath;
        if (repathDue) {
            nextPath = now + 20;
            Player next = chooseTarget();
            if (next != target) {
                stuck.reset();
                targetChanged = true;
            }
            target = next;
        }
        if (target != null && !attackable(target)) {
            target = null;
            targetChanged = true;
        }

        Location here = zombie.getLocation();
        Location goal;
        double objectiveReach = CORE_REACH;
        String objectiveId = null;
        if (target != null) {
            goal = target.getLocation();
        } else {
            Location waypoint = nextRouteGoal(here);
            if (waypoint != null) {
                goal = waypoint;
            } else {
                // Route finished (or none): path to the nearest alive required objective (issue #51),
                // falling back to the arena core when the game provides no registry target.
                ObjectiveTarget obj = hooks.objectiveTarget(here);
                if (obj != null) {
                    goal = obj.location();
                    objectiveReach = obj.reach();
                    objectiveId = obj.id();
                } else {
                    goal = arena.core();
                }
            }
        }
        markMovement(here, now);
        Vector toGoal = goal.toVector().subtract(here.toVector()).setY(0);
        double distance = toGoal.length();

        if (abilities.tick(now, this::attackable, goal)) {
            idle.progress(zombie.getUniqueId(), now);
            stuck.reset();
            return;
        }

        if (target != null && here.distanceSquared(goal) <= type.reach() * type.reach() && zombie.hasLineOfSight(target)) {
            zombie.lookAt(target);
            if (type.explodes) {
                ignite(now);
                return;
            }
            if (now >= nextAttack) {
                nextAttack = now + 20;
                zombie.swingMainHand();
                visuals.action(zombie.getUniqueId(), "attack", 10);
                zombie.attack(target);
                idle.progress(zombie.getUniqueId(), now);
            }
            stuck.reset();
            return;
        }
        boolean atBase = route == null || route.finished();
        if (target == null && atBase && distance <= objectiveReach) {
            zombie.getPathfinder().stopPathfinding();
            if (now >= nextShopHit) {
                nextShopHit = now + 20;
                zombie.swingMainHand();
                visuals.action(zombie.getUniqueId(), "attack", 10);
                if (objectiveId != null) {
                    hooks.hitObjective(objectiveId, type.shopDamage);
                } else {
                    hooks.hitShop(type.shopDamage);
                }
                idle.progress(zombie.getUniqueId(), now);
            }
            stuck.reset();
            return;
        }

        Vector dir = distance > 0.01 ? toGoal.normalize() : new Vector(0, 0, 0);
        if (type.climbs && distance > 0.01 && climb(here, dir, distance, repathDue, goal.getY())) {
            return;
        }

        boolean goalMoved = lastGoal == null || lastGoal.distanceSquared(goal) > 4;
        if (PathPolicy.shouldRepath(targetChanged, goalMoved, zombie.getPathfinder().hasPath(),
                now - lastRepath)) {
            zombie.getPathfinder().moveTo(goal, 1.0);
            lastGoal = goal.clone();
            lastRepath = now;
            targetChanged = false;
        }
        if (stuck.progress(distance, now) && now >= nextClaw) {
            nextClaw = now + 20;
            Block obstacle = obstacle(here, dir);
            if (obstacle == null) {
                stuck.reset(); // map stairs are not a wall: let the path do its job
            } else if (type.explodes) {
                ignite(now);
            } else {
                claw(obstacle);
            }
        }
    }

    /** Horizontal movement or a grounded net gain in Y since the last sample; jump-bobbing does not count. */
    private void markMovement(Location here, long now) {
        boolean onGround = zombie.isOnGround();
        boolean horizontal = sampled
                && Math.hypot(here.getX() - sampleX, here.getZ() - sampleZ) > PROGRESS_DISTANCE;
        if (!sampled || horizontal || StepProgress.advanced(lastGroundY, here.getY(), onGround)) {
            idle.progress(zombie.getUniqueId(), now);
            sampleX = here.getX();
            sampleZ = here.getZ();
            sampled = true;
        }
        if (onGround) lastGroundY = here.getY();
    }

    /** Advances the route when this zombie reached the current waypoint; null once the route is done. */
    private Location nextRouteGoal(Location here) {
        if (route == null || route.finished()) return null;
        route.update(here.getX(), here.getY(), here.getZ());
        if (route.finished()) return null;
        BlockPos wp = route.current();
        return new Location(arena.world(), wp.x() + 0.5, wp.y(), wp.z() + 0.5);
    }

    /** Non-climbers skip players they cannot path to, so pillaring up does not stall them. */
    private Player chooseTarget() {
        Player nearest = arena.world().getPlayers().stream()
                .filter(this::attackable)
                .filter(p -> p.getLocation().distanceSquared(zombie.getLocation()) <= AGGRO * AGGRO)
                .min(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(zombie.getLocation())))
                .orElse(null);
        if (nearest == null || type.climbs) return nearest;
        Pathfinder.PathResult path = zombie.getPathfinder().findPath(nearest.getLocation());
        return path != null && path.canReachFinalPoint() ? nearest : null;
    }

    private boolean attackable(Player p) {
        return p.isOnline() && !p.isDead() && hooks.canTarget(p) && p.getWorld().equals(zombie.getWorld())
                && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE);
    }

    /** Heads straight for a player-built wall in the way and goes over it. */
    private boolean climb(Location here, Vector dir, double distance, boolean repath, double goalY) {
        // While climbing, probe at the feet; to start, probe at head height (2+ high walls).
        RayTraceResult hit = arena.world().rayTraceBlocks(here.clone().add(0, climbing ? 0.1 : 1.5, 0),
                dir, Math.min(16, distance), FluidCollisionMode.NEVER, true);
        Block wall = hit == null ? null : hit.getHitBlock();
        if (wall == null || !arena.isPlaced(wall)) {
            Block below = here.clone().subtract(0, 1, 0).getBlock();
            if (arena.isPlaced(below) && here.getY() > goalY + 2) {
                zombie.setVelocity(dir.clone().multiply(0.3).setY(0)); // walk off the wall top
                idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
                stuck.reset();
                return true;
            }
            if (climbing) zombie.setVelocity(dir.clone().multiply(0.25).setY(0.2)); // over the lip
            climbing = false;
            return false;
        }
        Vector face = hit.getHitPosition();
        double gap = Math.hypot(face.getX() - here.getX(), face.getZ() - here.getZ());
        if (gap > 1.0) {
            climbing = false;
            if (!repath) return false;
            Location foot = new Location(arena.world(), face.getX() - dir.getX() * 0.5, here.getY(),
                    face.getZ() - dir.getZ() * 0.5);
            zombie.getPathfinder().moveTo(foot, 1.0);
            return true;
        }
        Block ceiling = here.clone().add(0, 2.1, 0).getBlock();
        if (!ceiling.isPassable()) { // overhang: fall back to clawing
            climbing = false;
            return false;
        }
        climbing = true;
        zombie.getPathfinder().stopPathfinding();
        zombie.setVelocity(dir.clone().multiply(0.1).setY(0.25));
        idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
        stuck.reset();
        return true;
    }

    /** Two seconds of warning, so players can kill the bomber or move away. */
    private void ignite(long now) {
        fuse = now + 40;
        zombie.getPathfinder().stopPathfinding();
        zombie.setGlowing(true);
        visuals.action(zombie.getUniqueId(), "fuse", 40);
        arena.world().playSound(zombie.getLocation(), Sound.ENTITY_TNT_PRIMED, 1.5f, 1f);
    }

    /** BuildListener limits the block damage to player-placed blocks. */
    private void explode() {
        Location at = zombie.getLocation().add(0, 1, 0);
        arena.world().createExplosion(at, 2.5f, false, true, zombie);
        hooks.forget(zombie);
        zombie.remove();
    }

    private void claw(Block block) {
        zombie.swingMainHand();
        visuals.action(zombie.getUniqueId(), "claw", 12);
        int needed = arena.toughness(block.getType());
        int hits = 0;
        for (int i = 0; i < type.claw; i++) hits = arena.placed().hit(Arena.pos(block));
        idle.progress(zombie.getUniqueId(), Bukkit.getCurrentTick());
        Location at = block.getLocation();
        boolean broken = hits >= needed;
        float progress = broken ? 0f : (float) hits / needed;
        int crackId = -(Math.abs(at.hashCode() % 1_000_000) + 1);
        arena.world().getPlayers().forEach(p -> p.sendBlockDamage(at, progress, crackId));
        var sounds = block.getBlockData().getSoundGroup();
        arena.world().playSound(at, broken ? sounds.getBreakSound() : sounds.getHitSound(), 1f, 1f);
        if (broken) {
            arena.placed().remove(Arena.pos(block));
            block.setType(Material.AIR);
        }
    }

    /** First player-placed block ahead, then beside, then overhead. */
    private Block obstacle(Location here, Vector dir) {
        Vector[] offsets = {
                dir.clone().multiply(1.1), dir.clone().multiply(1.1).setY(1),
                new Vector(0.7, 0, 0), new Vector(-0.7, 0, 0), new Vector(0, 0, 0.7), new Vector(0, 0, -0.7),
                new Vector(0.7, 1, 0), new Vector(-0.7, 1, 0), new Vector(0, 1, 0.7), new Vector(0, 1, -0.7),
                new Vector(0, 2, 0), dir.clone().multiply(1.1).setY(2)
        };
        for (Vector offset : offsets) {
            Block b = here.clone().add(offset).getBlock();
            if (arena.isPlaced(b)) return b;
        }
        return null;
    }
}
