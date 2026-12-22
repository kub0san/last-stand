# G4b1 report - join/inventory/restore/join windows (LastStand)

Date: 2026-12-22
Sub-gate: G4b1 only (G4.4, G4.5, G4.6, G4.7)
Verdict: **PASS** (all cases PASS, no defects filed)

## Environment

| Item | Value |
|---|---|
| Server | mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb`, Paper 26.3-277 (API 26.3.build.277-stable), port 25567, flat world, difficulty normal, pause-when-empty-seconds -1 |
| Plugin jar | `plugins/LastStand-0.1.0.jar`, SHA-256 `70D1351ADF71882697B45ADF3520A8E427061D061EB9D18159C52E06293A21B3` (commit `fbc2cdf`, unchanged - no plugin code was touched) |
| Clients | `AgentView` and `AgentView2`, real 26.3 Craftwire hidden clients, survival, non-op. Craftwire instance ids change on every reconnect (client-1 ... client-10 during the gate); tools were addressed by player name. |
| Config | pristine server config (identical to `test-results/g1/07-g1.3-pristine-config.yml`), verified again at the end. Temporary edits for G4.5b (`match.nights: 1`) and G4.5c (`match.shop-health: 5`) were reverted and the server restarted on defaults. |
| Driver | `test-results/g4/g4b1/tools/run-case.ps1` (scenario DSL: `SRV`, `CLIENT`, `SNAP`, `SLEEP`, `WAITLOG`, `EVERY`), scenarios in `test-results/g4/g4b1/scenarios/`, evidence logs in `test-results/g4/g4b1/logs/` |

Method: every snapshot is server-side (`data get entity <player> Pos|Rotation|playerGameType|Health|foodLevel|SelectedItemSlot|Inventory|equipment`), never a client prediction. `Inventory` holds the 36 main slots; armour and offhand live under `equipment` in Paper 26.3, so both are snapshotted. Before/after states below are quoted verbatim from the logs.

## Results

| Case | Sub-check | Result | Evidence |
|---|---|---|---|
| G4.4 | join/start saves, kit, teleport; `stop` restores exactly | PASS | `logs/g44-join-start-stop.log` |
| G4.5a | restore via `/laststand leave` (day) | PASS | `logs/g45a-leave.log` |
| G4.5b | restore via match WON | PASS | `logs/g45b-won.log` |
| G4.5c | restore via match LOST (shop destroyed) | PASS | `logs/g45c-lost.log` |
| G4.5d | quit+reconnect STANDING | PASS | `logs/g45d-standing.log` |
| G4.5d | quit+reconnect DOWNED | PASS | `logs/g45d-downed.log` (first solo attempt: `g45d-downed-firsttry-solo.log`) |
| G4.5d | quit+reconnect OUT (spectator) | PASS | `logs/g45d-out.log` (first solo attempt: `g45d-out-firsttry-solo.log`) |
| G4.6 | server stop mid-match, restart, reconnect | PASS | `logs/g46-run1.log` |
| G4.7a | join in LOBBY | PASS | `logs/g47a-join-lobby.log` |
| G4.7b | join during DAY | PASS | `logs/g47b-day.log` |
| G4.7c | join during NIGHT (spectate until dawn) | PASS | `logs/g47c-night.log` |
| G4.7d | join during the 10 s ending window | PASS (behaviour recorded) | `logs/g47d-ending.log`, `logs/g47d-ending-chat.log` |

No entries were added to `test-results/defects.md`.

## Details

### G4.4 - join/start/stop (PASS)

Setup: AgentView survival at `[10.5, 100, -9.5]`, rotation `[35, 15]`, with a named diamond sword `KeepSword`, sharpness-3 iron pickaxe, iron chestplate (chest slot), shield (offhand), 5 apples, 16 cobblestone.

- BEFORE_JOIN: `Pos [10.5d, 100.0d, -9.5d]`, `Rotation [35.0f, 15.0f]`, `playerGameType 0`, `Inventory [{diamond_sword, custom_name KeepSword}, {iron_pickaxe, enchantments sharpness 3}, {apple 5}, {cobblestone 16}]`, `equipment {offhand shield, chest iron_chestplate}`.
- AFTER_JOIN_LOBBY: unchanged (save happens at `start`, as designed).
- DURING_MATCH: `Pos [0.5d, 100.0d, 3.5d]` (player-spawn), `Rotation [0, 0]`, `Inventory [{stone_sword 1}, {bow 1}, {arrow 32}, {oak_planks 32}, {bread 8}]`, `equipment` empty (saved inventory cleared), survival.
- AFTER_STOP: byte-for-byte the same as BEFORE_JOIN for Pos, Rotation, playerGameType, Inventory and equipment.

### G4.5a - leave (PASS)

Same setup. After `start` the kit was in place; `/laststand leave` from AgentView restored Pos `[10.5, 100, -9.5]`, Rotation `[35, 15]`, survival, and the exact original Inventory/equipment. Leaving as the only player made the match go LOST ("The team went down") - design of G4.11, not a defect.

### G4.5b - match WON (PASS)

Temporary `match.nights: 1` (server restarted, then restored afterwards). Join, `start`, `skip`, zombie wave killed with `minecraft:kill @e[type=minecraft:zombie]`; log `You survived: All nights cleared`, `phase=WON`, and 10 s later `phase=LOBBY`. After LOBBY: Pos/Rotation/gametype/Inventory/equipment exactly the original (KeepSword, sharpness 3, 5 apples, 16 cobblestone, chest iron_chestplate, offhand shield).

### G4.5c - match LOST (PASS)

Temporary `match.shop-health: 5` (server restarted, then restored). Join, `start`, `skip`; zombies destroyed the shop: `Game over: The shop was destroyed`, then `phase=LOBBY` after the 10 s ending. After LOBBY: all fields exactly the original.

### G4.5d - quit then reconnect (PASS, three states)

Every reconnect uses `client_process stop/start` for AgentView, then the server-side snapshot is compared with BEFORE_JOIN. In DOWNED/OUT runs AgentView2 also joined so the match stayed running while AgentView was out.

| State at quit | State observed before quit | After reconnect |
|---|---|---|
| STANDING | kit `[stone_sword, bow, arrow 32, oak_planks 32, bread 8]` at `[0.5,100,3.5]` | exact original Inventory/equipment, `[10.5,100,-9.5]`, rotation `[35,15]`, survival, health 20 |
| DOWNED | health 3.0, actionbar `Down! 22s`, match still DAY/running | exact original, survival, health 20, `[10.5,100,-9.5]` |
| OUT | `playerGameType 3` (spectator) at `[0.5,100,3.5]`, kit inventory, equipment empty, match still DAY/running | exact original, survival, health 20, `[10.5,100,-9.5]` |

Observation (not a G4b gate): on entering DOWNED the health was later read as 3.0, i.e. natural regeneration ticked it up from the 2 set by `down()`; worth checking in G4.8.

### G4.6 - server stop mid-match, restart, reconnect (PASS)

Run: `logs/g46-run1.log`. Distinctive inventory saved at start, match running (DAY), then `mctest server stop` + `start` (server READY), both clients reconnected.

- Shutdown log: `Stopping the server` -> `[LastStand] Disabling LastStand v0.1.0` -> `Saving players` -> `AgentView lost connection: Server closed`. `onDisable` calls `game.stop()`, which restores the inventory before the player data is saved, so the original items were persisted.
- After reconnect: `Pos [10.5,100,-9.5]`, `Rotation [35,15]`, survival, and the exact original Inventory (`KeepSword`, sharpness 3, apple 5, cobblestone 16) + equipment (chest iron_chestplate, offhand shield). No item lost, none duplicated.

Caveat: saved state is still memory-only. The graceful `/stop` path passes only because `onDisable` restores before saving; a crash/hard kill would still lose the saved inventory. Not filed as a defect because the specified G4.6 procedure passes.

### G4.7 - join windows (all PASS)

- **a) LOBBY**: same procedure as G4.4 - no change on join; on `start` saved, kit, teleported to `[0.5,100,3.5]`, survival; on `stop` exact restore. PASS.
- **b) DAY**: AgentView2 (late joiner) had `LateApple x2` + `torch x3` at `[8.5,100,-7.5]` rotation `[90,10]`. After join during DAY: saved (inventory replaced by the kit `[stone_sword, bow, arrow 32, oak_planks 32, bread 8]`), teleported to `[0.5,100,3.5]`, survival, bossbar shown, plays normally. `/laststand leave`: exact original inventory and position back. PASS.
- **c) NIGHT**: AgentView2 joined after `skip` into night 1: inventory saved, kit given, teleported to `[0.5,100,3.5]`, `playerGameType 3` (spectator/OUT) while the match continued. At dawn (`[LastStand] Dawn: Night 2 is next`): `playerGameType 0` (survival), health 20, standing at the spawn with the dawn top-up kit (arrow 64, oak_planks 48, bread 12). `stop` then restored the original `LateApple x2` + `torch x3`. PASS. (Resistance V was given to the standing player as environment setup so the short night survived to dawn; the harness `WAITLOG Dawn` missed the line because the kill loop had already drained it - the Dawn line and the after-dawn snapshot prove the result.)
- **d) ending window**: after a solo down -> `phase=LOST` (10 s before LOBBY), AgentView2 ran `/laststand join`. Exact behaviour: the command is accepted and the player sees `Done: join`, but nothing is applied - inventory untouched (no save, no kit), no teleport, not made spectator, bossbar not shown; the participant is discarded when `stop()` reaches LOBBY 10 s later. After LOBBY the inventory is still `LateApple x2` + `torch x3`; AgentView was restored to its original items at `[10.5,100,-9.5]`. No item lost or duplicated. PASS (behaviour recorded; the misleading `Done: join` is a UX note only).

## Notes / caveats (no defects)

- Client Craftwire instance ids are recreated on every reconnect; use the player names `AgentView` / `AgentView2` when addressing the clients.
- `minecraft:damage <player> 20 minecraft:generic` prints "Target is invulnerable to the given damage type" because LastStand cancels the lethal damage to down the player - the down itself is confirmed by the actionbar and health snapshot.
- The first DOWNED/OUT runs were done solo and got contaminated by the automatic LOST ending; they are kept as `*-firsttry-solo.log` and were redone with a second joined player (`g45d-downed.log`, `g45d-out.log`).
- No plugin code, config defaults or balance was changed. The only config edits were the temporary G4.5b/c values, reverted and verified identical to the pristine file.

## Final state

Server READY in LOBBY with `testmap` applied (`laststand stop; reset; testmap`), no zombies or placed blocks, pristine config; both `AgentView` and `AgentView2` connected in survival (`logs/final-state.log`).
