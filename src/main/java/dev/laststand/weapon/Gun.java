package dev.laststand.weapon;

import dev.laststand.core.AmmoSpec;
import dev.laststand.core.Rounds;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** A weapon that fires from the shared ammo system. Register each one with {@link Arsenal}. */
public interface Gun {
    /** Stable id: the value of the item's "weapon" tag. */
    String id();

    String label();

    boolean enabled();

    AmmoSpec spec();

    /** A fresh, fully loaded item. */
    ItemStack item();

    /** Writes lore and model stage for this ammo state onto the item meta. */
    void decorate(ItemMeta meta, Rounds rounds);

    default void reloadSound(Player player) {}
}
