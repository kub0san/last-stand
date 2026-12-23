# Last Stand, step 2: core game loop

Do `IMPLEMENTATION_GUIDE.md` (step 1) first: build fixes and acceptance checks. This bundle already contains both steps.
The owner wants the loop proven first, so fix step 1 blockers quickly and leave climber tuning until the loop works.

## Status
- Written: `core/Match`, `core/Wave`, `game/*`, `zombie/ZombieHooks`, `MatchTest`, and edits to `ZombieGoal`,
  `ZombieSpawner` (now `spawn(type, healthMultiplier)`), `BuildListener` (now takes a `mayEdit` predicate), `DevCommand`,
  `LastStandPlugin`, `plugin.yml`, `config.yml`.
- Checked: only `core/`, by a plain-Java smoke run. Nothing using Bukkit/Paper has been compiled or run; JUnit not run.
- If a server already has `plugins/LastStand/config.yml`, delete it or merge in `player-spawn` and `match`.

## Behaviour (keep as is)
- Flow: join, start, day (60 s), night, repeat for 15 nights; win after night 15. Loss: shop at 0 or nobody standing.
- No retries. No bosses, shop, cash or night modifiers yet. Nights 5/10/15 are 30% bigger.
- Lethal damage downs a player. A sneaking teammate within 2 blocks revives in 5 s; bleed-out after 30 s of no help
  means spectator until dawn. Downed players are revived at dawn. A solo player going down loses.
- Building and breaking only by day. Breaking your own block refunds it.
- Late joiners during a night spectate until dawn.
- Inventory, location and game mode are saved on entry and restored on leave, stop or match end.
- The kit in `Game.kit` is a stopgap for the shop.
- Stragglers glow after 45 s idle, are removed after 90 s idle, and a 480 s backstop after the last spawn clears a whole stuck wave.
- Balance numbers (`Wave.of`, config `match`) are first guesses; report timings, do not retune silently.

## Acceptance checks
Headless: `testmap`, `start dry`, `status`, `skip`, `stop` (all under `/laststand`).
| # | Do | Expect |
|---|----|--------|
| 1 | `start dry`, `skip` | night starts, zombies spawn, shop drops only at night, loss at 0, reset after 10 s |
| 2 | Set `match.nights: 2`, high shop health, kill spawned zombies (`/kill @e[type=zombie]`) after all spawn | DAY, NIGHT, DAY, NIGHT, WON |
| 3 | `stop` mid-night | zombies and placed blocks gone, phase LOBBY |

With players (two clients or bots):
4. Down, revive, bleed out, respawn at dawn; whole team down loses.
5. Zombies ignore downed, spectating and non-joined players; no friendly fire; downed players cannot attack or build.
6. Quit mid-match and reconnect: original inventory, location and mode are back.
7. `/kill` and falling into the void leave the player spectating, not dead.
8. A non-op can use only `join` and `leave`.
9. Time a full 15-night run with 4 players; the target is 30-40 minutes. Report minutes per night.

## Pitfalls
- A server crash loses saved inventories (memory only). Persist them before using this on a server with real items.
- Verify inventory restore on quit survives a reconnect; this is the riskiest player-data path.
- `Participant.normal()` assumes default walk speed 0.2 and jump strength 0.42.
