package dev.laststand.game;

import dev.laststand.store.StateStore;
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

    Participant(Player player, StateStore store) {
        this.player = player;
        this.store = store;
    }

    void save() {
        inventory = player.getInventory().getContents().clone();
        location = player.getLocation();
        mode = player.getGameMode();
        store.savePlayer(player.getUniqueId(), inventory, location, mode);
        player.getInventory().clear();
    }

    void restore() {
        if (inventory == null) return;
        normal();
        player.getInventory().setContents(inventory);
        player.teleport(location);
        player.setGameMode(mode);
        heal();
        inventory = null;
        store.removePlayer(player.getUniqueId()); // only after the state is back on the player
    }

    void stand(Location at, double health) {
        state = State.STANDING;
        normal();
        player.setGameMode(GameMode.SURVIVAL);
        player.teleport(at);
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
        player.setHealth(20);
        player.setFoodLevel(20);
    }

    void give(List<ItemStack> items) {
        items.forEach(i -> player.getInventory().addItem(i));
    }

    private void normal() {
        player.setWalkSpeed(0.2f);
        Game.setAttribute(player, Attribute.JUMP_STRENGTH, 0.42);
        player.setGlowing(false);
        player.setPose(Pose.STANDING);
    }
}
