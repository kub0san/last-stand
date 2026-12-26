package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/** Tracks assault group progression within a single night. Pure rules, no Bukkit. */
public final class WaveDirector {

    private final List<AssaultGroup> groups;
    private int currentGroupIndex = 0;
    private int pendingWalkers, pendingClimbers, pendingRunners, pendingBombers, pendingBosses;
    private int aliveInGroup = 0;
    private boolean nightComplete = false;
    private int totalSpawned = 0;
    private long groupStartTick = 0;

    public WaveDirector(List<AssaultGroup> groups) {
        this.groups = new ArrayList<>(groups);
        if (this.groups.isEmpty()) {
            nightComplete = true;
        } else {
            enqueueGroup(this.groups.get(0));
        }
    }

    private void enqueueGroup(AssaultGroup group) {
        pendingWalkers = group.walkers();
        pendingClimbers = group.climbers();
        pendingRunners = group.runners();
        pendingBombers = group.bombers();
        pendingBosses = group.bosses();
        aliveInGroup = 0;
        totalSpawned = 0;
    }

    /** Number of assault groups this night. */
    public int groupCount() { return groups.size(); }

    /** 1-based index of the current assault group. */
    public int currentAssault() { return nightComplete ? groups.size() : currentGroupIndex + 1; }

    /** The current group's composition, or null if night is complete. */
    public AssaultGroup currentGroup() {
        if (nightComplete || currentGroupIndex >= groups.size()) return null;
        return groups.get(currentGroupIndex);
    }

    /** Health multiplier for the current group. */
    public double currentHealthMultiplier() {
        AssaultGroup g = currentGroup();
        return g == null ? 1.0 : g.healthMultiplier();
    }

    /** True when there are still zombies to spawn for the current group. */
    public boolean hasPending() {
        return pendingWalkers > 0 || pendingClimbers > 0 || pendingRunners > 0
                || pendingBombers > 0 || pendingBosses > 0;
    }

    /** Number of spawns still queued for the current group. */
    public int pendingCount() {
        return pendingWalkers + pendingClimbers + pendingRunners + pendingBombers + pendingBosses;
    }

    /** Number of living members of the current group. */
    public int aliveCount() { return aliveInGroup; }

    /** Returns the next zombie type to spawn, or null if queue is empty.
     *  Does NOT update alive count — caller must call onSpawn() after. */
    public SpawnType peekNext() {
        if (pendingWalkers > 0) return SpawnType.WALKER;
        if (pendingClimbers > 0) return SpawnType.CLIMBER;
        if (pendingRunners > 0) return SpawnType.RUNNER;
        if (pendingBombers > 0) return SpawnType.BOMBER;
        if (pendingBosses > 0) return SpawnType.BOSS;
        return null;
    }

    /** Consume the next pending spawn slot. Returns the type spawned. */
    public SpawnType consumeNext() {
        SpawnType t = peekNext();
        if (t == null) return null;
        switch (t) {
            case WALKER -> pendingWalkers--;
            case CLIMBER -> pendingClimbers--;
            case RUNNER -> pendingRunners--;
            case BOMBER -> pendingBombers--;
            case BOSS -> pendingBosses--;
        }
        aliveInGroup++;
        totalSpawned++;
        return t;
    }

    /** Called when a zombie dies or is removed (including culling). */
    public void onDeath() {
        if (aliveInGroup > 0) aliveInGroup--;
    }

    /** True when the current group has no pending spawns and no alive members
     *  (and at least one was spawned). */
    public boolean groupComplete() {
        if (nightComplete) return true;
        return !hasPending() && aliveInGroup <= 0 && totalSpawned > 0;
    }

    /** True when all groups are resolved. */
    public boolean nightComplete() { return nightComplete; }

    /**
     * Advance to the next group. Returns true if advanced, false if night is
     * complete. Must only be called when groupComplete() is true.
     */
    public boolean advance() {
        if (nightComplete) return false;
        currentGroupIndex++;
        if (currentGroupIndex >= groups.size()) {
            nightComplete = true;
            return false;
        }
        enqueueGroup(groups.get(currentGroupIndex));
        return true;
    }

    /** Force-complete the current group (stuck recovery). */
    public void forceComplete() {
        pendingWalkers = 0;
        pendingClimbers = 0;
        pendingRunners = 0;
        pendingBombers = 0;
        pendingBosses = 0;
        aliveInGroup = 0;
    }

    /** Set the tick at which the current group started (for timeout). */
    public void setGroupStartTick(long tick) { groupStartTick = tick; }
    public long groupStartTick() { return groupStartTick; }

    /** Create a director for a given night. */
    public static WaveDirector forNight(int night, int players) {
        return new WaveDirector(AssaultPlan.groups(night, players));
    }

    public enum SpawnType { WALKER, CLIMBER, RUNNER, BOMBER, BOSS }
}