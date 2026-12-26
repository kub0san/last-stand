package dev.laststand.zombie;

import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;

/** What zombies need to ask of the running game. */
public interface ZombieHooks {
    boolean canTarget(Player player);
    void hitShop(int multiplier);
    void onKill(Player killer, ZombieType type);

    /** Called when the game removes a zombie itself, so the spawner can drop its bookkeeping. */
    default void forget(Zombie zombie) {}

    /** Called when any zombie dies, so the Wave Director can track group progress. */
    default void onZombieDeath() {}
}
