# Early-Guns Test Plan (M9, M1911, Skorpion)

Status: **NOT RUN YET** (implementation built and unit-tested; in-game checks deferred).

## Unit coverage (done)

- `GunRulesTest`: linear falloff and range cutoff, bloom cap/reset/spread, fire interval and ammo floor.
- `WeaponAssetsTest`: `m9`, `m1911`, `skorpion` item definitions and model references resolve in the bundled pack.

## In-game acceptance (deferred)

Run on a test server with the resource pack enabled.

- A1 **Starter kit**: on match start and mid-match join, slot 1 is a loaded M9 (`15 | 45`), and no stone sword is given. Disabling `weapons.m9.enabled` restores the stone sword.
- A2 **M9 semi-auto**: each right-click fires exactly one round, no faster than `fire-interval-ticks`; damage falls off to 60% at 30 blocks and stops past 30. Empty M9 auto-reloads (1.5 s) or shows "Out of ammo" with no reserve.
- A3 **M1911 purchase**: costs $300, appears in the shop menu with its pack model, lands in inventory as a loaded `7 | 28` gun. Not enough cash refuses without charging.
- A4 **Skorpion purchase**: costs $450, lands as loaded `20 | 60`. Cannot buy with a full inventory; money is not taken on refusal.
- A5 **Skorpion spray**: holding right-click fires ~10 rounds/s; releasing stops within a few ticks. Spread blooms up to 6° and resets after 15 quiet ticks. Empty auto-reloads (2.2 s).
- A6 **Shared ammo box**: right-clicking the box with any of the three guns refills reserve at 0.5 / 1.0 / 0.25 units per round; F reloads the held gun and cancels on slot switch or going down.
- A7 **No friendly fire / no block damage**: ray hits stop at blocks without breaking them; players are never damaged by any of the three guns.
- A8 **Rejoin**: leaving and rejoining mid-match restores each gun's magazine and reserve, does not restock.
- A9 **Match end**: stopping the match cancels Skorpion bursts; re-entering a fresh match gives a fresh M9 and clears gun state.
- A10 **Models**: all three guns show their custom item models and lit ammo lamps that drop in stages as rounds are spent.
- A11 **VFX**: each shot shows its styled muzzle flash, blazing tracer beam (fallback dust line with `weapons.model-effects: false`) and pack sound (`laststand:gun_*`); hits leave an impact burst, reloads use the pack cue, and radius shots stay within the 48-block view range.

## Defect format

Record: acceptance id, expected, observed, config values, server log excerpt if any.
