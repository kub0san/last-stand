package dev.laststand.game;

import dev.laststand.store.StateStore;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Coordinates crash recovery so an unresolved backup is never silently reapplied.
 *
 * <p>The first attempt applies the backup and marks it pending with the current boot id before
 * removing it. If removal fails, later joins in the same boot retry removal without reapplying
 * the stale snapshot; a new boot reapplies it because the player may not have the restored
 * inventory after a restart.
 */
public final class RecoveryCoordinator {
    public enum Result { OK, PENDING, FAILED }

    private final StateStore store;
    private final String bootId;

    public RecoveryCoordinator(StateStore store, String bootId) {
        this.store = store;
        this.bootId = bootId;
    }

    public Result recover(Player player) {
        return recover(player, null);
    }

    public Result recover(Player player, Location destination) {
        UUID id = player.getUniqueId();
        StateStore.SavedPlayer saved = store.player(id);
        String pendingBoot = store.pendingBootId(id);
        if (saved == null) {
            // Marker without a backup (e.g. the marker write after a successful delete failed).
            if (pendingBoot != null) store.clearRecoveryPending(id);
            return Result.OK;
        }
        if (pendingBoot != null && pendingBoot.equals(bootId)) {
            // Already restored in this boot: retry deletion, never reapply the stale backup.
            if (store.removePlayer(id)) {
                store.clearRecoveryPending(id);
                return Result.OK;
            }
            return Result.PENDING;
        }
        if (!store.apply(player, saved, destination)) return Result.FAILED;
        if (!store.markRecoveryPending(id, bootId)) return Result.FAILED;
        if (store.removePlayer(id)) {
            store.clearRecoveryPending(id);
            return Result.OK;
        }
        return Result.PENDING;
    }
}
