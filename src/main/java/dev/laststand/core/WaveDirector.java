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
     *  Does NOT consume — caller must call confirmSpawn() after successful creation. */
    public SpawnType peekNext() {
        if (pendingWalkers > 0) return SpawnType.WALKER;
        if (pendingClimbers > 0) return SpawnType.CLIMBER;
        if (pendingRunners > 0) return SpawnType.RUNNER;
        if (pendingBombers > 0) return SpawnType.BOMBER;
        if (pendingBosses > 0) return SpawnType.BOSS;
        return null;
    }

    /** Consume the next pending slot after a successful spawn. */
    public void confirmSpawn() {
        SpawnType t = peekNext();
        if (t == null) return;
        switch (t) {
            case WALKER -> pendingWalkers--;
            case CLIMBER -> pendingClimbers--;
            case RUNNER -> pendingRunners--;
            case BOMBER -> pendingBombers--;
            case BOSS -> pendingBosses--;
        }
        aliveInGroup++;

    }

    /** Called when a zombie dies or is removed (including culling). */
    public void onDeath() {
        if (aliveInGroup > 0) aliveInGroup--;
    }

    /** True when the current group has no pending spawns and no alive members
     *  (and at least one was spawned). */
    public boolean groupComplete() {
        if (nightComplete) return true;
        return !hasPending() && aliveInGroup <= 0;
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

    /** Remove the next pending slot without incrementing alive (spawn failed). */
    public void skipPending() {
        SpawnType t = peekNext();
        if (t == null) return;
        switch (t) {
            case WALKER -> pendingWalkers--;
            case CLIMBER -> pendingClimbers--;
            case RUNNER -> pendingRunners--;
            case BOMBER -> pendingBombers--;
            case BOSS -> pendingBosses--;
        }
        // counted as resolved
    }
    public void forceComplete() {
        pendingWalkers = 0;
        pendingClimbers = 0;
        pendingRunners = 0;
        pendingBombers = 0;
        pendingBosses = 0;
        aliveInGroup = 0;
    }

    /** Set the tick at which the current group started (for timeout). */

    /** Create a director for a given night. */
    public static WaveDirector forNight(int night, int players) {
        return forNight(night, players, Modifier.NONE);
    }

    public static WaveDirector forNight(int night, int players, Modifier modifier) {
        return new WaveDirector(AssaultPlan.groups(night, players, modifier));
    }

    public enum SpawnType { WALKER, CLIMBER, RUNNER, BOMBER, BOSS }
}
