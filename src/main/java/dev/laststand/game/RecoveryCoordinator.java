package dev.laststand.game;

import dev.laststand.store.StateStore;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * Crash-safe recovery state machine for a saved player backup.
 *
 * <p>Stages are durable in state.yml: PREPARED means a restore may have started (so resume is
 * safe), APPLIED means the player state was restored and saved to disk (so cleanup only).
 */
public final class RecoveryCoordinator {
    public enum Result { OK, PENDING, FAILED }

    /** Restores match-modified attributes after a backup is applied. No-op in pure unit tests. */
    @FunctionalInterface
    public interface AttributeReset {
        void reset(Player player, double maxHealthBase, float walkSpeed);
    }

    private final StateStore store;
    private final String bootId;
    private final AttributeReset attributeReset;

    public RecoveryCoordinator(StateStore store, String bootId) {
        this(store, bootId, (player, health, speed) -> { });
    }

    public RecoveryCoordinator(StateStore store, String bootId, AttributeReset attributeReset) {
        this.store = store;
        this.bootId = bootId;
        this.attributeReset = attributeReset == null ? (p, h, s) -> { } : attributeReset;
    }

    public Result recover(Player player) {
        return recover(player, null);
    }

    public Result recover(Player player, Location destination) {
        UUID id = player.getUniqueId();
        StateStore.SavedPlayer saved = store.player(id);
        StateStore.RecoveryMarker marker = store.recoveryMarker(id);
        if (saved == null) {
            // Orphaned marker (e.g. backup removed but marker clear failed): clear it.
            if (marker != null && !store.clearRecoveryPending(id)) return Result.PENDING;
            return Result.OK;
        }
        if (marker != null && marker.stage() == StateStore.RecoveryStage.LEGACY) {
            if (marker.bootId() != null && marker.bootId().equals(bootId)) {
                // Legacy same-boot marker: preserve old semantics (cleanup only, no reapply).
                if (!store.markRecovery(id, StateStore.RecoveryStage.APPLIED, bootId)) return Result.PENDING;
            } else {
                // Legacy different/unknown boot: preserve old semantics (resume/reapply).
                if (!store.markRecovery(id, StateStore.RecoveryStage.PREPARED, bootId)) return Result.FAILED;
            }
            marker = store.recoveryMarker(id);
        }
        if (marker != null && marker.stage() == StateStore.RecoveryStage.APPLIED) {
            // Restored and player data persisted already; never reapply stale backup.
            if (store.removePlayer(id)) {
                store.clearRecoveryPending(id); // best-effort; orphan is handled on next join
                return Result.OK;
            }
            return Result.PENDING;
        }

        // PREPARED (resume after crash/failure) or fresh recovery.
        if (marker == null && !store.markRecovery(id, StateStore.RecoveryStage.PREPARED, bootId)) {
            return Result.FAILED;
        }

        ItemStack[] snapshot = player.getInventory().getContents().clone();
        Location before = player.getLocation().clone();
        GameMode beforeMode = player.getGameMode();
        boolean applied;
        try {
            applied = store.apply(player, saved, destination);
        } catch (RuntimeException e) {
            rollbackLive(player, snapshot, before, beforeMode);
            return Result.FAILED;
        }
        if (!applied) {
            rollbackLive(player, snapshot, before, beforeMode);
            return Result.FAILED;
        }
        // Reset Reinforced bonus HP / Quickstep speed before saveData() so the clean baselines are
        // what gets persisted to player.dat, breaking the crash-compounding path (#144).
        try {
            attributeReset.reset(player, saved.maxHealthBase(), saved.walkSpeed());
        } catch (RuntimeException e) {
            // Attribute reset is best-effort; inventory recovery and persistence still proceed.
        }
        try {
            player.saveData();
        } catch (RuntimeException e) {
            // Applied but not durably saved; keep PREPARED marker + backup for a safe retry.
            return Result.FAILED;
        }
        if (!store.markRecovery(id, StateStore.RecoveryStage.APPLIED, bootId)) {
            // PREPARED marker remains; retry will reapply/resume safely.
            return Result.FAILED;
        }
        if (store.removePlayer(id)) {
            store.clearRecoveryPending(id); // best-effort; orphan is handled on next join
            return Result.OK;
        }
        return Result.PENDING;
    }

    private static void rollbackLive(Player player, ItemStack[] snapshot, Location before, GameMode beforeMode) {
        try {
            player.getInventory().setContents(snapshot);
        } catch (RuntimeException ignored) {
            // Best effort: keep trying remaining rollback steps.
        }
        try {
            player.setGameMode(beforeMode);
        } catch (RuntimeException ignored) {
            // Best effort: keep trying remaining rollback steps.
        }
        try {
            if (before.getWorld() != null) player.teleport(before);
        } catch (RuntimeException ignored) {
            // Best effort: the original backup is still intact for a later retry.
        }
    }
}
