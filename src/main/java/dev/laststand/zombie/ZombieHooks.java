package dev.laststand.zombie;

import org.bukkit.entity.Player;

/** What zombies need to ask of the running game. */
public interface ZombieHooks {
    boolean canTarget(Player player);
    void hitShop(int multiplier);
    void onKill(Player killer, ZombieType type);
}
