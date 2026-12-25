# Explosive VFX + M203 Test Plan (Grenade Launcher, M203)

Status: **NOT RUN YET** (implementation built and unit-tested; in-game checks deferred).

## Unit coverage (done)

- `LauncherSpecTest`: M203 is single-shot with 12 reserve, more damage/radius than the Grenade Launcher, and a longer reload; shared `EXPLOSION` style is configured.
- `WeaponEffectAssetsTest`: `M203` and `EXPLOSION` sounds (`gun_m203`, `reload_m203`, `explosion`) and all referenced effect models exist in the bundled pack.
- `EffectModelsTest`: `explosion_blast.bbmodel` has every cube in a bone and plays the `burst` animation.
- `WeaponAssetsTest`: `m203` item definition and model references resolve in the bundled pack.

## In-game acceptance (deferred)

Run on a test server with the resource pack enabled.

- E1 **Kit**: on match start and mid-match join, the kit holds both the Grenade Launcher (`4 | 12`) and the M203 (`1 | 12`), each with its own custom crossbow model and a rendered item name.
- E2 **Grenade Launcher unchanged**: fires 4 rounds, auto-reloads after the 4th, 45 damage within 4 blocks, 2.5 s reload, and uses its amber muzzle/flash style.
- E3 **M203 single-shot**: first right-click fires one round then immediately starts a 2.8 s reload; it cannot fire again until the reload completes and a reserve round is loaded. `1 | 12`, `1 | 0` after one shot, and out-of-reserve shows "Out of ammo" with a dry-fire click.
- E4 **M203 blast**: 65 damage within 5.5 blocks (larger radius and harder hit than the Grenade Launcher), knockback falls off with distance, only managed zombies are damaged, and blocks/players/arena are untouched.
- E5 **Shared explosion VFX**: both launchers show the same `explosion_blast` sequence (flash, fireball, expanding ground ring, fire columns, embers, lingering smoke) sized to each radius, with the same `laststand:explosion` boom and departure ribbon/trail.
- E6 **Model fallback**: with `weapons.model-effects: false` or BetterModel unavailable, both launchers still show the full particle-only blast timeline (including the expanding ground ring) with no errors in the log.
- E7 **Sound/asset fallback**: with `resource-pack.enabled: false`, launchers keep vanilla crossbow cues and item models while particles/models still work; with the pack on, `laststand:gun_m203`, `laststand:reload_m203` and `laststand:explosion` are audible.
- E8 **Cleanup**: ending the match mid-flight removes shells and stops pending explosion beats; no blast persists into the next match.

## Defect format

Record: acceptance id, expected, observed, config values, server log excerpt if any.
