package dev.laststand.zombie;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;

/** What zombies need to ask of the running game. */
public interface ZombieHooks {
    boolean canTarget(Player player);
    void hitShop(int multiplier);
    void onKill(Player killer, ZombieType type);

    /**
     * The objective a zombie with no player in range should path to and hit (issue #51):
     * the nearest alive required objective from the zombie's position. Null falls back to
     * the arena core with the legacy fixed reach.
     */
    default ObjectiveTarget objectiveTarget(Location from) { return null; }

    /**
     * Damage to the objective a zombie is currently hitting (issue #51). Routes by objective
     * id; the shop-backed core keeps its {@link #hitShop(int)} path. Default: legacy core hit.
     */
    default void hitObjective(String objectiveId, int multiplier) { hitShop(multiplier); }

    /** Called when the game removes a zombie itself, so the spawner can drop its bookkeeping. */
    default void forget(Zombie zombie) {}

    /** Called when any zombie dies, so the Wave Director can track group progress. */
    default void onZombieDeath() {}
}
