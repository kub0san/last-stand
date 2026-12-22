# G4a report - build rules and non-op permissions (LastStand)

Date: 2026-12-22
Sub-gate: G4a only (G4.1, G4.2, G4.3, G4.14)
Verdict: **PASS** (all sub-checks PASS, no defects filed)

## Environment

| Item | Value |
|---|---|
| Server | mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb`, Paper 26.3-277 (API 26.3.build.277-stable), port 25567, flat world, difficulty normal, pause-when-empty-seconds -1 |
| Plugin jar | `plugins/LastStand-0.1.0.jar`, SHA-256 `70D1351ADF71882697B45ADF3520A8E427061D061EB9D18159C52E06293A21B3` |
| Commit | jar built from `fbc2cdf`; worktree HEAD `bba4dd6` (later commits only add test evidence, no `src/` change since fbc2cdf) |
| Clients | `client-1` AgentView, `client-2` AgentView2 - Craftwire agent 0.11.2 on Minecraft 26.3, survival, non-op (no `laststand.bypass`) |
| Config | server default config, identical to `test-results/g1/07-g1.3-pristine-config.yml` (arena [-20,100,-30]..[20,108,10], shop no-build [-4,100,-4]..[4,108,4], spawn no-build radius 3 at [0,100,-26], OAK_PLANKS/COBBLESTONE/STONE_BRICKS, player-spawn [0,100,3]) |
| Javac/JS notes | `client_eval` globals persist between calls; helper `test-results/g4/g4a/js/ls-helper.js` was used |

Method note: player actions were driven with `client_eval` (`mc.gameMode.useItemOn` for exact target coordinate/face, packet-driven `start/continueDestroyBlock` for breaking). **Client return values are predictions**, so every verdict was verified server-side via mctest console (`execute if block ...`, `clear <player> <item> 0`, `data get entity ... Health`) and the server log.

## Results

| Case | Result | Evidence |
|---|---|---|
| G4.1a shop zone | PASS | `g41a-shop-zone.log` |
| G4.1b spawn zone | PASS | `g41b-spawn-zone.log` |
| G4.1c above y=108 | PASS | `g41c-too-high.log` |
| G4.1d outside box | PASS | `g41d-outside.log` |
| G4.1e non-listed block | PASS | `g41e-material.log` |
| G4.1f bucket use | PASS | `g41f-bucket.log` |
| G4.1g allowed placement (contrast) | PASS | `g41g-allowed.log` |
| G4.2a map block unbreakable | PASS | `g42-map-block.log` |
| G4.2b own block breaks + refunds one | PASS | `g42-own-block.log` |
| G4.3a match DAY: joined builds, non-joined refused | PASS | `g43a-match-day.log` |
| G4.3b match NIGHT: refused | PASS | `g43b-match-night.log` |
| G4.3c match DOWNED: refused | PASS | `g43c-match-downed.log` |
| G4.14 non-op permissions | PASS | `g414-nonop.log` |

All logs are in `test-results/g4/g4a/`.

## Details

### G4.1 - build refusals in LOBBY (survival, non-op, `AgentView`)

Target coordinates are the *target block of the placement*; setup was `/clear`, `/give`, `/tp` from the server console, then one `useItemOn` against the floor/border face.

| Sub-case | Target | Observed |
|---|---|---|
| a shop zone | (2,100,2) - inside shop no-build; (0,100,0) is the emerald core block and cannot be clicked into | actionbar **"This area must stay clear"**; target stayed air; 10/10 OAK_PLANKS retained |
| b spawn zone | (0,100,-26) | actionbar **"This area must stay clear"**; target air; 10/10 retained |
| c above y=108 | (10,109,1) - stand on `wall 1 9` top, click (10,108,1) up | actionbar **"Height limit reached"**; target air; 10/10 retained |
| d outside box | (21,109,0) - stand on barrier top, click (21,108,0) up; x=21 > max 20 | actionbar **"You can't build outside the arena"**; target air; 10/10 retained |
| e non-listed block | (7,100,0) with STONE | actionbar **"You can't build with that"**; target air; 10/10 STONE retained |
| f bucket use | water bucket emptied against (7,99,0) top | no water block, water bucket still in inventory (server: "Found 1 matching item(s)"). No actionbar message is defined for bucket refusal |
| g allowed contrast | (6,100,0) with OAK_PLANKS | server: `ALLOWED-BLOCK-EXISTS`; 10 -> 9 planks; `placed` +1 |

Note for (a): the plan's example (0,100,0) is occupied by the core; (2,100,2) is in the same no-build box. Note for (d): the nearest reachable point outside the box is one block beyond the barrier ring (x=21), not x=25.

### G4.2 - map blocks vs own blocks

- **G4.2a** SMOOTH_STONE floor at (5,99,0), diamond pickaxe, hit confirmed `hitPos=(5,99,0)`, 60 destroy packets: server still `smooth_stone` (`MAP-BLOCK-INTACT`), no drop. The break event is cancelled silently (no message), so the evidence is the intact block.
- **G4.2b** OAK_PLANKS placed by `AgentView` at (5,100,0): 10 -> 9. Broken with axe (`hitPos=(5,100,0)`): server block air (`OWN-BLOCK-BROKEN`), count 9 -> 10 (**exactly one refund**), no item entity dropped nearby.

### G4.3 - in a match (`start dry`, `AgentView` joined, `AgentView2` not joined)

- **a DAY**: joined `AgentView` placed OAK_PLANKS at (6,100,0) and broke it again - server `JOINED-DAY-PLACED` / `JOINED-DAY-BROKEN`, `placed` back to 0, planks 31 -> 32 (one refund). Non-joined `AgentView2` at (8,100,0): actionbar **"You can only build during the day"**, no block, 10/10 planks kept.
- **b NIGHT** (after `laststand skip`): joined, standing `AgentView` place at (9,100,2) -> **"You can only build during the day"**, target stayed air, no item consumed; break of tracked wall block (7,100,0) -> refused, `NIGHT-BREAK-REFUSED-BLOCK-INTACT`. Break refusals are silent by design; evidence is the intact block and no refund.
- **c DOWNED**: `/damage AgentView 20 minecraft:generic` -> health 3.0, actionbar **"Down! 26s"**; place at (10,100,2) -> `DOWNED-PLACE-REFUSED-BLOCK-AIR`; break at (7,100,0) -> `DOWNED-BREAK-REFUSED-BLOCK-INTACT`. Cleanup: `laststand stop`.

### G4.14 - non-op command permissions (`AgentView`, chat commands)

| Command | Response |
|---|---|
| `status`, `testmap`, `spawn walker 1`, `stop`, `start`, `wall -10 3`, `skip`, `clear`, `reset` | **"No permission"** |
| `join` | **"Done: join"** |
| `leave` | **"Done: leave"** |

## Notes / caveats (no defects)

- The client predicts success/removal for refused actions; the server then resyncs. All PASS verdicts above come from server-side state, not the client view.
- The bucket refusal (G4.1f) gives no feedback message; the effect is proven absent (no water, bucket retained). Lava uses the same `PlayerBucketEmptyEvent` handler.
- Harness issue, not a plugin issue: the Craftwire `input` tool in `hold` mode leaves the key pressed afterwards; it was released explicitly (`mode: "release"`) and did not affect the final measurements.
- No FAILs, so no entries were added to `test-results/defects.md`.

## Final state

Server back in LOBBY with `testmap` applied (`laststand stop; reset; testmap`), no placed blocks or zombies from these cases; both clients `AgentView` / `AgentView2` remain connected in survival.
