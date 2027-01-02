package dev.laststand.game;

import dev.laststand.weapon.Flamethrower;
import dev.laststand.weapon.GrenadeLauncher;
import dev.laststand.weapon.HitscanGun;

/**
 * The six registered weapons, bundled so shop/debug/teardown code can depend on one stable
 * reference instead of six mutable {@code Game} fields (issue #150 decomposition).
 */
record WeaponSet(GrenadeLauncher grenade, GrenadeLauncher m203, Flamethrower flame,
                 HitscanGun m9, HitscanGun m1911, HitscanGun skorpion) {
}
