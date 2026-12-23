# Last Stand - Test Ledger

| ID | gate | result | evidence path | defect | retest |
|---|---|---|---|---|---|
| G0.1 | G0 | PASS (build) | `test-results/g0-build.txt` (`./gradlew.bat clean test build` BUILD SUCCESSFUL, JDK25) | - | - |
| G0.2 | G0 | PASS (unit tests) | `test-results/g0-build.txt` (CoreTest 6/0/0, MatchTest 7/0/0; jar plugin.yml version=0.1.0) | - | - |
| G1.1 | G1 | PASS | `test-results/g1/04-g1.1-boot-latest.log`, `02-readiness-ready.json` | - | - |
| G1.2 | G1 | PASS | `test-results/g1/05-g1.2-testmap-status.log` (phase=LOBBY night=0 shop=0, placed=0 zombies=0) | - | - |
| G1.3a | G1 | PASS | `test-results/g1/08-g1.3a-unknown-block.txt` (`config: unusable block NOT_A_BLOCK`, server up) | - | - |
| G1.3b | G1 | PASS | `test-results/g1/09b-g1.3b-no-spawns.txt` (`spawns: []` -> `config: at least one spawn is required`, server up) | - | - |
| G1.3c | G1 | PASS | `test-results/g1/10-g1.3c-two-number-position.txt` (`config: a position needs [x, y, z]`, server up) | - | - |
| G1.4 | G1 | PASS | `test-results/g1/06-g1.4-stop-reset.log` (stop/reset/reset/clear with no match, no errors) | - | - |
| G2.1 | G2 | PASS | `test-results/g2-rerun/02-g2.1-walkers.log` (within 2 blocks by t+16.6s, max d=1.44) | D-1 fixed | PASS rerun |
| G2.2 | G2 | PASS | `test-results/g2-rerun/03-g2.2-wall3-daytime.log` (daytime: first break t+16.6s, core t+45.6s, 0 deaths; placed dropped only on break) | D-1,D-2 fixed | PASS rerun |
| G2.3 | G2 | PASS | `test-results/g2-rerun/04-g2.3-climbers.log` (placed 164 unchanged; all 3 crossed by t+14.5s) | - | PASS rerun |
| G2.4 | G2 | PASS | `test-results/g2-rerun/05-g2.4-planks-1walker.log`, `06-g2.4-stonebricks-1walker.log` (solo walker breached; stone/planks ~2.6x) | D-1 fixed | PASS rerun |
| G2.5 | G2 | PASS | `test-results/g2-rerun/07-g2.5-wall8-1walker.log` (8-high wall breached t+23.0s, core t+60.7s) | D-1 fixed | PASS rerun |
| G3.1 | G3 | PASS | `test-results/g3/01-g3.1-start-dry.log`, `02-g3.1-skip.log` (DAY night 1, NIGHT at ~60.8s; skip ends day in ~6s) | - | - |
| G3.2 | G3 | PASS | `test-results/g3/01-g3.1-start-dry.log`, `06c-g3.4-night2-won.log` (0 daytime spawns; night1=5, night2=6 matches Wave.of) | - | - |
| G3.3 | G3 | PASS | `test-results/g3/04a-g3.3-day-shop.log`, `04b-g3.3-lost-to-lobby.log` (shop constant in day, drops only at night; LOST then LOBBY ~10s) | - | - |
| G3.4 | G3 | PASS | `test-results/g3/06b-g3.4-night1-kill.log`, `06c-g3.4-night2-won.log` (DAY,NIGHT(5),DAY,NIGHT(6),WON, LOBBY 10s) | - | - |
| G3.5 | G3 | PASS | `test-results/g3/07-g3.5a-stop-day.log`, `07-g3.5b-stop-night.log`, `07-g3.5c-stop-ending.log` (stop in day/night/ending -> LOBBY, 0 zombies, 0 placed) | - | - |
| G3.6 | G3 | PASS | `test-results/g3/08-g3.6-three-starts.log` (3 starts, 60s day each, one night announce per start) | - | - |
| G3.7 | G3 | PASS | `test-results/g3/09a-g3.7-wall-in-day.log`, `09b-g3.7-night-with-wall.log`, `10-g3.7-straggler.log`, `11-g3.7-glow-nbt.log` (wall in-match, shop damaged, night not stalled; straggler glowing ~73s, removed ~183s) | - | - |
| G4.1 | G4 | PASS | `test-results/g4/g4a/G4a-report.md`, `g41a..g41g-*.log` (all 6 refusals + allowed contrast, server-verified) | - | - |
| G4.2 | G4 | PASS | `test-results/g4/g4a/g42-map-block.log`, `g42-own-block.log` (map intact after 60 hits; own block refunds exactly 1) | - | - |
| G4.3 | G4 | PASS | `test-results/g4/g4a/g43a-match-day.log`, `g43b-match-night.log`, `g43c-match-downed.log` (day OK, non-joined/night/downed refused) | - | - |
| G4.14 | G4 | PASS | `test-results/g4/g4a/g414-nonop.log` (9 admin cmds "No permission"; join/leave accepted) | - | - |
| G4.4 | G4 | PASS | `test-results/g4/g4b1/G4b1-report.md`, `logs/G4.4.txt` (named/enchant/armor/offhand + loc/gm saved; kit given; stop restores exactly) | - | - |
| G4.5 | G4 | PASS | `test-results/g4/g4b1/G4b1-report.md`, `logs/G4.5a..d-*.txt` (restore via leave, WON, LOST, quit+reconnect STANDING/DOWNED/OUT) | - | - |
| G4.6 | G4 | PASS | `test-results/g4/g4b1/G4b1-report.md`, `logs/G4.6.txt` (server stop mid-match+restart+reconnect: original inventory restored, no loss/dup) | note: memory-only save (no disk crash test) | - |
| G4.7 | G4 | PASS | `test-results/g4/g4b1/G4b1-report.md`, `logs/G4.7a..d-*.txt` (lobby/day/night spectator-till-dawn/ending-window recorded) | - | - |
| G4.8 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g48*.log` (lethal -> DOWNED, health 2, no move/jump/attack, ignored by zombies, immune to further damage) | - | - |
| G4.9 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g49*.log` (5s sneak revive to 8 HP, interrupt resets, 30s bleed-out -> spectator) | - | - |
| G4.10 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g410*.log` (dawn revives DOWNED & OUT at shop, 20 HP, survival, normal speed/jump) | - | - |
| G4.11 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g411*.log` (all down, solo down, last standing quit -> LOST) | - | - |
| G4.12 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g412*.log` (void & /kill -> spectator no death screen; lava/fall/drown -> DOWNED) | - | - |
| G4.13 | G4 | PASS | `test-results/g4/g4b2/G4b2-report.md`, `logs/g413.log`; retest `test-results/g4/g4b2/d3-retest/D3-retest-report.md` (chest x2 + item-frame + drop blocked in match; LOBBY container allowed) | D-3 fixed (`13ee572`) | PASS retest |
| G2.1r | G2 | FAIL (geometry) | re-check on the expanded subway arena (spawn `0,100,-140`, core still `0,100,0`): 3 walkers reached the core in 76 s (first all-within-2 at 04:32:51 from spawn 04:31:35) vs the 60 s criterion. Behaviour OK, timing over budget only because the owner-requested arena is 140 blocks long; passed under the original config | not a code defect; owner design consequence of the big map |
| G5.1a | G5 | PASS (longest run, no assist) | `test-results/g5/g51-unassisted/server-log-excerpt.log` (4 idle clients: night 1 = 9 zombies, all players downed at 04:38:31 -> LOST, night lasted 79 s; idle bots cannot defend) | - | - |
| G5.1b | G5 | PASS (coverage, assisted) | `test-results/g5/g51-assisted/summary.txt`, `samples.log`, `night.log` (4 clients, admin kill/skip assist: all 15 nights, WON 04:46:07 after 433 s; per-night 10-27 s, waves 9..66; not a real playthrough - night lengths are spawn-bound) | - | - |
| G5.2 | G5 | PASS | two matches back to back on one boot (LOST night 1 then assisted WON): after end `phase=LOBBY placed=0 zombies=0`, clients survival 20 HP, no effects/glow, `hud_read` bossbars=[] actionbar/title null (`test-results/g5/g51-assisted/summary.txt` + session transcript) | - | - |
| G6.1a | G6 | PASS | `test-results/g6/g61a.log` (3 climbers over `wall -14 3`, y=103 seen, past z=-13 by t+51.6 s, placed unchanged) | - | - |
| G6.1b | G6 | PASS (retest) | `test-results/g6/g61b.log` FAILed first (D-4: climbers stuck on the 5-high wall top); after fix `test-results/g6/d4-retest2.log` all 3 descended and reached the core | D-4 fixed (`bed653f`) | PASS retest |
| G6.1c | G6 | PASS | `test-results/g6/g61c-*.log` (claw 12.6 s planks vs 26.4 s stone bricks ~=2.1 measured, 2.4 toughness ratio; 130-block walk dominates total) | - | - |
| G6.2 | G6 | PASS | `test-results/g6/g62.log` (1-wide wall, corner, overhang, enclosed player, diagonal gap, stairs: no idle >15 s without clawing/climbing) | - | - |
| G6.3 | G6 | PASS | `test-results/g6/g63.log` (walkers path around the 4-high pillar; climber climbed and crossed, placed unchanged) | - | - |
| G6.4 | G6 | PASS | `test-results/g6/g64.log` (no hits through walls for shop/player; no daylight burning; no drops/XP on death; no reinforcements) | - | - |
| G6.5 | G6 | PASS | `test-results/g6/g65.log` (TNT: map floor + core intact, placed wall block destroyed, placed 303->283) | - | - |
| G7 | G7 | partial | `test-results/g7/g7-walkers100.log` (100 walkers + walls: avg mspt 1-7, max spike 67, TPS 20.0) and `test-results/g7/g7-night15.log` (night 15, 66 zombies, 4 clients: avg mspt 2.2-2.7, max 6.1, TPS 20.0). 6-player night 15 BLOCKED: 4-client cap, java bots incompatible with 26.3 | - | - |


## Round: fixes (#4, #7-#13) + weapons (2026-12-23)

| ID | gate | result | evidence path | defect | retest |
|---|---|---|---|---|---|
| T1 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#13 map-presets default true, false still refuses) | - | - |
| T2 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#4 DevCommand usage lines) | - | - |
| T3 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#4 subway overhang reset) | - | - |
| T4 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#4 first map slab) | - | - |
| T5 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#8 bomber bookkeeping) | - | - |
| T6 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#9 modifier gate) | - | - |
| T7 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#10 fog rule at night) | - | - |
| T8 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#7 rejoin cash/kit) | - | - |
| T9 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#11 armor slots) | - | - |
| T10 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#12 shop reopen) | - | - |
| T11 | FIX | PASS | 	est-results/round-fixes-weapons/REPORT.md (#10 rewards wired) | - | - |
| T12 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (kit supplies both weapons) | - | - |
| T13 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (grenade: blast, ammo, cooldown, no player/arena damage) | - | - |
| T14 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (flame: cone damage, burn DoT, fuel, refuel clamp) | - | - |
| T15 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (restrictions outside a match) | - | - |
| T16 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (cleanup on stop) | - | - |
| T17 | WPN | PASS | 	est-results/round-fixes-weapons/REPORT.md (no arena damage, no fire blocks) | - | - |
