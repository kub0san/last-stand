# Master Test Plan — Last Stand (consolidated)

**Status:** testing PAUSED (no runtime server/bots/clients run yet). This plan is the execution contract when testing resumes.
**Sources kept in mind:** `TESTING_PLAN.md` (master, step1+2), `TESTING_PLAN_STEP1.md` (step 1), `IMPLEMENTATION_GUIDE.md` (step 1), `IMPLEMENTATION_GUIDE_STEP2.md` (step 2), `C:\Projects\MCTEST_AGENT_GUIDE.md` / mctest (https://github.com/kub0san/mctest).
**Rule:** this plan sets ORDER. Guides define design/behavior. Do not retune balance or change design to force a pass; record and ask owner.

## 0. Non-negotiables (from master plan)
- Nothing Bukkit-facing was runtime-verified at authoring time; only `core/` unit tests passed (G0). Assume defects exist.
- Result = PASS / FAIL / BLOCKED with evidence (command + log excerpt, coordinates, screenshot path). "Looks fine" / code reading = not evidence. Untested = never PASS.
- One test server, one user at a time. Only compile, unit tests, and code review may run in parallel.
- Commit after every passed gate and every fix.
- No design/balance changes without owner decision. Escalate after 3 failed fix attempts on one defect, or if fix needs design change/NMS.

## 1. Roles
| Role | Does | Does not |
|---|---|---|
| Orchestrator | owns ledger, assigns one task at a time, checks evidence, opens/closes gates | write code |
| Builder (@coder) | build/compile fixes, defect fixes, unit tests | approve own fix |
| Environment (subagent, mctest/Craftwire) | test server, bots, logs/screenshots, reset between cases | change plugin code |
| Tester (subagent) | runs cases exactly as written, files defects | fix them |
| Reviewer (subagent) | reviews each fix diff against guides | |

Delegation packet must include: goal, files to read, case IDs, commands, expected result, evidence to return, "do not change design". Subagents do not share context.
Visual evidence: orchestrator cannot view screenshots/photos; screenshot review must be delegated to a subagent that can.

Ledger: `test-results/LEDGER.md` (`ID | gate | result | evidence path | defect | retest`).
Defect: `D-n | severity(S1 crash/data-loss/match-cannot-finish, S2 rule broken, S3 feel/cosmetic) | case | steps | expected | actual | log | suspected file`.

## 2. Fix loop
1. Tester reproduces twice and files defect.
2. Builder adds failing unit test if logic is in `core/`, else writes reproducing steps, then fixes (minimal).
3. Reviewer checks diff against guides. Tester reruns the case and the whole current gate.
4. After any fix to `game/`, `zombie/` or `arena/`, rerun G2 and G3.
Stop and report to owner after 3 failed attempts on one defect, or if fix needs design change or NMS.

## 3. Environment / preflight (before G1)
- Paper 26.3 (pin; 26.4 UNVERIFIED for Craftwire). Java 25 (`C:\Tools\Java\zulu25`). Disposable flat world, `difficulty=normal`, `pause-when-empty-seconds=-1`.
- Delete any old `plugins/LastStand/config.yml`. Disposable world only (`testmap` overwrites blocks).
- Commands: `/laststand <...>` (`join|leave|start [dry]|stop|skip|testmap|wall <z> <height> [mat]|spawn <type> [n]|status|clear|reset`).
- Reset between cases: `stop`, `reset`, `testmap` (step1 also allows `reset` then `testmap`).
- mctest: use `C:\Tools\mctest\mctest.exe` / daemon `127.0.0.1:24817` per `C:\Projects\MCTEST_AGENT_GUIDE.md`. Create/start a temporary Paper 26.3 server, deploy built jar, capture logs (`server logs` / Craftwire `logs`), use console for headless commands.
- Craftwire (hub `127.0.0.1:7777`): `server_command`, `server_eval`, `world_query`, `world_edit`, `wait_for` for assertions; bots for player cases only after 26.3 bot viability confirmed. Screenshots only via hidden client (`client_process`) — bots have no renderer. **If bot library does not support 26.3, mark bot/player cases BLOCKED and put them in owner playtest sheet (§8). Do not fake.**
- Evidence folder: `test-results/g<gate>/` with logs, command transcripts, screenshots (named by case id).

## 4. Gate map (open next only when previous has no open S1/S2)

### G0 — Build (DONE, evidence recorded)
- G0.1 `./gradlew clean test build` succeeds; jar contains `plugin.yml` with real version. Evidence: `test-results/g0-build.txt`.
- G0.2 Unit tests (core, plain Java): Cuboid swapped corners; each BuildRules edge (min/max inclusive); Wave for nights 1,3,4,15 and players 0,1,6 (+ health multipliers); Match skipDay, start twice throws, no events after WON/LOST. Also covers PlacedBlocks remove+clear (step1). Evidence: 13 tests pass.
- Tooling note: Gradle wrapper 9.8.2 (run-paper 3.1.0 requires Gradle plugin API 9.7.0; 9.1.0 failed configure). No code/behavior change.

### G1 — Boot (headless, mctest/Craftwire)
Covers master G1 + step1 G1.
- G1.1 Server starts, plugin enables, no exceptions. Evidence: startup log tail.
- G1.2 `testmap`, `status` reports phase=LOBBY, placed=0, zombies=0 (and positions/count as available). Evidence: command output/log.
- G1.3 Bad config (unknown block, no spawns, 2-number position): clear error, server stays up. Restore config. Evidence: log shows clear error + server still responds.
- G1.4 `stop` with no match, and `reset` twice: no errors. (Also step1: `reset` and `clear` with nothing to remove.)

### G2 — Zombie smoke (headless, LOBBY)
Covers master G2 + step1 G2/G3 basics.
- G2.1 `spawn walker 3`: all within 2 blocks of 0,100,0 in <60s. Evidence: `status`/`world_query` positions over time.
- G2.2 `wall -10 3`, `spawn walker 3`: claw, break, reach core; `placed` drops only after breaking.
- G2.3 `wall -10 4`, `spawn climber 3`: cross it; `placed` unchanged. If only G2.3 fails, log and continue; climber tuning waits for G6 (walkers must pass now).
- G2.4 (step1) `wall -10 3 STONE_BRICKS`: ~2.4x slower per block than planks (timed evidence).
- G2.5 (step1) `wall -10 8`, `spawn walker 1`: still breaches.

### G3 — Game loop (headless)
Covers master G3.
- G3.1 `start dry`: phase DAY night 1; NIGHT after ~60s; `skip` ends a day early.
- G3.2 Zombies spawn at night only; count matches `Wave.of(night, players)`; dry run no players = night 1 computes as 1 player (5 zombies).
- G3.3 Shop loses health only at night; at 0: LOST, zombies gone, LOBBY ~10s later.
- G3.4 `match.nights: 2`, high shop health, kill zombies until spawning ends: DAY,NIGHT,DAY,NIGHT,WON.
- G3.5 `stop` in day, in night, and during 10s ending: LOBBY, no zombies, no placed blocks.
- G3.6 Start again 3 times in a row: identical behaviour, no duplicate timers (day counts down 1/sec).
- G3.7 `start dry`, then `wall -10 3` during day (admin wall works in match). At night zombies break through and damage shop: night never stalls. Separately confirm straggler handling: zombie lost in geometry glows 60s after last spawn and removed at 180s.

### G4 — Players (2 real clients minimum; bots only if 26.3-verified)
Covers master G4 + step1 G4/G5 player checks.
- **Precheck:** confirm bot/client support on 26.3. If not: BLOCK and hand to owner playtest sheet.
- G4.1 Build refusals (LOBBY, survival, non-bypass): shop zone, spawn zone, above y=108, outside box, non-listed block, bucket use. Action bar/message evidence.
- G4.2 Map blocks unbreakable; own blocks break and refund exactly one.
- G4.3 In match: build/break by day; refused at night, when downed, and for non-joined players.
- G4.4 join,start: saved, kit given, teleported. `stop`: inventory/location/gamemode restored exactly.
- G4.5 Same via `leave`, via match WON/LOST, and via quit then reconnect (in STANDING, DOWNED, OUT).
- G4.6 `/stop` the server mid-match, restart, reconnect: original inventory back. **S1 if fail. Approved fix path:** persist saved state to disk (design decision pre-approved by plan) — only implement after repro+owner confirms.
- G4.7 Join during lobby, day, night (spectate until dawn), and ending window.
- G4.8 Lethal hit downs; cannot move/jump/attack; zombies ignore; no further damage.
- G4.9 Revive by sneaking within 2 blocks for 5s; interrupted revive resets; bleed-out at 30s gives spectator.
- G4.10 Dawn revives DOWNED and OUT, at shop, full health, survival, normal speed/jump.
- G4.11 All down = LOST. Solo down = LOST. Last standing player quits = LOST.
- G4.12 Void and `/kill`: spectator, no death screen. Lava/fall/drowning: downed.
- G4.13 No friendly fire (melee or arrow). Kit items cannot be dropped. Check cannot be moved into container/item frame and survive match; report if can.
- G4.14 Non-op can run only `join` and `leave`.

### G5 — Full run
- G5.1 One unmodified 15-night run with 4 clients, or longest possible. Log per night: seconds, zombies spawned, shop health, downs, stragglers removed. Target 30-40 min total; report, do not retune.
- G5.2 Two matches back to back without restart: no leftover blocks, zombies, boss bars, glow, or spectators.

### G6 — Zombie behaviour depth
Covers master G6 + step1 G3/G5.
- G6.1 Two walls (`wall -14 3`, `wall -8 5`) with climbers; STONE_BRICKS ~2.4x planks.
- G6.2 Hand-built: 1-wide wall, corner, overhang, enclosed player, diagonal gap, stairs. No zombie idles >15s beside a placed block without clawing or climbing.
- G6.3 Pillar 4 up: walkers go to shop; climbers follow if pillar is in their way.
- G6.4 No hits through walls; no burning, drops, or reinforcements.
- G6.5 TNT beside map and placed wall damages only the wall.

### G7 — Load
- `spawn walker 50` twice with walls up, then night 15 with 6 players (88 zombies total, 30 alive cap).
- Record `/mspt` and `/tps`. Flag average mspt > 40. Watch exceptions and memory growth over 3 matches.

## 5. Evidence checklist per case
- command(s) issued
- expected vs actual
- log excerpt / status output / coordinates
- screenshot path when visual (reviewed by screenshot-capable subagent)
- environment: server version, jar version/hash, config used, fresh/reset state

## 6. Known risks to probe first (from code review; not defects)
- G4.6: inventory save is memory-only (crash loses). Reproduce before any fix.
- G4.13: kit drop blocked but container/item-frame move not obviously blocked.
- G4.8/G4.10: downed movement uses speed 0 + jump strength 0 (verify real client); dawn/bleed/solo-quit edges.
- G3.2: wave size uses `players.size()` including DOWNED/OUT/spectators.
- G2/G6: climber velocity tuning may need adjustment (`ZombieGoal.climb`); claw search radius may miss diagonal/concave gaps.
- G1.3: missing spawn `radius` / missing `blocks` may throw less-clear NPE.
- G7: per-second pathfinding per walker, per-tick climber raytrace, per-claw block-damage packets.

## 7. Design/balance questions for owner (ask before changing)
1. G4.6 persistence-to-disk fix if restart loses inventory — confirm when reproduced.
2. Wave scaling: count all joined players (current) vs only standing players?
3. Dry-run semantics (`start dry` forces standing=1) and joining during ending window.
4. Revive gives 8 HP, dawn gives 20 HP — intended?
5. Bleed-out ticks during day / pauses while helper sneaks — intended?
6. Shop pressure (`shop-hit=5`, `shop-health=1000`) and 60s day for all nights — confirm after timing evidence, no silent retune.

## 8. Owner manual playtest sheet (BLOCKED/player cases + feel)
Use when bots/clients unavailable or after automated gates:
1. Did building by day give enough time?
2. Which night first felt hard?
3. How long was the run?
4. Was reviving tense or annoying?
5. Did anyone find a spot zombies could not reach? Where?
6. Did anything feel unfair or boring?
Also run blocked G4 cases with two real clients: build refusals, own-block refund, kit/container/item-frame restrictions, quit/reconnect (standing/downed/out), server restart mid-match, down/revive/bleed-out/dawn, void//kill/lava/fall/drowning, non-op permissions.

## 9. Execution order when resumed
1. Preflight: confirm Paper 26.3 mctest instance + Craftwire availability/bot viability; record versions.
2. G1 (delegate to environment/tester subagent). Gate check.
3. G2 then G3 (headless). Gate check.
4. G4 (needs 2 clients/bots) — pause for owner if unavailable.
5. G5, G6, G7. Collect timings/mspt.
6. File report (§5 in TESTING_PLAN.md): verdict, gate table, open defects by severity, BLOCKED cases+why, night timing table, code changes with reasons, design questions.
