# Last Stand: testing plan for the orchestrator

This plan sets the ORDER of work and replaces the ordering in both implementation guides. The guides still define design
decisions and behaviour. Acceptance tables in the guides are included here by ID, so run this plan, not three lists.

## 0. Rules
- Nothing Bukkit-facing has been compiled or run. Only `core/` had a smoke run. Assume defects exist.
- Do not change behaviour or balance to make a test pass. If the design looks wrong, record it and ask the owner.
- A result is PASS, FAIL or BLOCKED, each with evidence (command + log excerpt, coordinates, or screenshot).
  "Looks fine" and code reading are not evidence. Never mark an untested case PASS.
- One test server, one user at a time. Only compiling, unit tests and code review may run in parallel.
- Commit after every passed gate and every fix.

## 1. Roles
| Role | Does | Does not |
|---|---|---|
| Orchestrator | holds the ledger, assigns one task at a time, checks evidence, opens/closes gates | write code |
| Builder | build, compile fixes, defect fixes, unit tests | approve its own fix |
| Environment | test server, bots, logs, reset between cases | change plugin code |
| Tester | runs cases exactly as written, files defects | fix them |
| Reviewer | reviews each fix diff against the guides | |

Every delegation must include: goal, files to read, case IDs, commands, expected result, evidence to return, and
"do not change design". Subagents do not share your context.

Ledger (`test-results/LEDGER.md`): `ID | gate | result | evidence path | defect | retest`.
Defect: `D-n | severity | case | steps | expected | actual | log | suspected file`.
S1 = crash, data loss or match cannot finish. S2 = rule broken. S3 = feel or cosmetic.

## 2. Fix loop
1. Tester reproduces twice and files the defect.
2. Builder adds a failing unit test if the logic is in `core/`, else writes the reproducing steps, then fixes.
3. Reviewer checks the diff. Tester reruns the case and the whole current gate.
4. After any fix to `game/`, `zombie/` or `arena/`, rerun G2 and G3.
Stop and report to the owner after 3 failed fix attempts on one defect, or if a fix needs a design change or NMS.

## 3. Environment
Paper 26.3, Java 25, flat world, `difficulty=normal`, `pause-when-empty-seconds=-1`. Delete any old
`plugins/LastStand/config.yml`. Disposable world only: `testmap` overwrites blocks.
Commands below are `/laststand <...>`. `status` is the main observation tool. Reset between cases: `stop`, `reset`,
`testmap`. Player cases need clients. First check whether a bot library really supports 26.3; if not, mark those cases
BLOCKED and put them in the owner playtest sheet (section 6). Do not fake them.

## 4. Gates (a gate opens only when the previous one has no open S1/S2)

### G0 Build
- G0.1 `./gradlew clean test build` succeeds; the jar contains `plugin.yml` with a real version.
- G0.2 Add unit tests: Cuboid with swapped corners; each BuildRules edge (min and max inclusive); Wave for nights
  1, 3, 4, 15 and players 0, 1, 6; Match `skipDay`, `start` twice throws, no events after WON/LOST.

### G1 Boot
- G1.1 Server starts, plugin enables, no exceptions.
- G1.2 `testmap`, `status` reports phase=LOBBY, placed=0, zombies=0.
- G1.3 Bad config (unknown block, no spawns, 2-number position): clear error, server stays up. Restore config.
- G1.4 `stop` with no match, and `reset` twice: no errors.

### G2 Zombie smoke (headless, LOBBY)
- G2.1 `spawn walker 3`: all within 2 blocks of 0,100,0 in under 60 s.
- G2.2 `wall -10 3`, `spawn walker 3`: claw, break, reach core; `placed` drops only after breaking.
- G2.3 `wall -10 4`, `spawn climber 3`: cross it; `placed` unchanged.
If only G2.3 fails, log it and continue. Climber tuning waits for G6; walkers must pass now.

### G3 Game loop (headless)
- G3.1 `start dry`: phase DAY night 1; NIGHT after about 60 s; `skip` ends a day early.
- G3.2 Zombies spawn at night only, and the count matches `Wave.of(night, players)`; dry run with no players = night 1
  computes as 1 player (5 zombies).
- G3.3 Shop loses health only at night; at 0: LOST, zombies gone, LOBBY about 10 s later.
- G3.4 `match.nights: 2`, high shop health, repeat `/kill @e[type=zombie]` until spawning ends: DAY, NIGHT, DAY,
  NIGHT, WON.
- G3.5 `stop` in day, in night, and during the 10 s ending: LOBBY, no zombies, no placed blocks.
- G3.6 Start again three times in a row: identical behaviour, no duplicate timers (day counts down 1 per second).
- G3.7 `start dry`, then `wall -10 3` during day (admin `wall` works in a match). At night zombies break through and
  damage the shop: the night never stalls. Separately, a zombie lost in geometry glows at 45 s idle and is removed at
  90 s idle, while a zombie still damaging blocks survives; a 480 s backstop after the last spawn clears the rest.

### G4 Players (2 clients minimum)
Building (run in LOBBY, survival, non-bypass):
- G4.1 Refused: shop zone, spawn zone, above y=108, outside box, non-listed block, bucket use.
- G4.2 Map blocks unbreakable; own blocks break and refund exactly one.
- G4.3 In a match: building and breaking work by day, refused at night, when downed and for non-joined players.
Join and inventory (S1 if any item is lost or duplicated; test with named and enchanted items, armour, offhand):
- G4.4 join, start: saved, kit given, teleported. `stop`: inventory, location, game mode restored exactly.
- G4.5 Same via `leave`, via match WON/LOST, and via quit then reconnect (in STANDING, DOWNED and OUT).
- G4.6 `/stop` the server mid-match, restart, reconnect: original inventory is back. Treat failure as S1; the fix is
  persisting saved state to disk, which is approved.
- G4.7 Join during lobby, day, night (spectate until dawn), and the ending window.
Death:
- G4.8 Lethal hit downs; cannot move, jump or attack; zombies ignore; no further damage.
- G4.9 Revive by sneaking within 2 blocks for 5 s; interrupted revive resets; bleed-out at 30 s gives spectator.
- G4.10 Dawn revives DOWNED and OUT, at the shop, full health, survival, normal speed and jump.
- G4.11 All down = LOST. Solo down = LOST. Last standing player quits = LOST.
- G4.12 Void and `/kill`: spectator, no death screen. Lava, fall and drowning: downed.
- G4.13 No friendly fire, melee or arrow. Kit items cannot be dropped. Check they cannot be moved into any
  container or item frame and survive the match; report if they can.
- G4.14 Non-op can run only `join` and `leave`.

### G5 Full run
- G5.1 One unmodified 15-night run with 4 clients, or the longest run possible. Log per night: seconds, zombies
  spawned, shop health, downs, stragglers removed. Target total 30-40 min; report, do not retune.
- G5.2 Two matches back to back without restart: no leftover blocks, zombies, boss bars, glow or spectators.

### G6 Zombie behaviour in depth
- G6.1 Step 1 cases: two walls (`wall -14 3`, `wall -8 5`) with climbers; STONE_BRICKS takes about 2.4x planks.
- G6.2 Hand-built: 1-wide wall, corner, overhang, enclosed player, diagonal gap, stairs of blocks. No zombie idles
  over 15 s beside a placed block without clawing or climbing.
- G6.3 Pillar 4 up: walkers go to the shop; climbers follow if the pillar is in their way.
- G6.4 No hits through walls; no burning, drops or reinforcements.
- G6.5 TNT beside map and placed wall damages only the wall.

### G7 Load
`spawn walker 50` twice with walls up, then a night 15 with 6 players (88 zombies total, 30 alive).
Record `/mspt` and `/tps`. Flag average mspt above 40. Watch for exceptions and memory growth over three matches.

## 5. Final report to the owner
Verdict (playable / not), gate table, open defects by severity, BLOCKED cases and why, night timing table,
changes made to the delivered code with reasons, and design questions.

## 6. Owner playtest sheet (with friends)
1. Did building by day give enough time? 2. Which night first felt hard? 3. How long was the run?
4. Was reviving tense or annoying? 5. Did anyone find a spot zombies could not reach? Where?
6. Did anything feel unfair or boring?
