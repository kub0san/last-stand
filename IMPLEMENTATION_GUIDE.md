# Last Stand, step 1: walls and zombies

## Project context
Co-op wave survival minigame for 4-6 players on Paper 26.3, Java 25. Zombies attack a central shop over 15 nights.
This step is a NEW standalone Gradle project. Vanilla content only: no resource pack, no Bedrock/Geyser work, no NMS.
26.3 is dropped in favour of 26.4 only once Paper 26.4 is stable.

## Status of the code
- Written: every file in this bundle.
- Checked: only the classes in `core/`, with a small plain-Java smoke run.
- NOT checked: nothing importing Bukkit/Paper has been compiled or run, and the JUnit tests have not been run.
- You create: the Gradle wrapper, `.gitignore`, the test server setup, any automated in-game test harness.

## Design decisions (do not change without asking the owner)
- Players may only place whitelisted blocks, inside the arena box, below the height limit, outside no-build zones.
- No-build zones: shop interior plus doorway margin, each spawn radius, extra configured boxes.
- Players, zombies and explosions only destroy player-placed blocks. The map is never damaged.
- Walker: paths to the target; when stuck for 3 s, claws a player-placed block once per second. Damage is shared between zombies.
- Climber: walks straight at a player-built wall 2+ blocks high and goes over it. Map walls are pathed around. Falls back to clawing.
- Walkers ignore players they cannot path to (anti-pillaring) and head for the shop core.
- Every zombie type keeps the claw fallback, so a sealed base can never stall a wave.
- Vanilla zombie AI is removed; `ZombieGoal` is the only behaviour.

## Tasks, in order
1. Commit the bundle. Add the wrapper with a Gradle version that supports Java 25 (9.1 or newer). If `run-paper:3.1.0` fails to resolve, pick a current release that is at least two weeks old.
2. Run `./gradlew test build`. Fix compile errors against `paper-api:26.3.build.277-stable` without changing behaviour. Most likely spots: the `Goal`/`GoalKey`/`Pathfinder` API, `Attribute` constant names, `sendBlockDamage`, `setShouldBurnInDay`.
3. Test server (`./gradlew runServer`): accept the EULA; use a flat world; set `difficulty=normal` and `pause-when-empty-seconds=-1` in `server.properties`. Peaceful removes zombies, and a paused server makes headless tests hang.
4. Run the acceptance checks below. Record pass/fail with evidence for each.
5. Add an automated harness if practical (a test-only plugin or a `/laststand selftest` that runs scenarios over scheduled ticks and logs PASS/FAIL). Check that any bot library supports 26.3 before relying on it.

## Acceptance checks
Console commands, on the test map (`/laststand testmap`; floor y=99, core 0,100,0, spawn 0,100,-26).
`/laststand reset` between cases. `status` prints positions and the tracked block count.

| # | Do | Expect |
|---|----|--------|
| 1 | `spawn walker 3` | all reach within 2 blocks of the core |
| 2 | `wall -10 3`, `spawn walker 3` | they stop at the wall, crack and break it, then reach the core; only then does `placed` drop |
| 3 | `wall -10 4`, `spawn climber 3` | they go over, `placed` unchanged |
| 4 | Two walls (`wall -14 3`, `wall -8 5`), `spawn climber 2` | both crossed |
| 5 | `wall -10 3 STONE_BRICKS`, `spawn walker 1` | breaks through, about 2.4x slower than planks |

Player checks (survival mode; creative ops bypass rules and their blocks are not tracked):
6. Placing in the shop zone, spawn zone, above y=108, outside the box, or a non-whitelisted block is refused with an action bar message.
7. Map blocks cannot be broken; own blocks can; buckets are refused.
8. TNT spawned by command next to the map and a placed wall damages only the wall.
9. Pillar 4 up: walkers go to the shop, climbers only follow if a wall is between them and the player.
10. A fully enclosed player or core is eventually breached by walkers.
11. Zombies do not hit players through walls, burn in daylight, drop loot or spawn reinforcements.
12. Stopping the server removes all placed blocks.

## Tuning and pitfalls
- Climbing uses `setVelocity` from a goal that may tick only every other tick. If climbers slide back, adjust the 0.25 upward value in `ZombieGoal.climb`, not the design.
- Check climbing on 1-wide walls, corners, crowds, and under overhangs.
- Zombies step up 1-block walls by jumping. This is intended.
- Stuck detection is horizontal only on purpose; do not add Y.
- Claw search only looks ~0.7 blocks around the zombie. If a zombie idles near a wall without clawing (diagonal gaps, concave corners), widen `obstacle()`.
- A walker takes any open route around a wall, even a long one. That is intended.
- Keep `core/` free of Bukkit imports so it stays unit-testable.
- All world and entity access stays on the main thread.

## Later steps (do not build now)
Day/night loop and waves, shop health and loss, cash and shop menu, weapons, revive/respawn-at-dawn, Bomber and bosses,
night modifiers. Map reset will reuse the owner's battlegrounds plugin restore system; `Arena.removePlaced()` is a
stopgap. Ask the owner for that code when you get there.
