# Test plan: shared ammo system and ammo box (step 3)

Status: **NOT RUN YET** — deferred to a later test-server session.
Covers `AMMO_SYSTEM_GUIDE.md` acceptance A1–A16 plus setup checks.

Track each case as `PASS | FAIL | BLOCKED` with evidence (screenshot/video, log line, coords, command output).
Code reading is not evidence; do not mark PASS without running the case.

## Environment
- Repo: `C:\Projects\last-stand`, base commit `1ae6054` (`feat(ammo): shared ammo system and ammo box`).
- Build: `.\gradlew.bat clean build` (green on 2026-12-25; re-run before testing).
- Server: mctest instance (Paper 26.3, Java 25, offline bots via Craftwire), flat world,
  `difficulty=normal`, `pause-when-empty-seconds=-1`.
- Start from a **clean** `plugins/LastStand/` data folder so the new `ammo` and `weapons` defaults are written.
  Also run one boot with an **old** `config.yml` (no `ammo`/`weapons` keys) to check code defaults match section 2.
- Existing `maps/<id>/map.yml` without `objectives.ammo-box` should put the box 3 blocks east (+X) of the core.
- Players: at least 2 clients/bots for A10; screenshots need a hidden Craftwire client, not bots.
- Deploy: copy `build/libs/LastStand-0.1.0.jar` to the instance `plugins/`, restart server.
- Resource pack: both with and without the pack loaded (A15).

## Pre-flight
- [ ] P1 `.\gradlew.bat clean build` green; jar contains `plugin.yml` with version (`0.1.0`). Evidence: build output.
- [ ] P2 Server boots with LastStand enabled for default config and for an old config missing the new keys; no startup errors.
- [ ] P3 Check every active map for the ammo box position: clear 2x2 floor, inside a no-build zone, off the zombies' direct
  path, sign readable from the shop door, not hidden in a ceiling. Use `/laststand ammobox` on any map that needs moving:
  stand on the spot looking the way a player walking up to the box would look, paste the printed line under
  `objectives:` in that map's `map.yml`, then `/laststand map reload` and `/laststand map select <id>`.
- [ ] P4 Confirm no barrier blocks were added (the box is display entities only; players and zombies walk through it).

## A. Acceptance cases (from guide section 5)
| # | Do | Expect | Result | Evidence |
|---|---|---|---|---|
| A1 | Boot server. | One crate, full, sign `500 / 500`, `0 used`. | | |
| A2 | Restart the server, then `/laststand map select` again. | Still exactly one crate, no leftover displays. | | |
| A3 | `join`, `start`. | Kit has both guns, no canister. Launcher `4 | 12`, flamethrower `100 | 300`. | | |
| A4 | Fire 4 grenades. | Reload starts on its own; ends at `4 | 8`. Lamps follow the magazine. | | |
| A5 | Press F mid-magazine, then switch slot during a reload. | Reloads; the switch cancels with no ammo moved. | | |
| A6 | Empty the launcher reserve, right-click the box. | Reserve 0 to 12, box 500 to 380, cartridges sink smoothly, sign says `120 used`, **no grenade fires**. | | |
| A7 | Refill the flamethrower from empty reserve. | Box drops by 75; no flame burst from the click. | | |
| A8 | Look at the box, press F with a non-full reserve; look away, press F. | Refill; then reload. | | |
| A9 | Walk away, or go down, mid-refill. | Stops; only transferred rounds are deducted. | | |
| A10 | Drain the box with 2+ players refilling at once. | Never below 0, no ammo created; sign red, then `Restock in the shop`. | | |
| A11 | Shop restock: full box, partial cash, no cash, at night. | Refused; buys what you can afford; refused; shop closed. | | |
| A12 | `leave` then `join` mid-match. | Same magazine and reserve as before. | | |
| A13 | Dawn. | Arrows only; ammo and box unchanged. | | |
| A14 | `stop` and start again. | Box full, guns full. | | |
| A15 | Client without the resource pack. | Guns and box still work. | | |
| A16 | Play nights 1 to 3 with 4+ players. | Report units used per night and whether anyone ran dry. Do not retune silently. | | |

## B. Additional checks
- [ ] B1 Flamethrower first-person view does **not** dip on each fuel update.
- [ ] B2 Ammo-box sign readable from the shop door, not hidden inside a ceiling or wall.
- [ ] B3 Shop menu shows the new ammo entry in slot 10 (18-slot menu); buy restock at day near core; price is
  `$1/unit`, lot up to `max(500, 25% of capacity)` or as much as the player can pay for.
- [ ] B4 Day and night: box refill works at both times.
- [ ] B5 Reload cancels on: slot change, walking away, going down, leaving.
- [ ] B6 `/laststand ammobox` prints stock and the `map.yml` line; `map reload` + `map select` moves the crate cleanly
  with no duplicate signs/displays.
- [ ] B7 Leftover-display cleanup after a hot plugin reload/restart (non-persistent displays): only one crate remains.
- [ ] B8 Bow still gets 8 arrows at dawn; bow and vanilla crossbow are not part of the ammo system.
- [ ] B9 Server log has no errors/exceptions during the run.

## Refill timing

- A full reserve takes exactly the configured `ammo.box.refill-seconds` (2 s by default); partial
  reserves scale proportionally.
- Progression is cumulative/elapsed-time based (`RefillTracker`), not per-step rounding; unit tests
  cover the M9 (45), M1911 (28), launcher (12) and flamethrower (300) reserves.

## Evidence to capture
- Build and deploy output; server log excerpts at boot, map select, start/stop.
- Screenshots of the box at boot/full and after drain (sign text, cartridge height), shop menu with AMMO entry.
- Action-bar messages for refill/reload and `Restock in the shop`.
- Night 1–3 units-used table for A16 (start box, end box, per-gun usage, players dry).

## Defects
Log as: `D-n | severity (S1 crash/data loss, S2 rule broken, S3 feel/cosmetic) | case | steps | expected | actual | evidence | suspected file`.

Report to owner: verdict per case, units used per night, any player running dry, and feel feedback on the first-guess
numbers (launcher 10 units/round, flamethrower 0.25 units/round, 500 capacity, 2 s full refill, $1/unit).
