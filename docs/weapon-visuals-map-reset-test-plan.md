# Test plan: weapon visuals + map reset (issue #17 / #30)

Track each case as `PASS | FAIL | BLOCKED` with evidence (screenshot/video, log line, coords, or command output). Do not mark PASS without evidence.

## Environment (fresh)
- Repo: `C:\Projects\last-stand` (branch `feat/17-weapon-visuals`).
- Build: `.\gradlew.bat clean build` (must be green before testing).
- Server: mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb` (Paper 26.3, port **25567**, offline). Start: `& "C:\Tools\mctest\mctest.exe" server start 1fe89678d3323bf9e55fdca7eca6ddeb`. Logs: `& "C:\Tools\mctest\mctest.exe" server logs 1fe89678d3323bf9e55fdca7eca6ddeb --tail 40`.
- Plugin jar deployed to that instance: `C:\Users\marcus panget\AppData\Local\mctest\instances\1fe89678d3323bf9e55fdca7eca6ddeb\server\plugins\LastStand-0.1.0.jar` (copy from `build\libs\LastStand-0.1.0.jar` after build; restart server).
- Plugins present: LastStand, BetterModel 3.8.0, Craftwire 0.11.2, ViaVersion 5.13.2, ViaBackwards 5.13.2, spark. (PacketEvents not installed; optional.)
- Resource pack served by LastStand on boot (accept the prompt). This instance config: `world: world`, core `[5,-34,49]`, player-spawn `[5,-54,60]`, arena `[-140,-64,-140]..[140,50,140]`.
- Known config quirk (this instance only): `player-spawn` y (-54) is below floor (core y -34) — can cause spawn-under-map feel; verify/fix in `plugins/LastStand/config.yml` if it blocks testing.

## Pre-flight
- [ ] P1 Build green (`.\gradlew.bat clean build`). Evidence: build summary.
- [ ] P2 Server started fresh, LastStand enabled, resource pack URL logged, no startup errors. Evidence: log tail.
- [ ] P3 Join as `qcart` to `localhost:25567`, accept resource pack (`[pack] qcart loaded the resource pack.`). Evidence: log line/screenshot.

## A. Weapon visuals (issue #17, guide §6)
- [ ] A1 Join, `/laststand start` (or setup+join+ready flow as needed), accept pack. No missing-texture items; no model/texture errors in client log.
- [ ] A2 Hold grenade launcher + flamethrower: first person, third person (both arms), GUI, dropped item. Barrel forward, no camera clipping, fits slot.
- [ ] A3 Fire 4 grenades, then once more. Lamps 4→0, dry click, "Out of ammo".
- [ ] A4 Wait for dawn. Lamps rise by `dawn-ammo`.
- [ ] A5 Grenade impact near zombies and placed walls. Ring reaches blast radius; walls intact; damage unchanged.
- [ ] A6 Hold flame until empty; press F (offhand swap). Gauge 4→0, sputter; refuel restores, one canister consumed.
- [ ] A7 Flame main hand; release; get downed while firing. Jet stops within a few ticks; no visuals while downed.
- [ ] A8 `/laststand stop` mid-burst and mid-explosion. No lingering particles, tasks, or errors.
- [ ] A9 Set `resource-pack.enabled: false`, restart/reload as appropriate. Vanilla-looking items, weapons still work.
- [ ] A10 4 shooters, 30 zombies. Record `/mspt` and client FPS; mspt < 40 and view not blinded.
- [ ] A11 Feel check: time-to-kill and fuel duration roughly unchanged vs before (100 fuel @ 20/s ≈ 5s).

## B. Map reset / no overlay (issue #30)
- [ ] B1 Run `/laststand subwaymap`. Map builds (may take a moment). Note any watchdog/lag.
- [ ] B2 Run `/laststand firstmap`. Confirm no subway remnants remain (no leftover rails/trench/ceiling blocks outside firstmap design; core emerald present). Evidence: screenshot + sampled coords.
- [ ] B3 Run `/laststand subwaymap` again. Confirm no firstmap remnants remain. Evidence: screenshot + sampled coords.
- [ ] B4 Run `/laststand testmap`. Confirm clean flat testmap only.
- [ ] B5 Place/break player blocks, drop items, spawn zombies, then run a preset rebuild; confirm dropped items/projectiles are swept and placed-block tracking cleared (no ghost placed blocks).
- [ ] B6 Join flow: player spawns at a safe location (not inside blocks / not under map). If blocked by config quirk, fix `player-spawn` to a safe y (e.g. core y) and retest.
- [ ] B7 After preset switch, start a round (`/laststand join` + ready/start) — zombies path, core exists, no stuck-in-block spawn. Evidence: short clip/log.

## C. Regression / safety
- [ ] C1 No console errors during A/B (except known harmless warnings). Evidence: filtered log.
- [ ] C2 `/laststand reset` clears zombies + placed blocks + loose items as expected.
- [ ] C3 Confirm public weapon method signatures unchanged (GrenadeLauncher/Flamethrower/FlameFx/GrenadeFx) — build already proves compile; note if any reflection/caller breaks.

## Evidence to capture
- `build` output (pass/fail).
- Server log excerpts for pack load, errors, map build.
- Screenshots/video for A2/A5/A6/A8 and B1-B3/B6.
- Coords/block checks for B2/B3 (e.g. world_query or F3).

## Defects
Log as: `D-n | severity(S1 crash/S2 rule/S3 cosmetic) | case | steps | expected | actual | evidence | suspected file`.
