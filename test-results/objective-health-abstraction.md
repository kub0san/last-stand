# Round: #51 Objective Health Abstraction

Date: 2026-12-29
Build: LastStand-0.1.0.jar (latest)

## Summary
Objective health abstraction wired into `Match` to replace single shop usage, enabling multiple declared objectives with D2 win/loss semantics. Victory requires every declared objective alive at final sunrise; defeat when the core is destroyed.

## Changes
- `ObjectiveHealth` interface (`core/ObjectiveHealth.java`): `max()`, `current()`, `isAlive()`, `damage()`, `repair()`, `reset()`
- `ShopObjectiveHealth` inner class (`core/Match.java`): mirrors shop fields (`shop`/`shopMax`) as the core objective's `ObjectiveHealth` implementation
- `Match.addObjectiveHealth(String, ObjectiveHealth)`: registers additional objectives beyond the core
- `Match.objectivesAlive()`: checks core + all registered objectives are alive (current > 0)
- `Match.endNight()`: win/loss aggregation — victory requires surviving all nights AND all declared objectives alive; any destroyed objective before final sunrise yields defeat
- `Match.damageShop()`: delegates to core objective health with phase gating (NIGHT only)
- `Match.repairShop()`: delegates to core objective health with phase gating (DAY only)

## Test Results (`src/test/java/dev/laststand/core/MatchTest.java`)
- `coreObjectiveHealthMirrorsTheShop`: verifies shop fields are backed by `coreObjectiveHealth()` — current/max consistent, `isAlive()` reflects shop > 0, damage/repair phase-gated
- `registeredObjectiveDestroyedBlocksVictoryAtFinalSunrise`: battery objective at 50 HP reduced to 0 → `objectivesAlive()` false → `endNight()` returns `LOST` / `DEFEAT`
- `registeredObjectiveAliveAllowsVictory`: battery at 50 HP after 10 damage → `objectivesAlive()` true → `endNight()` returns `WON` / `VICTORY`
- `addObjectiveHealthRejectsBlankId`: blank/null IDs throw `IllegalArgumentException`

## Aggregation Rule (D2)
- **Defeat**: core objective destroyed (first declared, shop-backed) → immediate DEFEAT. Also: if any registered objective's health reaches 0 before the final sunrise, victory is blocked and the match ends in defeat.
- **Victory**: all configured nights survived + every declared objective still alive (current > 0) at the moment of victory evaluation (final sunrise).

## Map Configuration Example (map.yml objectives list form)
```yaml
objectives:
  - id: core
    at: [0, 100, 10]
    reach: 1.8
  - id: generator
    at: [10, 100, -5]
    reach: 2.5
```
Absent `objectives:` key defaults to the single implicit core (legacy behavior preserved).

## Build
`.\\gradlew.bat build` — green, all tests pass (exit 0).