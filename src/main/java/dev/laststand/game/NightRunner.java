package dev.laststand.game;

import dev.laststand.core.AssaultPlan;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;
import dev.laststand.core.WaveDirector;
import dev.laststand.zombie.SpecialMix;
import dev.laststand.zombie.ZombieSpawner;
import dev.laststand.zombie.ZombieType;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.Set;
import java.util.function.IntSupplier;
import org.bukkit.entity.Zombie;

/**
 * The per-second night director extracted from {@code Game} (issue #150): owns the
 * {@link WaveDirector}, the inter-assault break, the spawn budget loop and straggler culling.
 * {@code Game} keeps the match/day lifecycle, world fades and announcements; config values and
 * the standing count are supplied live so reloads keep working. Main thread only.
 */
final class NightRunner {
    private static final java.util.logging.Logger LOGGER =
            java.util.logging.Logger.getLogger(NightRunner.class.getName());

    @FunctionalInterface
    interface DirectorFactory {
        WaveDirector create(int night, int players, Modifier modifier);
    }

    private final Match match;
    private final ZombieSpawner zombies;
    private final Random random;
    private final IntSupplier standingCount;
    private final IntSupplier maxAlive;
    private final IntSupplier interAssaultBreakSeconds;
    private final IntSupplier glowSeconds;
    private final IntSupplier removeSeconds;
    private final DirectorFactory directorFactory;

    private WaveDirector director;
    private final Queue<ZombieType> specialWalkerQueue = new LinkedList<>();
    private final Set<ZombieType> warnedTypes = new HashSet<>();
    private int assaultBreakLeft;
    private int spawnFailures;
    private int totalAssaults;
    private int currentAssault;

    /**
     * A pending spawn that keeps failing is retried on every tick instead of being silently
     * dropped from the wave (#153); after this many consecutive failures the slot is given
     * up loudly so a permanently broken spawn group cannot stall the night forever.
     */
    static final int SPAWN_RETRY_LIMIT = 30;

    NightRunner(Match match, ZombieSpawner zombies, Random random, IntSupplier standingCount,
                IntSupplier maxAlive, IntSupplier interAssaultBreakSeconds,
                IntSupplier glowSeconds, IntSupplier removeSeconds) {
        this(match, zombies, random, standingCount, maxAlive, interAssaultBreakSeconds, glowSeconds,
                removeSeconds, WaveDirector::forNight);
    }

    NightRunner(Match match, ZombieSpawner zombies, Random random, IntSupplier standingCount,
                IntSupplier maxAlive, IntSupplier interAssaultBreakSeconds,
                IntSupplier glowSeconds, IntSupplier removeSeconds, DirectorFactory directorFactory) {
        this.match = match;
        this.zombies = zombies;
        this.random = random;
        this.standingCount = standingCount;
        this.maxAlive = maxAlive;
        this.interAssaultBreakSeconds = interAssaultBreakSeconds;
        this.glowSeconds = glowSeconds;
        this.removeSeconds = removeSeconds;
        this.directorFactory = directorFactory;
    }

    /** Starts a night's director and rolls the special-walker queue (replaces any old director). */
    void beginNight(int night, int players, Modifier modifier, Set<ZombieType> disabled) {
        director = directorFactory.create(night, players, modifier);
        totalAssaults = director.groupCount();
        currentAssault = 1;
        assaultBreakLeft = 0;
        spawnFailures = 0;
        warnedTypes.clear();
        specialWalkerQueue.clear();
        int totalWalkers = 0;
        for (var grp : AssaultPlan.groups(night, players, modifier)) totalWalkers += grp.walkers();
        specialWalkerQueue.addAll(SpecialMix.apply(night, totalWalkers, disabled, random));
    }

    /** Clears the director so a finished/stopped match cannot process the next night's tick. */
    void stop() {
        director = null;
    }

    int totalAssaults() { return totalAssaults; }

    int currentAssault() { return currentAssault; }

    void onZombieDeath() {
        if (director != null) director.onDeath();
    }

    /** Advances the assault/spawn/cull simulation; returns the match event when the night ends. */
    Match.Event tick() {
        if (director == null || director.nightComplete() || !match.coreObjectiveHealth().isAlive()) {
            return Match.Event.NONE;
        }
        if (assaultBreakLeft > 0) {
            assaultBreakLeft--;
            if (assaultBreakLeft == 0 && zombies.alive().isEmpty()
                    && director.currentAssault() < director.groupCount()) {
                advance();
            }
        } else if (director.groupComplete() && director.currentAssault() < director.groupCount()) {
            nextAssaultOrBreak();
        }

        spawnPending();
        if (assaultBreakLeft == 0) cullStragglers();

        if (director.groupComplete() && assaultBreakLeft == 0 && match.coreObjectiveHealth().isAlive()) {
            if (director.currentAssault() < director.groupCount()) {
                nextAssaultOrBreak();
            } else {
                return match.endNight();
            }
        }
        return Match.Event.NONE;
    }

    private void advance() {
        director.advance();
        currentAssault = director.currentAssault();
    }

    private void nextAssaultOrBreak() {
        int delay = interAssaultBreakSeconds.getAsInt();
        if (delay <= 0) {
            if (zombies.alive().isEmpty()) advance();
        } else {
            assaultBreakLeft = delay;
        }
    }

    private void spawnPending() {
        if (assaultBreakLeft != 0 || director.nightComplete() || !director.hasPending()) return;
        int alive = zombies.alive().size();
        int cap = maxAlive.getAsInt();
        while (director.hasPending() && alive < cap) {
            WaveDirector.SpawnType type = director.peekNext();
            if (type == null) break;
            ZombieType zt;
            if (type == WaveDirector.SpawnType.WALKER && !specialWalkerQueue.isEmpty()) {
                zt = specialWalkerQueue.poll();
            } else {
                zt = toZombieType(type);
            }
            double hm = director.currentHealthMultiplier();
            int standing = standingCount.getAsInt();
            boolean boss = (type == WaveDirector.SpawnType.BOSS);
            boolean ok = boss
                    ? zombies.spawn(zt, hm * (0.5 + 0.25 * Math.max(1, standing)), true, standing)
                    : zombies.spawn(zt, hm, true, standing);
            if (ok) {
                director.confirmSpawn();
                alive++;
                spawnFailures = 0;
            } else {
                // Keep the slot pending and retry on the next tick: a failed spawn must never
                // silently shrink the wave or hand out a free win (#153). Only give up after
                // sustained failure so a permanently broken group cannot stall the night.
                spawnFailures++;
                if (spawnFailures == 1) warnSpawnBlocked(zt);
                if (spawnFailures >= SPAWN_RETRY_LIMIT) {
                    LOGGER.warning("Dropping pending " + zt.name()
                            + " spawn after " + spawnFailures + " failed attempts (night="
                            + match.night() + ", group=" + currentAssault + "/" + totalAssaults + ")");
                    director.skipPending();
                    spawnFailures = 0;
                } else {
                    break;
                }
            }
        }
    }

    /** One warning per zombie type per night when its spawns keep failing (e.g. no eligible group). */
    private void warnSpawnBlocked(ZombieType type) {
        if (!warnedTypes.add(type)) return;
        LOGGER.warning("Zombie type " + type.name()
                + " cannot spawn (no eligible group or surface?); retrying every second for up to "
                + SPAWN_RETRY_LIMIT + " attempts before the slot is dropped");
    }

    /** The per-second drip: a pure count from the curve, capped by max-alive, drawn from the night's mix. */
    private static ZombieType toZombieType(WaveDirector.SpawnType type) {
        return switch (type) {
            case WALKER -> ZombieType.WALKER;
            case CLIMBER -> ZombieType.CLIMBER;
            case RUNNER -> ZombieType.RUNNER;
            case BOMBER -> ZombieType.BOMBER;
            case BOSS -> ZombieType.BOSS;
        };
    }

    /** Glow then remove zombies that stopped making progress; a boss is relocated instead. */
    private void cullStragglers() {
        long removeTicks = removeSeconds.getAsInt() * 20L;
        long glowTicks = glowSeconds.getAsInt() * 20L;
        // Snapshot: forget() removes entries from the same live map alive() returns.
        for (Zombie z : List.copyOf(zombies.alive())) {
            long idle = zombies.idleTicks(z);
            if (idle >= removeTicks) {
                if (zombies.type(z) == ZombieType.BOSS) zombies.relocate(z);
                else { zombies.forget(z); z.remove(); }
            } else {
                z.setGlowing(idle >= glowTicks); // clears again once it makes progress
            }
        }
    }
}
