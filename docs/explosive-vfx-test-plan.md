# Server Test Plan: M203 + shared explosive VFX

Status: **NOT RUN YET** (implementation built and unit-tested; in-game checks deferred).
Baseline: commit `4ff2d13` (`feat(weapons): add M203 and shared explosive VFX`).
Scope: M203 launcher, shared explosion VFX/sounds, and a smoke check of every other weapon that shares `WeaponVfx` / `WeaponStyles`.
Full gun and ammo acceptance remains in `docs/early-guns-test-plan.md` and `docs/ammo-system-test-plan.md`.

Track each case as `PASS | FAIL | BLOCKED` with evidence (video/frame grabs, screenshots, log lines, command output, coordinates).
Code reading is not evidence; never mark PASS without running the case.

## 1. Environment

- Repo: `C:\Projects\last-stand`.
- Build: `.\gradlew.bat clean build` (must be green before testing).
- Server: Paper 26.3, Java 25, `difficulty=normal`, `pause-when-empty-seconds=-1`.
- Required plugin: **BetterModel 3.8.0** (`depend`). Required: **PacketEvents 2.15.1** (`depend`).
- Test map: `testmap` (flat, disposable). Use a client with the LastStand resource pack accepted.
- Existing mctest instance from earlier weapon tests:
  - Start: `& "C:\Tools\mctest\mctest.exe" server start 1fe89678d3323bf9e55fdca7eca6ddeb`
  - Logs: `& "C:\Tools\mctest\mctest.exe" server logs 1fe89678d3323bf9e55fdca7eca6ddeb --tail 60`
  - Deploy jar to `C:\Users\marcus panget\AppData\Local\mctest\instances\1fe89678d3323bf9e55fdca7eca6ddeb\server\plugins\LastStand-0.1.0.jar`, then restart.
  - If using a fresh instance, install BetterModel 3.8.0 alongside LastStand; Craftwire is useful for screenshots/video and a second player.
- Start from a clean `plugins/LastStand/` data folder so default config and bundled models are extracted.
- Keep a backup of `plugins/LastStand/config.yml`; restore it after every config-matrix run.

## 2. Observation helpers

- Match state: `/laststand status` (phase, night, shop health, placed blocks, zombies and coordinates).
- Kit: `/laststand join`, then `/laststand start`; `/laststand stop` between runs.
- Spawn controlled targets: `/laststand spawn boss 1` (250 HP before night scaling, tagged `laststand`, no AI, stationary after the spawn animation ~20 ticks).
- Read a target's health: `/data get entity @e[type=minecraft:zombie,tag=laststand,limit=1,sort=nearest] Health`.
  For a specific target, stand next to it first or add `x=,y=,z=,distance=..1` to the selector.
- Move a target on the flat floor: `/tp @e[type=minecraft:zombie,tag=laststand,limit=1,sort=nearest] <x> <y> <z>`.
- Clear the arena: `/laststand clear`; full reset: `/laststand stop`, `/laststand reset`.
- Record video at 60 fps for VFX cases and review frame-by-frame; still screenshots are not enough for the 0.7 s blast.
- Use `/spark` or `/mspt` for load checks.

## 3. Pre-flight

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| P1 | Run `.\gradlew.bat clean build`. | Green build, all tests pass. | | |
| P2 | Inspect the jar: `jar tf build/libs/LastStand-0.1.0.jar` filtered for `explosion_blast`, `m203`, `sound`, `sounds.json`, `resource-pack.zip`. | Bundled model `models/laststand/explosion_blast.bbmodel`, item models/defs for `m203`, and the static pack are present; no `grenade_blast` reference remains. | | |
| P3 | Clean `plugins/LastStand/`, boot the server, check log. | LastStand and BetterModel enable with no exceptions; default `config.yml` contains `weapons.m203` and `weapons.model-effects: true`; `plugins/LastStand/models/laststand/explosion_blast.bbmodel` exists; no `[models] effect ... failed` warning. | | |
| P4 | Check served pack / accepted client log. | Client accepts the LastStand pack; client log has no missing model/texture or missing sound errors for `laststand:m203*`, `explosion_blast`, `laststand:gun_m203`, `laststand:reload_m203`, `laststand:explosion`. | | |
| P5 | `/laststand map select testmap` if needed, `/laststand map validate testmap`, `/laststand status`. | Map loads and validates; phase is LOBBY, no stray entities/blocks. | | |
| P6 | `/laststand join`, `/laststand start`, open inventory, `/laststand status`. | Match is DAY/running; kit includes M9, Grenade Launcher, M203, Flamethrower, bow, arrows, planks, bread, shop token, build tool. | | |
| P7 | `/laststand spawn boss 1`, wait 2 s, `/data get ... Health`, `/laststand status`. | One `laststand`-tagged zombie on the map, stationary; health reads ~250 (night multiplier may change it; record it). | | |

## 4. A - Kit, items, models

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| A1 | Inspect kit items: name, lore, ammo values, item model. | Grenade Launcher has `4 | 12`; M203 has `1 | 12`, label "M203", amber ordnance title. Both use their own crossbow item model (not a missing texture, not the vanilla crossbow). | | |
| A2 | View both launchers in first person, third person, inventory, item frame/ground. | Barrel points forward; no camera clipping; all four magazine lamps lit when full. | | |
| A3 | Fire one M203 round, watch the item during the reload and after it finishes. | During reload the item model shows empty lamps (`m203_0` / all lamps off); after reload finishes it shows full lamps (`m203_4`). | | |
| A4 | Open `/laststand help weapons` and `/laststand help grenade`. | Text lists M203 in the kit and explains single-shot `1 + 12`, bigger blast. | | |
| A5 | With both launchers in inventory, switch between them. | Names, models, lore and ammo update independently; M203 does not reuse Grenade Launcher values. | | |

## 5. B - M203 and Grenade Launcher mechanics

Use default config for B1-B7 unless noted.

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| B1 | With M203 `1 | 12`, right-click once at a wall/floor away from zombies. | One shell fires; action bar shows `M203 0 | 12`; automatic reload starts immediately with the `reload_m203` cue; after ~2.8 s action bar shows `M203 1 | 11` and the reload-complete cue plays. | | |
| B2 | During that reload, right-click repeatedly and press F. | No second shell, no extra ammo consumed, reload is not restarted; only the one in-flight shell detonates. | | |
| B3 | Fire again after reload; count shots and reserve until empty. | 13 total shots (1 loaded + 12 reserve). Each shot auto-reloads; final state after last reload is `1 | 0`; the 14th right-click fires nothing, shows "Out of ammo - use the ammo box", plays the dry-fire click, and starts no reload. | | |
| B4 | During an M203 reload, switch hotbar slot, then switch back and right-click. | Switching cancels the reload with no ammo moved (`0 | 12`); right-clicking again restarts the reload from 0. | | |
| B5 | Empty the M203 reserve to 0, stand at the ammo box, right-click it. | Reserve refills to 12, box drops by `12 * 14 = 168` units (e.g. `500 -> 332`), `/laststand ammobox` agrees, and no shell fires from the click. | | |
| B6 | Grenade Launcher regression: fire 4 rounds, wait for reload, inspect ammo/lore/HUD. | Still `4 | 12`; fires 4 rounds before auto-reload; reload finishes at `4 | 8` after 2.5 s; HUD/lore match. | | |
| B7 | Fire the Grenade Launcher, then immediately fire M203 without reloading; and vice versa. | Both are independent weapons with separate magazines, reserves, cooldowns and in-flight shells; the same listener handles both without the wrong launcher firing. | | |
| B8 | Config check: set `weapons.m203.damage: 10.0`, `radius: 2.0`, `reload-seconds: 0.5`, restart, fire at a boss. | Damage delta is 10 and reload takes ~0.5 s, proving config keys override defaults. Restore config afterward. | | |

## 6. C - Damage, radius, knockback, safety

Setup for C1-C4: `testmap` flat area, one target boss at the primary aim point and companions on the same floor a fixed distance away. Use 0.5-block margins around the config radius so zombie hitbox/impact noise cannot decide the result.

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| C1 | Grenade Launcher shot at primary target with companions at 0, 3.5, 4.8 and 6.0 blocks. Read each health before/after. | Primary and 3.5-block target lose 45 HP; 4.8- and 6.0-block targets lose 0 (radius 4.0). | | |
| C2 | M203 shot at primary target with companions at 0, 4.8 and 6.0 blocks. Read each health before/after. | Primary and 4.8-block target lose 65 HP; 6.0-block target loses 0 (radius 5.5). This proves both more damage and larger radius than the Grenade Launcher. | | |
| C3 | Repeat C1/C2 with several zombies inside the radius. | Every managed zombie inside the radius takes full configured damage once; nothing takes damage twice from one blast. | | |
| C4 | Record target positions/velocities immediately before/after impact, or check visually. | Knockback is applied (M203 1.0, Grenade Launcher 0.8) and falls off with distance per `GrenadeRules.knockback`; note if stationary no-AI test zombies hide displacement. | | |
| C5 | Place planks/stone bricks within both blast radii; put a second player/bot within 3 blocks of a blast; record block count, `placed`, shop health, player health. | Blocks are not broken or placed; arena/core health unchanged; player takes no damage; only managed zombies are hurt. | | |
| C6 | Fire M203 at a wall or ceiling at an angle. | Explosion still triggers once at impact location; no block damage; no double detonation on later hits. | | |

## 7. D - Shared explosion VFX checklist

Use 60 fps recording, then review frames for both launchers. Run D1 with pack + BetterModel on; D3 uses the model-off matrix.

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| D1 | Fire one Grenade Launcher round and watch muzzle, flight and impact from ~10 blocks away. | Muzzle flash at barrel (amber style), shell uses `grenade_shell` item, shell leaves a dust/smoke/flame ribbon only after the first ~3 ticks. Impact plays the shared sequence: flash, shell/fireball burst, expanding ground ring to ~4 blocks, six fire columns, embers, then lingering smoke at beats 4/7/10/13. `explosion_blast` model is visible for ~0.7 s and disappears cleanly. | | |
| D2 | Fire one M203 round at the same spot and compare. | Same shape, palette, timeline and `laststand:explosion` sound as the Grenade Launcher, but scaled to the 5.5-block radius (model scale ~1.375x, ring visibly larger); M203 muzzle/fire/reload cues differ (`gun_m203`, `reload_m203`). | | |
| D3 | Watch from inside the blast, from behind the shell, and from ~40 blocks away; also from >50 blocks away. | No blinding full-screen wall of particles up close; shell trail does not fill the shooter's face; blast readable from 40 blocks; >50-block viewers do not receive the BetterModel blast model (view cap 48 blocks) while particles/sound still make sense. | | |
| D4 | Listen with pack enabled for both launchers. | On fire: `launcher_fire` (GL) or `gun_m203` (M203); on reload: `launcher_reload` / `reload_m203`; on impact: shared `explosion` layered with the distant firework boom and gravel crunch at beat 4. No missing-sound silence. | | |
| D5 | Fire both launchers into a group of 10+ zombies; watch hit sparks. | Struck zombies get crit + ember spark on hit; hit effect is brief and does not hide zombies permanently. | | |
| D6 | Fire 4 shells in quick succession at separate targets, then check after 2 s. | Each blast has its own model/timeline; no stuck model, no lingering flash, no accumulating particles; models close after 14 ticks. | | |

## 8. E - Fallback matrix

Change one setting at a time, restart/rejoin as required, and restore after each row.

| # | Config / setup | Do | Expect | Result | Evidence |
|---|---|---|---|---|---|
| E1 | `weapons.model-effects: false` | Fire both launchers at zombies/blocks. | No BetterModel tracer/muzzle/impact/explosion models spawn; the full particle timeline still renders, including the expanding ground ring, fire columns, embers and smoke. No `[models]` errors. | | |
| E2 | `resource-pack.enabled: false` | Boot/restart, join with pack unavailable, inspect kit and fire both launchers. | Both items appear as vanilla crossbows with names/lore still intact; no missing-texture items; custom sounds fall back to vanilla keys (`item.crossbow.shoot`, `item.crossbow.loading_middle`, `entity.generic.explode`, etc.); particles still render; BetterModel runtime is unavailable so no model errors. | | |
| E3 | Corrupt or remove `plugins/LastStand/models/laststand/explosion_blast.bbmodel` (keep a backup), restart. | Fire both launchers. | Model load/spawn failure is logged once, plugin stays up, and both launchers fall back to particle-only blasts. Restore the file afterward. | | |
| E4 | Normal config, pack on | Check server log after E1-E3. | No uncaught exceptions, no repeated warning spam, no missing-asset stack traces. | | |

## 9. F - Cleanup and match lifecycle

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| F1 | Fire a shell, then immediately `/laststand stop` while it is in flight. | Shell is removed; no detonation/VFX/sound occurs after stop. | | |
| F2 | Fire a shell, wait for impact, then `/laststand stop` mid-blast (within ~0.3 s). | Explosion particle timeline stops immediately; BetterModel blast closes; no effects carry into the next match. | | |
| F3 | Start a second match after F1/F2. | Fresh kit with `4 | 12` and `1 | 12`; reload state and in-flight map are empty; no leftover particles/models or duplicate launchers. | | |
| F4 | Fire both launchers, let shells finish, `/laststand clear`, then check `/laststand status`. | No tracked zombies remain; next spawn works; launcher state is unaffected. | | |

## 10. G - Shared weapon VFX regression

These confirm the shared `WeaponVfx` / `WeaponStyles` changes did not break the earlier weapons.

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| G1 | Fire M9, M1911 and Skorpion at a target; reload each. | Each shows its own tracer color/model, muzzle flash, impact burst and pack sound; reload cues play; no missing model/sound errors. | | |
| G2 | Hold Flamethrower right-click, release, press F to refuel. | Ignition cue, looping flame cue, flame jet model/particles and refuel cue all work; jet stops on release. | | |
| G3 | With `weapons.model-effects: false`, fire one round from each hitscan gun. | Particle fallback tracer/muzzle/impact still work for all guns. | | |

## 11. H - Load / feel check

| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| H1 | 2+ players and 20+ alive zombies; alternate both launchers plus one hitscan gun for 60 s. Record `/mspt`, `/tps`, client FPS, and visual clutter. | Average MSPT below 40, TPS stable, client stays readable, no entity/model leaks. | | |
| H2 | Compare time-to-kill and area clear between Grenade Launcher and M203 on a group of zombies. | M203 clears a visibly larger/harder group but is limited by single-shot reload; record actual feel and whether the 65/5.5 values feel too strong or weak. Do not retune silently. | | |

## 12. Evidence to capture

- Build output and jar content listing (P1-P2).
- Boot log: plugin enable, pack URL, model extraction, no errors (P3-P4).
- Screenshots: kit/inventory both launchers, A2 item views, A3 stage change, E2 vanilla fallback.
- 60 fps video / frame grabs: D1-D3 (muzzle, trail, blast ring/fire columns/embers/smoke, model on/off, large radius).
- Health command outputs before/after for C1-C2 targets at each distance.
- `/laststand ammobox` output before/after B5; action-bar messages for B1-B4.
- `/laststand status`, `/mspt`, `/spark` excerpts for F/H cases.
- Filtered log (`ERROR|WARN|Exception|models`) for the whole run.

## 13. Defect and report format

Log defects as:
`D-n | severity (S1 crash/data loss, S2 rule broken, S3 feel/cosmetic) | case | steps | expected | actual | evidence | suspected file`

Final report to the owner:
- Verdict per section (PASS/FAIL/BLOCKED counts) and open defects by severity.
- Confirmed M203 values: magazine/reserve, damage delta, radius boundary, reload time, ammo-box cost.
- Confirmed VFX observations: model scale/alignment, timeline readability, sound levels, fallback behavior.
- Feel verdict on M203 balance and explosion loudness/clutter; list any config changes proposed, without applying them.
