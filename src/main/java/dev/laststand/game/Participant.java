package dev.laststand.game;

import java.util.List;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

final class Participant {
    enum State { STANDING, DOWNED, OUT }

    final Player player;
    State state = State.STANDING;
    int bleedLeft, reviveProgress;
    private ItemStack[] inventory;
    private Location location;
    private GameMode mode;

    Participant(Player player) { this.player = player; }

    void save() {
        inventory = player.getInventory().getContents().clone();
        location = player.getLocation();
        mode = player.getGameMode();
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
    }
}
