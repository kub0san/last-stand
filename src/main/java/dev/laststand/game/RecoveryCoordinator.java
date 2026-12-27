package dev.laststand.game;

import dev.laststand.store.StateStore;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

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
        // Never mutate the live inventory before the pending marker is durable: if the marker
        // write fails, a later retry could reapply this stale snapshot over any changes made
        // since the first attempt. Snapshot first so the apply can be rolled back if marking fails.
        ItemStack[] snapshot = player.getInventory().getContents().clone();
        if (!store.apply(player, saved, destination)) return Result.FAILED;
        if (!store.markRecoveryPending(id, bootId)) {
            // Roll back the live inventory so nothing is lost; the backup stays for retry.
            player.getInventory().setContents(snapshot);
            return Result.FAILED;
        }
        if (store.removePlayer(id)) {
            store.clearRecoveryPending(id);
            return Result.OK;
        }
        return Result.PENDING;
    }
}
