# G3 Game loop (headless) - results

Date: 2026-12-22
Jar: `LastStand-0.1.0.jar` sha256 `70D1351ADF71882697B45ADF3520A8E427061D061EB9D18159C52E06293A21B3` (commit `fbc2cdf`)
Instance: `1fe89678d3323bf9e55fdca7eca6ddeb` (Paper 26.3-277, flat world, `difficulty=normal`, `pause-when-empty-seconds=-1`)
Headless console only, no players. Sampling: `sample.ps1` (status/commands every N s, timestamped log lines).
Between cases: `laststand stop`, `laststand reset`, `laststand testmap`. Config changes were made with the server
stopped, then the server was restarted (`03-g3.3-config-diff.log`, `05-g3.4-config-diff.log`); the pristine default config
was restored at the end.

## Results

| Case | Result | Evidence | Measured |
|---|---|---|---|
| G3.1 `start dry` -> DAY, NIGHT after ~60 s, `skip` | **PASS** | `01-g3.1-start-dry.log`, `02-g3.1-skip.log` | `Match started` + "Night 1 is coming"; phase=DAY night=1; "Night 1: 5 zombies" at t+60.8 s, phase=NIGHT at t+62.9 s. Skip run: started 21:47:57, `skip` at ~21:48:02, NIGHT announce 21:48:03 (~6 s day instead of 60). |
| G3.2 Zombies spawn only at night, count = Wave.of(night, players) | **PASS** | `01-g3.1-start-dry.log`, `06c-g3.4-night2-won.log` | Day: zombies=0 in every one of 30+ day samples (none with zombies>0). Night 1 dry: exactly 5 zombies (Wave.of(1,0) = round(4.5) = 5). Night 2 dry: exactly 6 zombies (Wave.of(2,0) = round(6) = 6). |
| G3.3 Shop loses health only at night; 0 -> LOST, zombies gone, LOBBY ~10 s | **PASS** | `03-g3.3-config-diff.log`, `04a-g3.3-day-shop.log`, `04b-g3.3-lost-to-lobby.log` | `match.shop-health: 5`. Day: shop stayed 5 for 12.5 s. Night: first zombie hit at 21:49:12 -> "Game over: The shop was destroyed", phase=LOST shop=0 zombies=0; phase=LOBBY at 21:49:24 (~12 s later incl. sampling, ending is 10 s). |
| G3.4 `nights: 2`, high shop health: DAY,NIGHT,DAY,NIGHT,WON | **PASS** | `05-g3.4-config-diff.log`, `06b-g3.4-night1-kill.log`, `06c-g3.4-night2-won.log` | `nights: 2`, `shop-health: 10000`. Night 1 (5 zombies) killed -> "Dawn: Night 2 is next", DAY night=2. Skip -> "Night 2: 6 zombies", killed -> "You survived: All nights cleared", phase=WON, then LOBBY at 21:51:54 (10 s after the 21:51:44 announce). |
| G3.5 `stop` in day / night / ending | **PASS** | `07-g3.5a-stop-day.log`, `07-g3.5b-stop-night.log`, `07-g3.5c-stop-ending.log` | Day: stop -> LOBBY, placed=0, zombies=0. Night (4 zombies alive): stop -> LOBBY, placed=0, zombies=0. Ending: phase=WON observed, stop -> LOBBY at 21:53:29, zombies=0, placed=0. No errors. |
| G3.6 Start 3 times in a row: identical, no duplicate timers | **PASS** | `08-g3.6-three-starts.log` | DAY->NIGHT per run: 21:53:50->21:54:50 (60 s), 21:55:00->21:56:00 (60 s), 21:56:10->21:57:10 (60 s). Exactly one "Night 1: 5 zombies" per start. The dayLeft countdown itself is only shown on the boss bar (no client), so "1 per second" is inferred from the exact 60 s day and from `skip` ending the day in 1 s. |
| G3.7 wall in match, night never stalls, straggler glow/removal | **PASS** | `09a-g3.7-wall-in-day.log`, `09b-g3.7-night-with-wall.log`, `10-g3.7-straggler.log`, `11-g3.7-glow-nbt.log` | Day: `laststand wall -10 3` inside the match -> `Placed 123 blocks`, placed=123. Night: placed 123->119 (breaks at t+20.9/23.0/25.1/35.5 s), shop damage from t+43.9 s steadily 10000->8070 over 125 s - the night never stalled. Straggler: 5 zombies trapped in a barrier box; full NBT dump ~73 s after the last spawn shows `Glowing: 1b` (the `data get ... Glowing` path alone does not resolve, but the dump does). Safety net: zombies=0 at 22:03:27 (~183 s after last spawn), then phase=DAY night=2. |

## Notes
- No plugin exceptions in any G3 run.
- `Paper.ShouldBurnInDay: 0b` visible in the entity NBT (D-2 fix present).
- Config was restored to the pristine default; `advance_time` is `true`; the instance is left READY in LOBBY with `testmap`
  applied (`12-final-state.log`).
