# Weapon VFX framework

Every weapon's look and sound lives in one `WeaponStyle`; gameplay code only calls `WeaponVfx` (or the shared `ExplosionFx` timeline for blasts).

## Pieces

- `weapon/effect/WeaponStyle.java` - immutable recipe: palette (`core/mid/edge/smoke`), tracer model + scale/speed/particle step, muzzle/impact model + scale, custom sound ids, vanilla fallback sound keys and volumes/pitches.
- `weapon/effect/WeaponStyles.java` - presets for `M9`, `M1911`, `SKORPION`, `GRENADE`, `M203`, `EXPLOSION`, `FLAME`. Add a new preset here.
- `weapon/WeaponVfx.java` - shared service (main thread): spawns BetterModel effect bursts (`tracer_*` blazing beam, `muzzle_flash`, `impact_spark`), draws particle fallbacks/accents, and plays custom pack sounds when the resource pack is enabled (otherwise the vanilla fallback key).
- `weapon/LauncherSpec.java` - per-launcher defaults (id, model key, style, damage, radius, magazine/reserve, reload).
- `weapon/ExplosionFx.java` - one shared blast look for every launcher: travel ribbon, struck-target spark and a 14-beat timeline (flash, fireball shell, ground shockwave, fire columns, embers, smoke).
- `weapon/ModelEffects.java` - lifetime-tracking wrapper around BetterModel one-shots; safe when BetterModel is unavailable, in which case `WeaponVfx` falls back to particles.
- `core/WeaponVisuals.java` - pure presentation math (lamp stages, meters, easing).

## Adding a new gun

1. Add a config block under `weapons.<id>` and a `WeaponStyle` preset in `WeaponStyles` (`id` must match the config key and item-model id).
2. For a hitscan gun, construct `HitscanGun(..., vfx, style, label, material, automatic)`; semi/auto fire, ammo, reload and tracer calls are already wired.
3. For a launcher, add a `LauncherSpec` constant and construct `GrenadeLauncher(..., vfx, spec)`; pass it to both `Game.weapons(...)` and `GrenadeListener`. Both launchers share `WeaponStyles.EXPLOSION` and `ExplosionFx`.
4. Add item textures/models to `tools/gen_weapon_assets.py` and run it; item definitions live in `resourcepack/assets/laststand/items/`.
5. For new sounds, extend `tools/gen_sound_assets.py` (original synthesis via `numpy` + `soundfile`; no third-party samples) and regenerate `sounds.json` + `.ogg` files.
6. Update `WeaponAssetsTest`, `WeaponEffectAssetsTest` and `EffectModelsTest` as needed; `gradlew build` refreshes the embedded pack.

## Effect models

Generated `.bbmodel` files are bundled from `src/main/resources/models/laststand/` and listed in `BetterModelAssetLoader.BUNDLED`. Forward is `-Z`, 16 units = 1 block. Tracer models span 32 blocks at scale 1 (`WeaponVfx` scales by `range / 32`), play the once-only `blaze` animation and are removed after 4 ticks. `muzzle_flash` plays `flash`; `impact_spark` plays `burst`. `explosion_blast` plays the 0.7 s `burst` animation (ring, flash, fireball, six fire columns, embers) and is scaled by `radius / 4`.

## Launchers

- **Grenade Launcher**: 4-round magazine + 12 reserve, 45 damage, 4.0 block radius, 2.5 s reload.
- **M203**: single-shot (1-round magazine + 12 reserve, auto-reloads after each shot), 65 damage, 5.5 block radius, 2.8 s reload. Same `explosion_blast` model, `ExplosionFx` timeline and `laststand:explosion` sound as the Grenade Launcher; only its muzzle/fire/reload cues differ.

## Config

`weapons.model-effects` (default `true`) enables BetterModel effect models. With the resource pack disabled, custom sounds fall back to vanilla keys and items keep vanilla models; particle tracers and explosion particles still render.
