package dev.laststand.core;

/**
 * One gun's ammo numbers.
 *
 * @param magazine    rounds loaded at once
 * @param reserve     most rounds carried outside the magazine
 * @param costCenti   supply units one round costs, in hundredths (100 = 1 unit per round)
 * @param reloadTicks ticks to move reserve into the magazine
 */
public record AmmoSpec(int magazine, int reserve, int costCenti, int reloadTicks) {
    public AmmoSpec {
        magazine = Math.max(1, magazine);
        reserve = Math.max(0, reserve);
        costCenti = Math.max(1, costCenti);
        reloadTicks = Math.max(1, reloadTicks);
    }
}
