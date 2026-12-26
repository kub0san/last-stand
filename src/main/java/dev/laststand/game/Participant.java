package dev.laststand.game;

import dev.laststand.core.PerkRules;
import dev.laststand.store.StateStore;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.ItemStack;

final class Participant {
    enum State { STANDING, DOWNED, OUT }

    final Player player;
    State state = State.STANDING;
    int bleedLeft, reviveProgress;
    private final StateStore store;
    private ItemStack[] inventory;
    private Location location;
    private GameMode mode;
    /** Perk loadout snapshotted at match start; immutable during the match. */
    private PerkProfile perkLoadout;
    /** Adrenaline damage-reduction ticks remaining, or 0. */
    private int adrenalineTicks;

    Participant(Player player, StateStore store) {
        this.player = player;
        this.store = store;
    }

    /**
     * Persists the pre-match inventory. The caller clears the live inventory only after this
     * returns true.
     *
     * @return false when the backup could not be written; the live inventory is then left
     *         untouched so the player cannot lose it by entering the match.
     */
    boolean save() {
        ItemStack[] contents = player.getInventory().getContents().clone();
        Location location = player.getLocation();
        GameMode mode = player.getGameMode();
        if (!store.savePlayer(player.getUniqueId(), contents, location, mode)) {
            return false;
        }
        inventory = contents;
        this.location = location;
        this.mode = mode;
        return true;
    }

    /** Clears the live inventory after the backup has been confirmed on disk. */
    void clearInventory() {
        player.getInventory().clear();
    }

    StateStore.PlayerSave capture() {
        return new StateStore.PlayerSave(player.getUniqueId(),
                player.getInventory().getContents().clone(), player.getLocation(), player.getGameMode());
    }

    void installSaved(StateStore.PlayerSave save) {
        this.inventory = save.contents();
        this.location = save.location();
        this.mode = save.mode();
    }

    /** Set the perk loadout snapshotted at match start. Stores a defensive copy. */
    void setPerkLoadout(PerkProfile loadout) {
        this.perkLoadout = loadout == null ? null : loadout.sanitized();
    }

    /** @return a defensive copy of the snapshotted perk loadout, or null if not yet snapshotted */
    PerkProfile perkLoadout() { return perkLoadout == null ? null : perkLoadout.sanitized(); }

    /**
     * Restores the last saved state and removes the backup only after the restore succeeded.
     *
     * @return false when the backup had to be kept (unloaded world, failed teleport, or the
     *         removal write failed). The caller should keep retrying on the next join.
     */
    boolean restore() {
        return restoreTo(null);
    }

    /**
     * Restores inventory/mode and teleports to {@code destination} when provided, otherwise to the
     * saved pre-match location.
     */
    boolean restoreTo(Location destination) {
        if (inventory == null) {
            if (destination != null) return player.teleport(destination);
            return true;
        }
        StateStore.SavedPlayer saved = snapshot();
        if (!store.apply(player, saved, destination)) return false;
        if (!store.removePlayer(player.getUniqueId())) return false;
        inventory = null;
        return true;
    }

    private StateStore.SavedPlayer snapshot() {
        Map<Integer, ItemStack> items = new HashMap<>();
        for (int slot = 0; slot < inventory.length; slot++) {
            ItemStack item = inventory[slot];
            if (item != null && !item.isEmpty()) items.put(slot, item);
        }
        return new StateStore.SavedPlayer(items, location.getWorld().getName(), location.getX(), location.getY(),
                location.getZ(), location.getYaw(), location.getPitch(), mode);
    }

    void stand(Location at, double health) {
        state = State.STANDING;
        normal();
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(at);
        applyMaxHealth();
        player.setHealth(health);
        player.setFoodLevel(20);
        player.setFireTicks(0);
    }

    void down(int seconds) {
        state = State.DOWNED;
        bleedLeft = seconds;
        reviveProgress = 0;
        player.setHealth(2);
        player.setFireTicks(0);
        player.setWalkSpeed(0f);
        Game.setAttribute(player, Attribute.JUMP_STRENGTH, 0);
        player.setGlowing(true);
        player.setPose(Pose.SWIMMING); // crawl look; normal() puts it back
    }

    void out() {
        state = State.OUT;
        normal();
        player.setGameMode(GameMode.SPECTATOR);
    }

    void heal() {
        applyMaxHealth();
        player.setHealth(maxHealth());
        player.setFoodLevel(20);
    }

    /** Maximum health including Reinforced; also keeps the attribute in sync. */
    double maxHealth() {
        return PerkRules.maximumHealth(20, has("def_reinforced"));
    }

    private void applyMaxHealth() {
        var attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr != null) attr.setBaseValue(maxHealth());
    }

    boolean has(String perkId) {
        return perkLoadout != null && perkLoadout.has(perkId);
    }

    /** Starts the Adrenaline damage-reduction window after a revive. */
    void grantAdrenaline() {
        adrenalineTicks = PerkRules.ADRENALINE_DURATION_SECONDS;
    }

    /** Decrements per-buff timers once per game second. */
    void tickPerkTimers() {
        if (adrenalineTicks > 0) adrenalineTicks--;
    }

    boolean hasAdrenaline() { return adrenalineTicks > 0; }

    void give(List<ItemStack> items) {
        items.forEach(i -> player.getInventory().addItem(i));
    }

    void normal() {
        player.setWalkSpeed(0.2f);
        Game.setAttribute(player, Attribute.JUMP_STRENGTH, 0.42);
        player.setGlowing(false);
        player.setPose(Pose.STANDING);
    }
}
