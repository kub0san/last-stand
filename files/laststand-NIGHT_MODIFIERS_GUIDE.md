# Last Stand: night modifiers

Patch: `laststand-night-modifiers.patch`. Apply AFTER `laststand-shop-and-zombies.patch` (made on `master` 2a1c96f).
Checked: both apply in order; `core/` passes a smoke run. NOT checked: not compiled against Paper, not run in game.

## Apply
Finish the shop and zombies guide first. Then `git apply --3way laststand-night-modifiers.patch`, run
`./gradlew clean test build`, and add the `modifiers` block to existing server configs.

## Behaviour
- From night 3, every non-boss night gets one modifier, never the same twice in a row. Announced at dawn.
- Thick Fog: Blindness for standing and downed players during the night (spectators excluded).
  `modifiers.fog-effect: darkness` is the milder option. Blindness also stops sprinting.
- Swarm: 1.6x walkers and runners at 0.6x health (kill rewards unchanged, so it pays more).
- Climber Night: half the walkers become climbers.
- `/laststand modifier <none|fog|swarm|climbers>` (admin, day only) forces tonight's modifier.

## Acceptance checks (PASS/FAIL/BLOCKED with evidence)
1. Force each modifier; dawn message, boss bar and night title match it, and counts match `status`.
2. Fog appears at nightfall and is gone at dawn, win, loss, `stop`, `leave`, spectating and reconnect.
3. In fog, confirm a downed teammate can still be found and revived; report how hard it is.
4. Over a full run: none on nights 1, 2, 5, 10, 15, and no repeats back to back.
5. Shop still works by day, and `modifiers.enabled: false` turns everything off.
6. Rerun TESTING_PLAN.md gates G2 and G3.
