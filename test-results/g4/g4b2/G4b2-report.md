# G4b2 report - down/revive/dawn, LOST conditions, death causes, friendly fire and kit containment

Date: 2026-12-22/23
Sub-gate: G4b2 only (G4.8, G4.9, G4.10, G4.11, G4.12, G4.13)
Verdict: **FAIL** - G4.8-G4.12 PASS; G4.13 FAIL on one sub-check (kit items can be moved into a chest/item frame and survive the match; filed as D-3).

## Environment

| Item | Value |
|---|---|
| Server | mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb`, Paper 26.3-277, port 25567, flat world, difficulty normal, pause-when-empty-seconds -1 |
| Plugin jar | `plugins/LastStand-0.1.0.jar` (commit `fbc2cdf`, unchanged - no plugin code was touched) |
| Clients | `AgentView` and `AgentView2`, real 26.3 Craftwire hidden clients, survival, non-op (Craftwire instance ids change on reconnect; tools addressed by player name) |
| Config | pristine (no config edits were needed in this gate) |
| Driver | `test-results/g4/g4b2/tools/run-case.ps1` (scenario DSL: `SRV`, `CLIENT`, `SNAP(F)`, `GET`, `HUD`, `STATE`, `GUI`, `GUIACT`, `JS`, `SHOT`, `CHATREAD/CHATCMD`, `SLEEP`, `WAITLOG`, `EVERY`), scenarios in `test-results/g4/g4b2/scenarios/`, evidence logs in `test-results/g4/g4b2/logs/` |
| Screenshots | `test-results/g4/g4b2/screenshots/` (for a screenshot-capable reviewer; the textual HUD/GUI evidence is quoted in the logs) |

Method: every state claim is server-side (`data get entity <player> Pos|Health|playerGameType|attributes|Inventory`, `laststand status`, server log), plus client HUD/GUI reads for what the player actually sees. Client predictions are not used as evidence.

## Results

| Case | Sub-check | Result | Evidence |
|---|---|---|---|
| G4.8 | Lethal hit downs (not dead screen) | PASS | `logs/g408.log` (g408a) |
| G4.8 | Cannot move | PASS | `logs/g408.log` |
| G4.8 | Cannot jump | PASS | `logs/g408.log` (g408c) |
| G4.8 | Cannot attack | PASS | `logs/g408.log` |
| G4.8 | Zombies ignore downed player | PASS | `logs/g408.log` (g408b) |
| G4.8 | No further damage kills them | PASS | `logs/g408.log` |
| G4.8 | Glowing | PASS | `logs/g408.log`, `screenshots/g408-downed.png` |
| G4.9 | Revive by sneaking 5 s within 2 blocks | PASS | `logs/g409.log` (g409a) |
| G4.9 | Interrupted revive resets | PASS | `logs/g409.log` |
| G4.9 | Bleed-out at 30 s -> spectator | PASS | `logs/g409.log` (g409b), `screenshots/g409-bleedout.png` |
| G4.10 | Dawn revives DOWNED at the shop, 20 HP, survival, normal speed/jump | PASS | `logs/g410.log` (g410a), `screenshots/g410-dawn-downed.png` |
| G4.10 | Dawn revives OUT at the shop, 20 HP, survival, normal speed/jump | PASS | `logs/g410.log` (g410b), `screenshots/g410-dawn-out.png` |
| G4.11 | All down = LOST | PASS | `logs/g411.log` |
| G4.11 | Solo down = LOST | PASS | `logs/g411.log` |
| G4.11 | Last standing player quits = LOST | PASS | `logs/g411.log` |
| G4.12 | Void: spectator, no death screen | PASS | `logs/g412.log`, `screenshots/g412-void.png` |
| G4.12 | `/kill`: spectator, no death screen | PASS | `logs/g412.log`, `screenshots/g412-kill.png` |
| G4.12 | Lava: downed | PASS | `logs/g412.log`, `screenshots/g412-lava.png` |
| G4.12 | Fall: downed | PASS | `logs/g412.log`, `screenshots/g412-fall.png` |
| G4.12 | Drowning: downed | PASS | `logs/g412.log`, `screenshots/g412-drown.png` |
| G4.13 | No friendly fire, melee | PASS | `logs/g413.log` |
| G4.13 | No friendly fire, arrow | PASS | `logs/g413.log` (g413b4) |
| G4.13 | Kit item cannot be dropped | PASS | `logs/g413.log` (g413a, g413d) |
| G4.13 | Kit item cannot be moved into a container / item frame and survive the match | **FAIL** | `logs/g413.log` (g413c, twice) - defect D-3 |

## Details

### G4.8 - lethal hit downs (PASS)

Set-up: both joined, match started, AgentView at `[0.5,100,-9.5]`. `minecraft:damage AgentView 40 minecraft:mob_attack` printed "Target is invulnerable to the given damage type" (the plugin cancels the lethal hit) and the player was DOWNED, not dead:

- `Health 2.0f`, `playerGameType 0` (survival), `movement_speed 0.0d`, `jump_strength 0.0d`, HUD actionbar `Down! 27s`, chat `AgentView is down. Sneak next to them to revive.`, `gui_read {"open":false}` (no death screen), observer client reports `AgentView glowing=true`.
- **Movement**: forward held 1500 ms -> Pos unchanged `[0.5, 100.0, -9.5]`.
- **Jump**: jump held 250 ms -> Y unchanged `100.0`; the same hold on the standing AgentView2 gave Y `100.75` (positive control, g408c).
- **Attack**: downed AgentView attacked a NoAI husk through the client's own attack path (`mc.gameMode.attack`, executed: `attacked husk#24205 dist=2.00`) -> husk `20.0f` unchanged; the standing AgentView2 attacking the same husk -> `15.08f` (positive control).
- **Zombies ignore** (g408b): AgentView DOWNED at `[0.5,100,-21.5]`; `laststand spawn walker 1` spawned a Walker at `[0.5,100,-22.4]` (1 block away). Status over 8 s: Walker `-19.6` -> `-10.4` -> `-1.0` (walked past to the core); downed health `2.0` -> `4.0` (natural regen, never decreased). Positive control: a Walker next to a standing AgentView2 attacked it (`Health 11.0`). The Walker physically pushed the downed player while passing - no targeting or attack.
- **No further damage**: two more `minecraft:damage AgentView 10 minecraft:mob_attack` -> still `playerGameType 0`, `Health 4.0f` (regen), actionbar still `Down! 11s`.

Observation: while DOWNED the player regenerates health (2.0 -> 4.0 in ~20 s, food 20), because `down()` sets health 2 but does not stop natural regeneration. The DOWNED state itself is unaffected (state machine), but the presentation weakens over time. Recorded as a design question, not filed as a defect (same observation as G4b1).

### G4.9 - revive (PASS)

- **Revive**: AgentView DOWNED at `[0.5,100,-9.5]`, AgentView2 sneaking within 2 blocks. Both HUDs showed `Reviving 3/5` then `Reviving 4/5`. After 5 s: AgentView STANDING, `Health 8.0f`, survival, `movement_speed 0.1`, `jump_strength 0.42`, can move (z `-9.5` -> `-9.12`).
- **Interrupted**: 2 s of sneaking then release -> AgentView actionbar back to `Down! 27s` (no Reviving); a new sneak session started at `Reviving 1/5` (counter restarted).
- **Bleed-out**: fresh match, no helper, countdown sampled `Down! 29s` -> `20s` -> `6s`; then the player was OUT: `playerGameType 3` (spectator), tab list shows `AgentView ... gameMode "spectator"`, attributes back to normal (`0.42` / `0.1`).

Note: the helper's actionbar keeps showing the last `Reviving X/5` after release until something else updates it (cosmetic; AgentView's own bar correctly went back to `Down!`).

### G4.10 - dawn revive (PASS, both states)

- **DOWNED** (g410a): night started, AgentView DOWNED (`Health 2.0f`, `playerGameType 0`, actionbar `Down! 27s`), then the wave was killed. Log `[LastStand] Dawn: Night 2 is next`. After dawn: Pos `[0.5,100,3.5]` (player spawn / shop area), `Health 20.0f`, food 20, `playerGameType 0`, `movement_speed 0.1`, `jump_strength 0.42`; moved (z `3.5` -> `3.65`) and jumped (Y `100.0` -> `100.75`).
- **OUT** (g410b): `/kill` during night made AgentView spectator (`playerGameType 3`), then dawn revived it to survival at `[0.5,100,3.5]`, health 20, normal attributes, can move and jump.

Note: the `WAITLOG Dawn` poll missed the line because the zombie-kill loop had already drained it; the `[LastStand] Dawn: Night 2 is next` line is in the log itself. `logs/g410-attempt1.log` is a first run whose jump check used a 0-length key press (which does not register in this client build) and was superseded by the rerun.

### G4.11 - LOST conditions (PASS, three runs)

- **All down**: both downed -> `[LastStand] Game over: The team went down`, `phase=LOST`, client title `Game over / The team went down`, `phase=LOBBY` after the 10 s ending.
- **Solo down**: single joined player downed -> same LOST -> LOBBY.
- **Last standing quits**: AgentView downed, AgentView2 quits (`AgentView2 left the game`) -> `Game over: The team went down` -> `phase=LOST` -> `phase=LOBBY`; the client was reconnected afterwards.

### G4.12 - death causes (PASS)

Each run: both joined, match running, AgentView standing, then the cause.

| Cause | How | Result |
|---|---|---|
| Void | `tp AgentView 0 -80 0` | `playerGameType 3` (spectator), teleported to `[0.5,100,3.5]`, health 20, `gui_read {"open":false}` |
| `/kill` | `minecraft:kill AgentView` | `playerGameType 3` (spectator) at `[0.5,100,3.5]`, health 20, `gui_read {"open":false}` |
| Lava | lava block placed, player teleported into it | DOWNED: `Health 3.0f`, `playerGameType 0`, actionbar `Down! 24s`, speed/jump 0 |
| Fall | `tp AgentView 0 140 -20` (40-block fall) | DOWNED: `Health 2.0f`, `playerGameType 0`, actionbar `Down! 26s` |
| Drowning | water shaft with stone lid, player submerged | DOWNED: `Air` `181s` -> `-11s` -> `-4s`, `Health 2.0f`, `playerGameType 0`, actionbar `Down! 25s` |

No death screen was shown in any of the five runs (`gui_read {"open":false}`). Paper 26.3 maps both void and `/kill` to the plugin's VOID/KILL branch as designed.

### G4.13 - friendly fire, drop, containment (FAIL on containment)

- **Melee friendly fire**: AgentView2 attacked AgentView (client attack path, `dist=2.00`) -> AgentView `Health 20.0f` unchanged; the same attack on a husk did damage (`20.0f` -> `15.08f`).
- **Arrow friendly fire** (g413b4): full-charge bow shot (real `use` key held 1500 ms) -> husk in the same line of fire `20.0f` -> `13.11f` (positive control), then the identical shot at AgentView -> `Health 20.0f` unchanged.
- **Drop**: in LOBBY the drop key dropped a torch (`Torch ... {id: "minecraft:torch", count: 1}`). In a match the same key press on the kit sword left the inventory byte-identical and produced no item entity (`No entity was found`) - blocked by `GameListener.onDrop`.
- **Container (FAIL)**: during a match, the kit stone sword was moved from hotbar slot 0 (chest GUI slot 54) into chest slot 0 with `gui_action move_item`. After `laststand stop` the chest still held it: `4, 100, -6 has the following block data: [{Slot: 0b, id: "minecraft:stone_sword", count: 1}]`. Reproduced twice.
- **Item frame (FAIL)**: the kit bow was placed into an item frame (entity interact). After the match the frame still held it: `Item Frame has the following entity data: {id: "minecraft:bow", count: 1}`.
- The player's own saved inventory is restored correctly, so the kit item in the chest/frame is an extra item that survived the match -> filed as **D-3 (S2)**.

## Defects filed

- **D-3 (S2, G4.13)**: kit items can be moved into a chest and an item frame and survive the match. See `test-results/defects.md`.

## Notes / caveats

- This Craftwire client build does not land hits from the `attack` input key; the attack checks used the client's own `mc.gameMode.attack` call (the same client code path a left click uses), with a husk positive control in every run.
- A 0-length `jump` press does not register either; jump was verified with a 250 ms hold and a standing positive control.
- `input ... mode hold` does not auto-release the key even with `durationMs`; every hold is followed by an explicit release in the scenarios (an early run left `forward` held and the player drifted once restored - the affected runs were redone).
- Screenshots are saved for a screenshot-capable reviewer; the HUD/GUI text evidence for each is in the logs.
- No plugin code, config or balance was changed. `LEDGER.md` was not touched.

## Final state

Server READY in LOBBY with `testmap` applied (`laststand stop; reset; testmap`), `placed=0 zombies=0`, pristine config; `AgentView` and `AgentView2` connected in survival.
