# Last Stand: ten new zombie variants

Patch: `laststand-zombie-variants.patch`. Apply third, after shop-and-zombies and night-modifiers.
Made on `master` 2a1c96f plus those two patches; if your compile fixes changed the same lines, resolve and keep them.
Checked: applies cleanly on that base; `SpecialMix` passes a smoke run. NOT checked: not compiled against Paper, not
run in game, JUnit not run.

## Apply
`git apply --3way laststand-zombie-variants.patch`, then `./gradlew clean test build`. Add `zombies.disabled: []` to
existing server configs.

## Roster (first night, behaviour)
| Type | Night | Behaviour |
|---|---|---|
| Crawler | 2 | small, fast, leaps |
| Armored | 4 | armor, slow |
| Spitter | 4 | slime-ball spit (3 damage, poison), small poison cloud on death |
| Boomer | 6 | large, explodes on death: hurts players, breaks placed blocks only |
| Toxic | 6 | large poison cloud on death |
| Long Arm | 8 | 3.8 block reach, claws twice as fast |
| Riot | 9 | blocks projectiles from the front |
| Flamer | 11 | short-range flame, sets players on fire (max 4) |
| Electric | 12 | charged zap with slowness (max 4) |
| Guardian | 13 | heals and protects nearby zombies (max 2) |

Specials replace walkers only, from 12% (night 2) rising to 55%, so wave size is unchanged. Numbers are first guesses.
`/laststand spawn <type> [count]` works for every type.

## Acceptance checks (PASS/FAIL/BLOCKED with evidence)
1. Spawn each type: correct look and behaviour; no console errors.
2. Ranged types give a warning, need line of sight, never hit through walls, and ignore downed or spectating players.
3. Poison cannot down a player by itself. Spit, zap, flame and explosions that are lethal DOWN the player.
4. Boomer and Bomber blasts: placed blocks only; no damage to map, paintings, item frames or other zombies.
5. Riot: arrow and bolt from the front blocked; from behind and melee hit.
6. `stop`, win and loss leave no clouds, projectiles or zombies.
7. Debut notice at dawn; disabled types never spawn in waves.
8. Crawler leaps and Boomer size on BOTH maps: nobody gets stuck; check the tower stairs.
9. `spawn walker 20`, `spawn spitter 10`, `spawn guardian 2`: record `/mspt`.
10. Rerun TESTING_PLAN.md gates G2, G3 and the night-modifier checks.
