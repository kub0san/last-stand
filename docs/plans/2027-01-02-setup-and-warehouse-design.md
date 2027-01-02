# Design: `/laststand setup` and the Warehouse map

**Status:** Validated design (brainstormed 2027-01-02)
**Project:** last-stand
**Summary:** Reintroduce `/laststand setup` as a one-shot bootstrap of the entire game mode — lobby world + structure, bundled maps with generated builds, config, validation — and ship the first real map, "Warehouse": a large warehouse interior where zombies advance along a single fixed waypoint path from a gate to the defended base.

## 1. Goals

1. A fresh server becomes fully playable with one command: `/laststand setup`.
2. The lobby is a real, built space — not a bare spawn coordinate.
3. Map worlds load with their builds included; no bare void starter as the primary experience.
4. Zombies follow a single fixed path defined in map data.
5. The Warehouse becomes the bundled default map (replacing `testmap` on clean setups).

## 2. `/laststand setup [--reset]`

Admin permission, lobby-only (refused during an active match). Staged, idempotent pipeline — each stage creates only what is missing and reports what already existed.

1. **Lobby stage.** If `lobby.*` is unconfigured or the world is missing: create `laststand_lobby` (void world, mob spawning off), generate a physical lobby structure (platform, perimeter walls, lit spawn area), write `lobby.world/x/y/z/yaw/pitch` into config.yml. Otherwise validate and skip.
2. **Map stage.** Install bundled maps that are missing (Warehouse is the bundled default). For each installed map without a world: generate the world **with its builds included** — the warehouse geometry is written by the generator at creation time, not left as bare void. Validate every map definition.
3. **Selection stage.** If `active-map` is unset or points to a missing map, set it to `warehouse`.
4. **Validation stage.** Run the full validation stack (lobby config, map definitions, world ownership markers, resource-pack status) and print a staged report:

```
Setup complete:
  [created] lobby world laststand_lobby + structure
  [created] map 'warehouse' (world generated, 1 spawn group, 1 path, 5 waypoints)
  [skipped] map 'testmap' already present
  [set] active-map: warehouse
  Ready. Start a match with /laststand match start
```

**`--reset` flag:** unloads and deletes plugin-owned lobby/map worlds, restores default config keys for `lobby.*` and `active-map`, then re-runs the full pipeline. Every world deletion requires a valid Last Stand ownership marker; primary and foreign worlds are refused by the existing protection rules.

**Guardrails:** config writes are single-key edits (no full-file rewrite), so user comments and tuning survive. A failure in one stage does not corrupt the others — the report shows exactly what succeeded, what was skipped, and what failed with the reason.

**Implementation shape:** `SetupService` (orchestration) + `LobbyProvisioner` (world + structure) + `SetupCommands` wired into the existing `CommandDispatcher`; the map stage reuses `MapRegistry`/`MapWorldManager`.

## 3. The Warehouse map

**Footprint:** single large hall — interior roughly **96 (X) × 160 (Z)**, walls 20 blocks high, full roof. Concrete/iron-type blocks: polished floor, dark walls, exposed ceiling beams. Deterministic generator; every regeneration produces the identical building.

**Layout (south gate → north base):**

- **Entrance gate** — 5-block-wide opening centered in the south wall; the zombie spawn group sits just inside. Automatic no-build pad around it so players cannot wall zombies into their spawn.
- **Central aisle** — 6-block-wide straight aisle running the full length from gate to base.
- **Shelving rows** — crate/shelf stacks (3 high) fill both sides of the hall in rows with narrow side aisles; decoration and partial cover.
- **Base platform** — raised 2-block platform (9×9) at the north end; shop core at its center, ammo box beside it, no-build pad. Player spawns (4–6 spots) ring the platform facing south down the aisle.
- **Lighting** — ceiling light rows keep the hall readable without trivializing night.

**map.yml wiring:** bounds covering the hall, spawn group `gate`, core + ammo-box objectives, player spawns, no-build pads, build materials, and the new `paths` section.

**Starter-layout rework:** the generic void starter for non-warehouse maps is replaced with a clean flat floor slab across the bounds plus a simple open base platform at the core. Minimal, direct, and it stops competing with real map builds.

## 4. Waypoint path system

**map.yml schema:**

```yaml
paths:
  - id: main
    waypoints:
      - [-84, 100, 78]   # just inside the gate
      - [-84, 100, 20]   # mid aisle
      - [-84, 100, -30]  # approach
      - [-84, 100, -68]  # base platform edge
spawn-groups:
  - id: gate
    path: main          # NEW: binds this group's zombies to the route
```

Spawn groups without `path:` keep today's free pathfinding to the core; existing maps and `testmap` keep working untouched.

**Pure core logic** (`dev.laststand.core.path`, no Bukkit): `PathRoute` holds ordered waypoints, the zombie's current index, the advance radius, and exposes the current movement target plus route progress. Unit-testable: advancing, waypoint reach, final-waypoint handoff.

**Zombie integration:** a zombie spawned into a path-bound group targets the *next waypoint* instead of the core; closing within the advance radius increments the index. On the final waypoint it reverts to existing core-attack behavior. Build defenses on the path work as designed — zombies claw through build pieces (existing toughness mechanics), so walling the aisle is valid but temporary. Climbers keep climb-over; runners follow the route faster. Stuck-zombie recovery still applies so one blocked entity cannot stall the night.

**Accounting:** route following does not change Wave Director accounting — resolution is unchanged. Multiple `paths` with different groups referencing different routes gives later maps branching approaches almost for free.

## 5. Testing

- **Unit:** setup planner (given a state → create/skip action list), `PathRoute` logic, Warehouse map.yml validation.
- **Live (`runServer`):** fresh `setup` creates lobby + warehouse and starts a match; second `setup` reports all-skipped; `setup --reset` rebuilds; a path zombie walks gate → base and attacks the core; a walled aisle is clawed through. Round evidence to `test-results/`.

## 6. Docs and rollout

README: `/laststand setup` command row, Warehouse section, `paths` schema in map-file notes, bundled-map behavior. CHANGELOG entry. Short "one-command setup" note in GAME_DESIGN.md.

Change order for review:

1. Pure core path logic + tests
2. Path schema + zombie integration
3. Warehouse generator + map.yml
4. Starter-layout rework
5. Lobby provisioner + `SetupService`/command + config writes
6. Docs

`testmap` remains valid but is no longer installed on clean setups; existing servers that already have it keep it.
