# Weapon VFX framework

Every weapon's look and sound lives in one `WeaponStyle`; gameplay code only calls `WeaponVfx`.

## Pieces

- `weapon/effect/WeaponStyle.java` — immutable recipe: palette (`core/mid/edge/smoke`), tracer model + scale/speed/particle step, muzzle/impact model + scale, custom sound ids, vanilla fallback sound keys and volumes/pitches.
- `weapon/effect/WeaponStyles.java` — presets for `M9`, `M1911`, `SKORPION`, `GRENADE`, `FLAME`. Add a new preset here.
- `weapon/WeaponVfx.java` — shared service (main thread): spawns BetterModel effect bursts (`tracer_*` blazing beam, `muzzle_flash`, `impact_spark`), draws particle fallbacks/accents, and plays custom pack sounds when the resource pack is enabled (otherwise the vanilla fallback key).
- `weapon/ModelEffects.java` — lifetime-tracking wrapper around BetterModel one-shots; safe when BetterModel is unavailable, in which case `WeaponVfx` falls back to particles.
- `core/WeaponVisuals.java` — pure presentation math (lamp stages, meters, easing).

## Adding a new gun

1. Add a config block under `weapons.<id>` and a `WeaponStyle` preset in `WeaponStyles` (`id` must match the config key and item-model id).
2. For a hitscan gun, construct `HitscanGun(..., vfx, style, label, material, automatic)`; semi/auto fire, ammo, reload and tracer calls are already wired.
3. Add item textures/models to `tools/gen_weapon_assets.py` and run it; item definitions live in `resourcepack/assets/laststand/items/`.
4. For new sounds, extend `tools/gen_sound_assets.py` (original synthesis via `numpy` + `soundfile`; no third-party samples) and regenerate `sounds.json` + `.ogg` files.
5. Update `WeaponAssetsTest`, `WeaponEffectAssetsTest` and `EffectModelsTest` as needed; `gradlew build` refreshes the embedded pack.

## Effect models

Generated `.bbmodel` files are bundled from `src/main/resources/models/laststand/` and listed in `BetterModelAssetLoader.BUNDLED`. Forward is `-Z`, 16 units = 1 block. Tracer models span 32 blocks at scale 1 (`WeaponVfx` scales by `range / 32`), play the once-only `blaze` animation and are removed after 4 ticks. `muzzle_flash` plays `flash`; `impact_spark` plays `burst`.

## Config

`weapons.model-effects` (default `true`) enables BetterModel effect models. With the resource pack disabled, custom sounds fall back to vanilla keys and items keep vanilla models; particle tracers still render.
