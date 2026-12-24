# Map architecture redesign — architecture & implementation plan (issue #31)

> **Status:** design/plan only, no code changes yet. Target: Paper **26.3**, Java **25**, `api-version: '26.3'`.
> Reference issues/docs: `gh issue view 31`, `docs/weapon-visuals-map-reset-test-plan.md` (B1–B7, D-1),
> `maps/tower/README.md`, `IMPLEMENTATION_GUIDE.md`.
> Reference repositories inspected: `C:\Projects\battlegrounds-core`, `C:\Users\marcus panget\AppData\Local\Temp\opencode\shenanigans-core`.

**Goal:** Replace the single-world, paste-over preset system with a data-driven map registry, one dedicated prebuilt world per map, incremental chunk/section regeneration against an immutable baseline, and a stable gameplay adapter so no gameplay system needs to know which map is active.

**Non-goals:** weapon visuals (#17), balance/TTL tweaks, guide §4 / §7, a WorldEdit or GUI admin UI, NMS section writers (v1).

**Review focus (the harsh criteria this design must satisfy):**
1. Large maps: memory, tick budget, watchdog, load/unload and chunk tickets scale with *built geometry*, not bounding-box volume.
2. Zero code changes to add a map: `map.yml` + prebuilt world archive only; no enum, no switch, no size class in Java.
3. Genuinely incremental regeneration: only changed chunks/sections/cells are written; verification is fail-closed; block entities survive.
4. Reliable world lifecycle: evacuation, freeze, unload ownership, crash recovery, rollback on failed map switch.
5. Intuitive admin config: one self-describing `map.yml` per map, validated before use, surface Y derived from the map.
6. No duplicated restoration systems and no unrelated Battlegrounds functionality ported.

---

## 1. Current implementation assessment

### 1.1 What exists today

| File | Responsibility today | Why it blocks #31 |
|---|---|---|
| `src/main/java/dev/laststand/DevCommand.java` (859 lines) | 14 dev subcommands + ~600 lines of `testMap()`, `firstMap()`, `subwayMap()`, `fill()`, `wall()` block literals; `map-presets` gate (`:70-73`), setup (`:169-184`), `arenaZValues()` tied to `spawns().get(0)` (`:100-107`) | All map geometry is Java code; every switch repaints the volume; `reset` calls `ArenaReset` (`:230-237`) |
| `src/main/java/dev/laststand/arena/ArenaReset.java` | `clearBlocks()` (`:17-37`): nested x/z/y loop over `arena.min-1..max+1` plus a ±6 z margin, sets stone/smooth stone/air/barriers and an emerald core; `sweepEntities()` (`:40-63`) | Assumes a flat floor at `core.y - 1` and a single cuboid; O(volume) writes per switch; cannot represent multi-floor, underground, or custom objectives |
| `src/main/java/dev/laststand/arena/Arena.java` (83 lines) | Conflates map definition (bounds, core, spawns, no-build, toughness) with runtime state (`PlacedBlocks`); `holdChunks()` (`:75-82`) adds a plugin ticket for **every chunk** in bounds; `removePlaced()` (`:69-72`) block-by-block air | One map only; `holdChunks` pins the whole bounding volume in memory; no world identity or baseline |
| `src/main/java/dev/laststand/arena/ArenaWorld.java` | `ensure()` picks `world: auto` (creates `laststand` void world) or a named world; `lockDown()` (`:61-90`) applies Paper 26.3 gamerules, refuses the main world; `create()` reuses existing `level.dat` terrain or applies `VoidGenerator` | No dedicated per-map worlds, no load/unload, no prebuilt-world import; world policy tied to global `config.yml` |
| `src/main/resources/config.yml` | Mixes global gameplay config with one map's `world`, `arena`, `core`, `no-build`, `spawns`, `blocks`, `player-spawn`, `map-presets: true` | No map registry; switching map = editing the global config and restarting |
| `maps/tower/config.yml` + `maps/tower/README.md` | Alternative whole-`config.yml` install for the Watchtower world as server `world` | Manual file replacement; `player-spawn: [5,-54,60]` is below the lookout walk level (`core` y = `-34`), reproducing B6 |
| `src/main/java/dev/laststand/LastStandPlugin.java` | Wires one `Arena`, `ArenaWorld.ensure`, `StateStore`, `ZombieSpawner`, `Game`, `BuildPieces`, `AdvancementLockout`, `DevCommand` | Single-map ownership baked into `onEnable`/`onDisable` |
| `src/main/java/dev/laststand/zombie/ZombieSpawner.java` | Uniform random pick from `arena.spawns()` (`:102-108`); `groundAt()` (`:231-256`) only ±2 Y tolerance; `relocate()` always uses `spawns().get(0)` (`:441`) | No groups, weights, radii, activation or wave restrictions; a wrong configured Y silently spawns underground (D-1) |
| `src/main/java/dev/laststand/game/Game.java` | `playerSpawn` Location cached once from `config.yml` (`:102`); `start()` calls `arena.removePlaced()`, sets world time/weather (`:205-225`, `:343-349`) | Cached `World`/`Location` prevents world switching; player spawn not derived from the map |
| `src/main/java/dev/laststand/arena/BuildListener.java`, `BuildPieces.java`, `core/BuildRules.java`, `core/Cuboid.java` | Single `Cuboid arena` + `List<Cuboid> noBuild` + material whitelist; `BuildPieces` uses `arena.rules().materials()` | Single cuboid cannot express disjoint/multi-floor geometry without an adapter |
| `src/main/java/dev/laststand/store/StateStore.java` | `state.yml` saves `world` name + inventory; `startFlush(Plugin, World, PlacedBlocks)` (`:172-173`) captures `World`; `clearLeftoverBlocks(World)` (`:151`) | `World` captured in flush task; saved entries for an unloaded map world cannot be restored (`apply` returns `false`, `:134-136`) |
| `src/main/java/dev/laststand/game/AdvancementLockout.java` | Per-world gamerule + writes `world/datapacks/laststand-lockout` and calls global `Bukkit.reloadData()` (`:56-82`) | `reloadData()` is server-global and unsafe during a live map switch |

### 1.2 Observed failure modes (from `docs/weapon-visuals-map-reset-test-plan.md`)

- **B1–B4 / paste-over remnants:** `clearBlocks()` clears only `arena` ±1 x and ±6 z with a fixed `floor = core.y - 1`; any preset block outside that envelope (or a preset whose floor differs from `core.y - 1`) survives the next switch. No baseline exists to compare against, so remnants are invisible to the code.
- **B5 / ghost state:** `PlacedBlocks` and `EntitySweeper` are invoked only by the preset commands, not by a general regeneration contract.
- **B6 / spawn Y:** hand-tuned `player-spawn` Y (`-54` vs core `-34` in instance `1fe89678d3323bf9e55fdca7eca6ddeb`) puts players under the map or inside blocks.
- **D-1 / underground zombies:** `ZombieSpawner.groundAt()` accepts ground within ±2 of configured Y and silently falls back to instant spawn when none is found; spawn Y is never derived from the loaded map.
- **B1 / watchdog risk:** `clearBlocks()` plus hundreds/thousands of `setType` calls run synchronously on the main thread with no budget; on a large volume this exceeds the watchdog.

### 1.3 Scale arithmetic (why the current shape cannot grow)

- `Arena.holdChunks()` tickets `(x>>4, z>>4)` for the entire bounds. Tower (`281×281`) ≈ 324 chunks; a `1000×1000` map ≈ 3,900 chunks pinned permanently, plus their entities and block entities — untenable on the 1 GB heap used by the local mctest server (`C:\Projects\GLOBAL_TEST_SERVER.md:63-67`).
- `ArenaReset.clearBlocks()` for `1000×1000×160` = 160,000,000 `getBlockAt`/`setType` calls; even at 5 M calls/s that is ~32 s of uninterrupted main-thread work.
- Battlegrounds-core's dense per-chunk `short[]` snapshot over full world Y (`:16M` cell cap) also does not scale to a `1000×1000` map: `3,900 chunks × 320 Y × 256 = 319M cells`. Section-sparse, chunk-indexed baseline storage is required (§6.3).

---

## 2. Architecture and component responsibilities

### 2.1 Ownership model

1. **Immutable prebuilt world** (`maps/<id>/pristine.zip`, unpacked once on import/verification) is the ultimate source of truth for map geometry and block entities. Only an admin command may replace it.
2. **Derived baseline** (`maps/<id>/baseline.bin`) is a compact, checksummed, section-sparse snapshot of that pristine world. It is the hot comparison target for regeneration and validation; it is never edited by gameplay.
3. **Active world** (`<worldContainer>/laststand_<id>/`) is the one dedicated world for map `<id>`. Gameplay writes only transient `PlacedBlocks` and round-leftover entities; `MapProtection` keeps the baseline structure immutable and records dirty chunks.
4. **Map registry** (`maps/<id>/map.yml`) holds all gameplay metadata for `<id>`. Adding a map = adding a directory with `map.yml` + `pristine.zip` + `baseline.bin` and running `/laststand map validate` + `/laststand map select`. No Java changes.

### 2.2 Package layout and responsibilities

```
dev.laststand.map                  new: map data, lifecycle, commands
  MapIds                            pure id normalization/validation [a-z0-9_-]{1,32}
  MapDefinition                     immutable parsed map.yml (bounds, objectives, spawns, build, world, regen)
  MapRegistry                       discovers maps/*/map.yml; active id; reload; fail-closed per-map load
  MapBounds                         List<Cuboid> + contains()/volume(); supports disjoint/multi-floor geometry
  SpawnGroup                        locations, radius, weight, surface rule, night/type/modifier gates
  SpawnSelector                     weighted, deterministic-testable group + location choice
  SpawnValidator                    surface/headroom derivation & validation (uses SpawnAnimation.ground)
  MapCommand                        /laststand map ... admin workflow (§5)
  MapMigration                      legacy config.yml -> maps/<id>/map.yml; one-shot, non-destructive
dev.laststand.map.baseline          new: pristine/baseline storage (adapted from battlegrounds-core)
  BaselineCodec                     pure binary codec: header, canonical palette, chunk index,
                                    section-sparse RLE cells, block-entity segments, CRC32C
  BaselineStore                     atomic staged/save/backup rotation, on-demand chunk read, LRU cache
  BaselineValidator                 fail-closed preflight (id, world identity, bounds, Y, palette parse)
  BlockEntityRegistry + handlers    semantic compare/apply (containers, loot, signs, skulls, pot, brushable)
dev.laststand.map.restore           new: incremental regeneration & lifecycle support
  MapRestorer                       single-job ticked state machine; dirty/full reconcile; verify; repair
  RestoreBudget / WorkBudget         ms-per-tick, blocks-per-tick, chunks-per-tick, chunks-in-flight
  TicketLedger                      refcounted plugin chunk-ticket leases
  ChunkTicketManager                bounded tickets for objectives/spawns/live entities/restore work
  DirtyLedger                       persisted set of dirty chunk keys + transitions
  IntegrityMarker                   CLEAN / DIRTY / RESTORING / FAILED per map
  MapProtection                     immutable-structure protection + dirty marking + restore freeze
  MapEvacuation / EntitySweeper     evacuate players; sweep round-leftover entities (never players/furniture)
  RestoreResult                     outcome + telemetry (cellsCompared/Skipped, blocksWritten, mainThreadNanos)
dev.laststand.arena                 retained & adapted
  Arena                             STABLE FACADE: bind(MapDefinition, World), existing public API intact
  BuildListener / BuildPieces       consume Arena facade; no map-specific knowledge
  ArenaWorld.lockDown               moved into MapWorldManager (or kept as static utility), never main world
  DELETE: ArenaReset, VoidGenerator, ArenaWorld.ensure; trim WorldPolicy to leftoversBelongTo() (StateStore still uses it)
dev.laststand.game / zombie / store  minimal adapter edits only (§2.4)
```

### 2.3 Data flow

```
                         admin: /laststand map import / capture / validate
                                              |
   [prebuilt world folder/zip] ---> maps/<id>/pristine.zip
                                         |  (one-time capture + CRC32C)
                                         v
                                  maps/<id>/baseline.bin  <------ immutable reference
                                         |
   /laststand map select <id>            |  compare (ChunkDiff, section-sparse)
          |                              v
          v                  <worldContainer>/laststand_<id>/  (active world)
   MapWorldManager  ---->    MapProtection (dirty ledger)  +  ChunkTicketManager (bounded)
          |                              |
          +---- bind(definition, world) --> Arena facade --> Game / ZombieSpawner /
                                                            ZombieGoal / BuildListener /
                                                            BuildPieces / StateStore
```

### 2.4 Gameplay adapter contract (smallest sufficient change)

Keep `dev.laststand.arena.Arena` as a **stable object owned by `LastStandPlugin`** with a `bind(MapDefinition definition, World world)` method called by `MapWorldManager` on activation. All existing accessors keep their signatures:

`world()`, `rules()`, `placed()`, `spawns()`, `core()`, `center(BlockPos)`, `block(BlockPos)`, `isPlaced(Block)`, `toughness(Material)`, `removePlaced()`, `pos(Block)`.

Changes required in consumers (complete list, from the 171-reference audit):
- `Arena` itself: removes `FileConfiguration` constructor and `holdChunks()`; loads from `MapDefinition`; `spawns()` returns the active `SpawnGroup` locations (adapted for legacy callers); `rules()` adapts `MapBounds` + spawn no-build pads into `BuildRules`; adds `playerSpawn()` (from `MapDefinition`, surface-derived at validation).
- `ZombieSpawner`: `spawn()` asks `SpawnSelector` for an active group (night, modifier, zombie type, weight), uses `SpawnValidator.surface()` for feet Y and headroom, then reuses existing `SpawnAnimation` emerge logic; `relocate()` picks a group via `SpawnSelector` instead of `spawns().get(0)`. `groundAt()` widens tolerance from ±2 to the group's `max-rise`/`max-drop` and **refuses to spawn underground** (re-rolls, then skips with a warning).
- `Game`: `playerSpawn` field removed; `enter()` calls `arena.playerSpawn()`; `start()`/`stop()` call `MapRestorer.reconcileIncremental()` instead of `arena.removePlaced()` alone (removes zombies, placed blocks, sweeps entities, reconciles dirty chunks); weather/time writes target `arena.world()`.
- `StateStore`: `startFlush(Plugin, Supplier<World>, PlacedBlocks)`; `clearLeftoverBlocks` called for the active world on activation; set of saved players checked on map switch (§6.7).
- `AdvancementLockout`: lockout datapack pre-installed into `pristine.zip` at import (so no `Bukkit.reloadData()` on switch); listener reads `arena.world()` instead of a captured `World`, or is re-bound by `MapWorldManager` on activation.
- `DevCommand`: legacy gameplay subcommands (`join/leave/ready/start/stop/skip/spawn/modifier/status/clear/help`) stay; all hardcoded map commands and `map-presets` are deleted; `/laststand reset` delegates to `MapRestorer`; `/laststand map ...` added.
- `BuildRules` (stage 2): `Cuboid arena` → `List<Cuboid> arena` with the same `check(BlockPos, String)` signature; `BuildListener` and `BuildPieces` need no logic change. Stage 1 uses a conservative bounding cuboid + union no-build list so the adapter can ship before multi-region support.

### 2.5 Thread and main-thread contract

All world/block/entity access stays on the main thread. Off-main-thread work is limited to: pure YAML/data parsing, baseline byte reads (`FileChannel`), `ChunkSnapshot` copies (`world.getChunkAtAsync`), and `ChunkDiff.scan` on a bounded daemon pool. Generation tokens discard stale async results; callbacks are dispatched via `Bukkit.getScheduler().runTask`. No NMS reflection in v1.

---

## 3. Map directory structure

```
plugins/LastStand/
  config.yml                       global-only: active-map, hub, match, shop, hud, weapons,
                                   zombies behaviour, resource-pack, advancements, restore defaults
  state.yml                        existing saved player inventories (world-scoped entries)
  maps/
    active.yml                     active: tower          (atomic temp+move)
    tower/
      map.yml                      complete map definition (§4)
      pristine.zip                 immutable prebuilt world archive (level.dat + region/ + datapacks/)
      baseline.bin                 section-sparse block + block-entity baseline (§6.3)
      baseline.bin.bak1..3         rotated backups of previous confirmed baselines
      baseline.bin.staged          candidate capture; promoted only by `capture confirm`
      integrity.state              CLEAN | DIRTY | RESTORING | FAILED
      dirty.chunks                 persisted set of chunk keys pending reconciliation
      status.json                  last verified timestamp, RestoreResult summary, baseline fingerprint
    subway/
      ...
    .trash/
      <id>-<timestamp>/            soft-deleted maps (`map delete` is recoverable)

<worldContainer>/                  server root (alongside world, world_nether, world_the_end)
  laststand_tower/                  dedicated active world for `tower` (extracted from pristine.zip)
  laststand_subway/                dedicated active world for `subway`
```

Rules:
- Map ids are `[a-z0-9_-]{1,32}` (`MapIds`); world name is `laststand_<id>` by default and must not equal the server's main world or any other map's world. `world.name` in `map.yml` may override it (e.g. migrating an existing `battlegrounds` world) but must be a safe folder name with a `level.dat`.
- `pristine.zip` is never opened for writing; the active world is the only mutable world folder. `capture confirm --update-pristine` replaces the archive atomically via temp + move, keeping a `.bak` copy.
- `map.yml` is edited by an admin; `/laststand map reload` re-parses and re-validates all maps (idle only).
- `size` in `map.yml` is metadata only (display/docs); bounds define actual geometry. No `small/medium/large` code paths exist.

---

## 4. Complete example `map.yml`

Full, valid example for the converted Tower map (`maps/tower/map.yml`):

```yaml
# plugins/LastStand/maps/tower/map.yml
# Every gameplay fact about this map lives here. No Java changes are needed to add another map.
schema: 1
id: tower
display-name: "Watchtower in the Woods"

size:                            # ordinary metadata; never enforced in code
  tier: large                    # small | medium | large | custom
  x: 281
  y: 115
  z: 281

world:
  name: laststand_tower          # dedicated world in the server world container
  pristine: pristine.zip         # immutable prebuilt world (ultimate source of truth)
  baseline: baseline.bin         # derived section-sparse verification baseline
  lock-gamerules: true           # MapWorldManager applies ArenaWorld.lockDown()
  difficulty: NORMAL
  time: 1000
  datapacks:
    - laststand-lockout          # installed into pristine at import; no runtime reloadData()
  tickets:
    core-radius: 2               # chunks kept loaded around objectives
    spawn-radius: 1              # chunks kept loaded around spawn-group locations
    max: 96                      # hard cap for concurrent plugin chunk tickets
    entity-padding: 1            # chunks kept around live zombies outside player view

bounds:                          # playable/build volume; a list supports multi-floor & disjoint maps
  - id: island
    min: [-140, -64, -140]
    max: [ 140,  50,  140]

objectives:
  core:
    at: [5, -34, 49]             # lookout room; zombies path to this block
    reach: 1.8                   # CORE_REACH (gameplay compatibility)
    marker: EMERALD_BLOCK        # visual only; lives in the pristine world
  custom: []                     # future: [{id, type: BEACON|CAPTURE, at, radius, ...}]

player-spawns:                   # validated on load: in bounds, standable, clear headroom
  - id: lookout_deck
    at: [5, -34, 60]
    yaw: 180
    surface: { mode: derive, headroom: 2, max-rise: 4, max-drop: 4 }
  - id: south_path
    at: [5, -53, 62]
    surface: { mode: derive, headroom: 2, max-rise: 4, max-drop: 4 }

spawn-groups:                    # weighted zombie spawn configuration
  - id: north_approach
    locations:
      - [5, -53, 9]
      - [7, -53, 11]
    radius: 6                    # horizontal spawn jitter AND auto no-build pad radius
    weight: 3                    # relative probability among currently active groups
    no-build: true               # create a no-build cuboid around each location
    surface:
      mode: derive               # derive | fixed; derive computes feet Y from the loaded world
      headroom: 3                # clear blocks above feet (4 recommended when BOSS is allowed)
      max-rise: 4
      max-drop: 4
      tolerance: 4               # fail validation if derived Y differs from `at[1]` by more
    from-night: 1                # activation window (inclusive)
    to-night: 15
    zombie-types: [WALKER, RUNNER, CLIMBER, BOMBER, BOSS]
    modifiers: [NONE, FOG, SWARM, CLIMBERS]   # future wave restrictions
  - id: south_approach
    locations: [[5, -60, 79]]
    radius: 6
    weight: 3
    no-build: true
    surface: { mode: derive, headroom: 3, max-rise: 4, max-drop: 4, tolerance: 4 }
    from-night: 1
    to-night: 15
    zombie-types: [WALKER, RUNNER, CLIMBER, BOMBER, BOSS]
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
  - id: west_approach
    locations: [[-35, -60, 49]]
    radius: 6
    weight: 2
    no-build: true
    surface: { mode: derive, headroom: 3, max-rise: 4, max-drop: 4, tolerance: 4 }
    from-night: 1
    to-night: 15
    zombie-types: [WALKER, RUNNER, CLIMBER, BOMBER]
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
  - id: east_approach
    locations: [[37, -60, 49]]
    radius: 6
    weight: 2
    no-build: true
    surface: { mode: derive, headroom: 3, max-rise: 4, max-drop: 4, tolerance: 4 }
    from-night: 1
    to-night: 15
    zombie-types: [WALKER, RUNNER, CLIMBER, BOMBER]
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
  - id: rooftop_ambush            # example of later-night / modifier-restricted group
    locations: [[5, -34, 44]]
    radius: 2
    weight: 1
    no-build: true
    surface: { mode: derive, headroom: 4, max-rise: 2, max-drop: 2 }
    from-night: 6
    to-night: 15
    zombie-types: [RUNNER, CLIMBER]
    modifiers: [SWARM]

no-build:                        # restricted zones, in addition to auto-derived spawn pads
  - id: tower_interior
    min: [0, -56, 44]
    max: [10, -26, 54]

build:
  materials:                     # whitelist + toughness (replaces global `blocks`)
    OAK_PLANKS: 10
    COBBLESTONE: 18
    STONE_BRICKS: 24
  max-height: 50                 # global Y cap (also clamped by bounds)
  zones:                         # optional sub-volumes; omitted = all bounds are buildable
    - id: island
      min: [-140, -64, -140]
      max: [ 140,  50,  140]

regeneration:
  integrity: true                # CLEAN/DIRTY/RESTORING/FAILED + dirty.chunks ledger
  budget:                        # clamped the same way as battlegrounds-core ArenaConfig
    ms-per-tick: 8               # 1..50
    blocks-per-tick: 512         # 16..100000 (writes only)
    chunks-per-tick: 4           # 1..64
    chunks-in-flight: 8          # 1..64 cap on async getChunkAtAsync
    worker-threads: 2            # 1..4 daemon ChunkDiff scanners
  verify:
    full-on-uncertain: true      # full compare when integrity != CLEAN or dirty.chunks missing
    repair-passes: 3
    allow-extra-chunks: true     # clear loaded chunks inside bounds absent from baseline
  block-entities:
    strict: false                # true = fail on any BE compare/apply discrepancy
```

**Other geometries with the same schema (no code changes):**
- *Small flat map:* one `bounds` cuboid, `size.tier: small`, `surface.mode: fixed` or `derive`, 1–2 spawn groups.
- *Underground subway:* `bounds` with `min.y`/`max.y` below surface, `surface.headroom` per group sized for tunnel ceilings, `no-build` for tracks/platforms.
- *Multi-floor / custom objectives:* 2+ entries in `bounds` (one per floor), spawn groups with Y on different floors, `objectives.custom` entries (adapter passes extra objectives through to future gameplay handlers; v1 still paths to `objectives.core`).

---

## 5. Map admin command specification

All commands require `laststand.admin` (default `op`) and work from the console (numeric coordinates; no player-only commands). `/laststand map` replaces `testmap`, `firstmap`, `subwaymap`, `setup`, `wall`, and the `map-presets` gate.

| Command | Preconditions | Behaviour | Output / failure |
|---|---|---|---|
| `/laststand map list` | none | Lists every registered map: `id`, `display-name`, `world`, `size.tier`, readiness (`READY`, `NEEDS_SNAPSHOT`, `INVALID`, `LOCKED`), integrity state, active marker | One line per map; bad `map.yml` listed as `INVALID` with reason, never crashes startup |
| `/laststand map info <id>` | map exists | Resolved bounds, objectives, player spawns, spawn groups, build zones, baseline fingerprint/size, dirty chunk count, last `RestoreResult` | Structured multi-line report |
| `/laststand map create <id> [from-world <name>] [tier small\|medium\|large\|custom]` | valid new id, no directory | Creates `maps/<id>/` + `map.yml` skeleton (bounds/spawns/groups inferred from the named world's populated chunk envelope when `from-world` is given); does **not** activate | `Created <id>; edit map.yml, then /laststand map import` |
| `/laststand map import <id> <source-folder\|source-zip>` | map exists, source has `level.dat`, no players in target world | Atomically installs `pristine.zip`, installs configured datapacks, stages a baseline capture candidate from the imported world, invalidates integrity | `Staged import for <id>; run /laststand map capture confirm <id>`. Refuses unsafe folder names or the server main world |
| `/laststand map validate <id> [--live]` | map exists | Offline checks (§5.1); `--live` also validates the active world against the baseline (read-only full compare). **Required before `select`** | `PASS` or numbered `FAIL` lines with exact coordinates/reason; blocks `select` on FAIL |
| `/laststand map capture stage <id> [--pristine] [force]` | map loaded (or `--pristine`); idle/LOCKED | Captures candidate to `baseline.bin.staged`; diffs against current baseline (`SnapshotDiff.compare`) and reports changed blocks + top block transitions + block-entity delta; expires after 5 min. Refuses when integrity != CLEAN or players are inside the region unless `force` | `Staged: <n> changed blocks, <k> BE changes; confirm or cancel` |
| `/laststand map capture confirm <id> [--update-pristine]` | staged candidate exists, no restore running | Promotes staged to `baseline.bin` with `.bak1..3` rotation and fsync + atomic move; optionally replaces `pristine.zip`; marks integrity CLEAN; clears dirty ledger | `Baseline confirmed for <id>` |
| `/laststand map capture cancel <id>` | staged candidate exists | Deletes `baseline.bin.staged` | `Cancelled staged capture for <id>` |
| `/laststand map select <id> [--force]` | validated, match idle, no pending saved-player entries for old world unless `--force` | Evacuates players to configured hub, stops match, releases tickets, unloads old world, loads/extracts new world, applies lockdown, reconciles dirty/full, binds `Arena` facade, prewarms spawn/core chunks | `Active map: <id>`; on any failure rolls back to previous map and prints reason |
| `/laststand map regenerate <id>` (alias `restore`) | map active and idle/LOCKED | Full reconcile of active world to baseline: dirty + full chunk comparison, block-entity repair, entity sweep, verification | Progress + `RestoreResult` (`blocksWritten`, `cellsCompared`, `cellsSkipped`, `mainThreadMillis`); on failure `LOCKED`, retry same command |
| `/laststand map verify <id>` | map active | Read-only full verification scan against baseline; lists mismatching chunks (no writes) | `Verified: <chunks> chunks, <mismatches> mismatches` |
| `/laststand map reload` | idle, no restore running | Re-parses `active.yml` and all `map.yml`; keeps old definitions on parse failure | `Reloaded N maps, M invalid` |
| `/laststand map delete <id>` | not active, no restore running | Moves `maps/<id>/` to `.trash/<id>-<timestamp>/` and unloads its world if loaded | `Moved <id> to trash`; recoverable |
| `/laststand map migrate-legacy` | legacy global `config.yml` keys present, idle | One-shot non-destructive migration (§8.3): writes `maps/<id>/map.yml`, imports current world as pristine, sets `active-map`, leaves original `config.yml` as `.legacy.bak` | `Migrated legacy config to maps/<id>` |

`import` writes the candidate directly to `baseline.bin.staged` from the imported world; `capture confirm` promotes whichever staged candidate is present. `--update-pristine` is used when confirming a recapture of the active world as the new immutable source of truth.

Existing subcommands retained: `join`, `leave`, `ready`, `start`, `stop`, `skip`, `spawn`, `modifier`, `status`, `clear`, `help`. `/laststand reset` keeps its name and now triggers `MapRestorer.reconcileIncremental()` (replacing `zombies.clear() + arena.removePlaced() + ArenaReset.sweepEntities()`).

### 5.1 Validation rules (`/laststand map validate`)

Fail closed on any of: invalid schema/id, missing `pristine.zip` or `baseline.bin`, baseline CRC mismatch or `BaselineValidator` failure, world name collides with main world or another map or unsafe folder name, bounds empty or Y outside `[world.getMinHeight(), world.getMaxHeight()-1]`, `objectives.core` outside bounds, no active player spawn, no active spawn group, group with `weight <= 0` or empty `locations` or invalid night range, surface derivation finds no standable spot (solid support + `headroom` clear passable blocks) or deviates from `at[1]` beyond `tolerance`, `player-spawns` inside solid/liquid or lacking `headroom`, unknown material in `build.materials`, malformed `no-build` cuboid, `block-entities.strict: true` with unhandled BE payload. Warnings (non-fatal): `size` metadata disagrees with bounds extent, spawn pad overlaps core, group has no active nights with current match settings.

Surface derivation uses the existing pure `SpawnAnimation.ground(startY, maxDrop, maxRise, headroom, solid, clear)` (`src/main/java/dev/laststand/core/SpawnAnimation.java:35-50`) against the pristine world (offline validation) or the active world (`--live`). This directly fixes B6 and D-1 by deriving Y from the loaded map rather than hand-tuning it.

---

## 6. Regeneration and world lifecycle design

### 6.1 Lifecycle state machine

```
                    /laststand map select <id>
UNLOADED ──load/extract──> LOADING ──validate/reconcile──> READY ──bind Arena──> ACTIVE
    ▲                         │                              │                    │
    │                         │ failure                      │ failure            │ reconcile failure
    └────── unload ───────────┴──────────────> LOCKED <──────┴────────────────────┘
                                                  │
                                    /laststand map regenerate <id>
                                                  └──────> RECONCILING ──verified──> READY
```

`MapWorldManager` owns the single active state; transitions are main-thread only. On boot, startup always runs integrity check: `CLEAN` + empty `dirty.chunks` → bind active map immediately; anything else → reconcile before opening the match (fail closed to `LOCKED`, never silently proceed with an unverified world, matching shenanigans-core's snapshot-only rule).

### 6.2 Incremental reconciliation algorithm

Inputs: active `World`, `baseline.bin`, `dirty.chunks`, `IntegrityMarker`, `RestoreBudget`, `BlockEntityRegistry`.

1. **Prepare:** require match idle (or `Game.stop()` called), `zombies.clear()`, `arena.removePlaced()` (recorded in dirty ledger before clearing), `EntitySweeper.sweep(bounds)` (never players; keeps PDC-tagged furniture), `MapProtection.setRestoreInProgress(true, bounds)` (HIGHEST-priority freeze, no bypass). Mark integrity `RESTORING`.
2. **Scope selection:**
   - *Incremental* (match end, `/laststand reset`): scope = `dirty.chunks` ∪ chunks of `PlacedBlocks` ∪ chunks touched by swept entities/explosions.
   - *Full* (`/laststand map regenerate`, integrity not CLEAN, dirty ledger missing/corrupt, `verify`): scope = all chunk keys in baseline index ∪ loaded chunks inside `bounds` missing from the index (to clear remnant chunks).
3. **Chunk work (pipeline, generation-tagged):**
   - Async `world.getChunkAtAsync(cx, cz)`, bounded by `chunks-in-flight` (≤ 8 default) and `TicketLedger` lease (`world.addPluginChunkTicket`).
   - Worker thread copies `chunk.getChunkSnapshot(false, false, false)` and runs `ChunkDiff.scan` against the baseline chunk slice: skip any 16×16×16 section where both baseline and live are all-air; for non-empty sections compare `BlockData` cell-by-cell; record mismatch offsets and `specialSections`.
   - Main thread applies **only mismatches** with `block.setBlockData(data, false)` (physics off), within `WorkBudget` (`ms-per-tick` time guard, `blocks-per-tick` write cap, `chunks-per-tick` dispatch cap). Every write re-marks its chunk dirty until verification completes.
   - Block entities: for chunks with baseline BE records, semantic compare via `BlockEntityRegistry.matches(live, expected)`; apply differing states and `state.update(true, false)`; count `blockEntityRestored` / `blockEntityIssues` (fail if `strict`).
4. **Verification:** write-free compare over the written scope (incremental) or all indexed chunks (full). On mismatch, bounded repair (≤ `repair-passes`), then a fresh verification generation. Any unreadable cell, exhausted chunk load retries, or remaining mismatch → `FAILED` → integrity `FAILED`, map `LOCKED`, tickets released, only `/laststand map regenerate` may retry.
5. **Finish:** release tickets, remove freeze, mark integrity `CLEAN`, clear `dirty.chunks`, write `status.json` with `RestoreResult`, reopen round.

**Why this is genuinely incremental:** on a clean round with 500 placed blocks in 30 chunks, a `1000×1000` map compares 30 chunks and writes ≤ 500 cells; zero full-volume clearing, zero per-chunk `setType` of untouched map structure. Full verify (read-only, section-sparse) is available on demand and mandatory whenever integrity is uncertain.

**Dirty-ledger trust boundary:** `MapProtection` records a dirty chunk key on **every** allowed block change (place, break, fluid, explosion, piston, growth) and on `Arena.removePlaced()`. `IntegrityMarker` flips to `DIRTY` on any exception or untracked mutation path, and `RESTORING` at reset start; a crash during `RESTORING` therefore forces full reconciliation on next boot. `shortcut: the dirty ledger assumes all world mutations go through Bukkit events tracked by MapProtection; external editors or plugin bypass require /laststand map regenerate or full-on-uncertain, which is enabled by default.`

### 6.3 Baseline format (`baseline.bin`, adapted from battlegrounds-core)

Single binary format, no second snapshot system:

```
magic "LSBASE1" | version (int) | mapId (UTF) | worldId (UTF)
minX,minY,minZ,maxX,maxY,maxZ (6 ints) | capturedAt (long) | captureEngine (UTF)
paletteCount (int) | sorted canonical BlockData strings (UTF)
chunkCount (int) | index[chunkCount]:
    cx (int), cz (int), sectionBitmap (long), bodyOffset (long), bodyLength (int),
    beOffset (long), beLength (int)
body[chunkCount]:
    for each set section bit s: runCount (varint), (paletteIndex varint, length varint)*  // ZXY order, 4096 cells
    block-entity segments: int segmentCount | (UTF handlerId, int length, bytes)*
file tail: CRC32C of everything before it
```

- **Section-sparse:** all-air 16×16×16 sections cost one bit in `sectionBitmap`, not 4,096 cells. A multi-floor/underground map stores only built sections; memory and file size scale with *built volume*.
- **On-demand chunk reads:** `BaselineStore` keeps a `FileChannel` and an LRU decode cache (default 64 chunks, ~2 MB), so heap use is independent of map dimensions. No whole-map `short[]` and no 16M-cell ceiling.
- **Caps:** palette ≤ 65,535 states; index bounds-checked; run lengths validated to sum to exactly 4,096 per section; allocation ceilings before decoding; CRC32C verified on load. Atomic staged save: temp + `FileChannel.force(true)` + `ATOMIC_MOVE` (fallback plain move) + `.bak1..3` rotation + directory fsync, mirroring `ArenaSnapshotStore` (`battlegrounds-core/.../snapshot/ArenaSnapshotStore.java:93-171`).
- **Block entities:** reuse `BlockEntityRegistry` + its 6 handlers (`Inventory`, `Lootable`, `Sign`, `Skull`, `DecoratedPot`, `Brushable`) from `battlegrounds-core` with segmented, forward-tolerant payloads; no NMS.
- **World identity:** `worldId` stores the world name **or** UUID string; `BaselineValidator` accepts a match on either, because re-extracting `pristine.zip` into a new active folder can change the world UUID. This adapts battlegrounds-core's exact-UUID check (`ArenaSnapshotValidator.java:38-45`) for dedicated-world recovery.

### 6.4 Budgets, concurrency, and ticket safety

`RestoreBudget`/`WorkBudget` (ported from `ChunkWork.java:42-96`): `ms-per-tick` 1–50, `blocks-per-tick` 16–100,000 (governs writes only), `chunks-per-tick` 1–64, `chunks-in-flight` 1–64, `worker-threads` 1–4 (daemon pool, core timeout allowed), clamped with warnings. Per-chunk `ChunkDiff.scan` skips empty sections (`ChunkDiff.java:29-46`, `PaperChunkComparer.java:5-41`). `TicketLedger` refcounts leases; `fail`/`finish`/`cancel` release **all** leases in `finally` and discard generation-stale callbacks so tickets never leak.

`ChunkTicketManager` replaces `Arena.holdChunks()` (§1.3): tickets only for `core-radius` around objectives, `spawn-radius` around spawn groups, `entity-padding` around live zombies, and active restore chunks; hard `tickets.max` cap; refcounted release on match stop / map switch / restore terminal states. Headless dry runs stay tickable because the objective and spawn chunks are always ticketed.

### 6.5 World loading, switching, and unloading

- **Load:** `MapWorldManager.load(id)` checks `Bukkit.getWorld(worldName)` first (another plugin such as Multiverse-Core may have loaded it). If absent, validate safe folder name, check `level.dat`; if the world folder is missing or unreadable, extract `pristine.zip` into a temp sibling directory, verify `level.dat`, then atomically rename into place. Load with `new WorldCreator(name).keepSpawnLoaded(TriState.FALSE)`, apply `ArenaWorld.lockDown()` (never the main world), prewarm spawn/core chunks via `getChunkAtAsync` with a bounded sliding ticket window (adapt `ArenaStore.prewarmNextMap` in shenanigans-core).
- **Select:** `/laststand map select <id>` → `Game.stop()` → `MapEvacuation.evacuate()` to configured hub (`config.yml: hub`, outside any map footprint; safe fallback via `ArenaEvacuation.safeDestination`) → `MapProtection.setRestoreInProgress(true)` → `ChunkTicketManager.releaseAll()` → `Bukkit.unloadWorld(old, false)` (if it returns `false`, abort switch and leave old map active) → load new world → reconcile → `arena.bind(definition, world)` → `StateStore.clearLeftoverBlocks(world)` → release freeze. Any failure rolls back by reloading the previous map.
- **Unload:** only inactive map worlds; never unload a world claimed by another plugin without checking `Bukkit.getWorld` and the `WorldUnloadEvent` outcome; save leftovers (`state.yml` flush) before unloading.
- **Recovery from folder corruption:** if `level.dat` is missing/bad or the world cannot be loaded, unload if loaded, move the bad folder to `.trash/laststand_<id>-<ts>/`, re-extract `pristine.zip`, reload, and run full reconcile. `pristine.zip` is never modified by this path.

### 6.6 Failure recovery matrix

| Failure | Detection | Recovery |
|---|---|---|
| Crash mid-restore (`integrity.state = RESTORING`) | Startup integrity check | Full reconcile from baseline before match opens; `LOCKED` on failure |
| Missing/corrupt `baseline.bin` (CRC or validator) | `BaselineStore.load` / validate | Refuse `select`; `/laststand map capture stage <id> force` + `confirm --update-pristine` from pristine world; `.bak1..3` rotation available |
| Missing/corrupt active world folder | `MapWorldManager.load` | Re-extract `pristine.zip`, full reconcile |
| Remnant chunks outside baseline | `allow-extra-chunks` full scope | Compare loaded in-bounds chunks absent from index against air and write air |
| Persistent mismatch after 3 repair passes | Verification generation | `FAILED` + `LOCKED`, all tickets released; `/laststand map regenerate <id>` retries; admin can recapture |
| Block-entity mismatch | `BlockEntityRegistry.matches` | Apply expected payload; if `strict` or unhandled → `FAILED` |
| Player joins/teleports into world during reset | `MapProtection` freeze (HIGHEST, no bypass) | Cancel entry; `MapEvacuation` redirects join to hub; rate-limited ejection message |
| `Bukkit.unloadWorld` refuses | Return value of unload | Abort switch, keep previous map active, report reason; no half-swapped state |
| Saved player inventory references unloaded map world | `StateStore.apply` returns `false` | Require `select` idle with no pending saved entries (or `--force` drops them with explicit warning) |
| Persistence write fails (dirty ledger/integrity) | Atomic move error | Fail closed to `DIRTY`/`FAILED`; never report CLEAN |

### 6.7 Global `config.yml` after migration

Remove `world`, `arena`, `core`, `no-build`, `spawns`, `player-spawn`, `blocks`, `map-presets`. Add:
```yaml
active-map: tower
hub:                             # evacuation destination, outside all map footprints
  world: world
  x: 0                           # validated on load; falls back to main world spawn
  y: 64
  z: 0
restore-defaults:                # fallback when a map omits regeneration.budget
  ms-per-tick: 8
  blocks-per-tick: 512
  chunks-per-tick: 4
  chunks-in-flight: 8
  worker-threads: 2
```
All existing match/shop/hud/weapons/zombies/resource-pack/advancements keys stay untouched.

---

## 7. Repository reuse assessment

### 7.1 `C:\Projects\battlegrounds-core` (Java 25, Paper `26.3.build.273-stable`)

| Component | Verdict | Notes |
|---|---|---|
| `arena/snapshot/ArenaSnapshotCodec.java` + `ArenaSnapshot.java` | **Adapt** | CRC32C, canonical palette, RLE, caps, `SnapshotDiff`; change dense per-chunk `short[]` over full Y → section-sparse RLE + chunk index (§6.3) for large-map scale |
| `arena/snapshot/ArenaSnapshotStore.java` | **Adapt** | Atomic fsync + `.bak1..3` rotation + `SoftReference` cache; replace whole-map cache with on-demand chunk LRU; staged capture workflow (`stage/confirm/cancel`, 60 s timeout) maps directly to §5 |
| `arena/snapshot/ArenaSnapshotValidator.java`, `SnapshotDiff.java` | **Adapt** | Fail-closed preflight + diff preview; relax exact-UUID check to name-or-UUID for extracted dedicated worlds; add surface/headroom validation (§5.1) |
| `arena/ArenaIntegrity.java` | **Reuse** | `CLEAN/DIRTY/RESTORING/FAILED` per-map marker, cheap cached `markDirty`, fail-safe on unreadable |
| `arena/restore/ChunkDiff.java`, `PaperChunkComparer.java`, `PaletteBlockData.java`, `WritePlanner.java`, `ChunkWork.java` | **Reuse** | Section-empty skip, worker-safe diff, budget/time guard, refcounted `TicketLedger`; drop NMS route and POI-based NMS heuristics for v1 (API writer only) |
| `arena/restore/ArenaRestoreEngine.java`, `RestoreHandle.java`, `RestoreResult.java` | **Adapt** | Generation-tagged async loads, bounded workers, convergence rounds, telemetry; replace region-in-shared-world assumptions and dense snapshot layout with baseline chunk index + dirty-ledger scope |
| `arena/restore/blockentity/BlockEntityRegistry.java` + 6 handlers | **Reuse** | Semantic compare/apply for containers/loot/signs/skulls/pots/brushable; uses Paper `TileStateInventoryHolder` and Adventure `GsonComponentSerializer`, both present in target Paper 26.3 |
| `arena/ArenaConfig.java`, `ArenaConfigLoader.java` | **Reuse** | Clamped tuning values (`msPerTick`, `blocksPerTick`, `chunksPerTick`, `chunksInFlight`, `workerThreads`, ...) |
| `arena/ArenaEvacuation.java`, `EntitySweeper.java` | **Adapt** | Safe hub/surface destination, vehicle release, allowlisted sweep; swap battlegrounds PDC namespace/permission for `laststand:` / `laststand.admin` |
| `arena/ArenaProtection.java` | **Adapt (concept)** | Do not port verbatim (676 lines, GUI/round-heavy, `BlockKey` util coupling); implement a compact Last Stand `MapProtection` that keeps baseline structure immutable, tracks `PlacedBlocks`, marks dirty chunks, and freezes entry/mutations during restore |
| `arena/ArenaMapRegistry.java`, `ArenaMap.java`, `ArenaRegion.java`, `ArenaStore.java` | **Skip** | Models a cuboid inside a shared named world with `world-id` identity; Last Stand needs per-map dedicated worlds + pristine archive + baseline + select/unload |
| `arena/SectionWriterLoader.java`, `SectionWriter.java`, `RestoreCanary.java` | **Skip (v1)** | Loader hardcodes a battlegrounds NMS class that is **absent** from the repo; API writer is sufficient until large dirty-section benchmarks justify NMS |
| `command/BgCommand.java`, GUI/round/config modules | **Skip** | Unrelated battlegrounds functionality; write a console-first `MapCommand` against the §5 spec |

### 7.2 `shenanigans-core` (temp clone, Java 25, Leaf/Paper 26.3 test lane)

| Component / doc | Verdict | Notes |
|---|---|---|
| `docs/.../2026-12-02-snapshot-only-battleground-regeneration-design.md` | **Adopt as policy** | "Snapshot is the only source of truth; arena is verified to match it or unavailable"; fail-closed startup reconcile; progress = verified unique work; `LOCKED` + `/bg restore` retry |
| `battleground/arena/restore/SectionStateReader.java`, `ArenaVerification.java`, `ArenaRestoreEngine.java` | **Adapt** | Pure Paper public API (`Chunk.getBlock(...).getBlockData().getAsString()`), no NMS, full write-free verification generation + bounded repair; add section-sparse baseline and dirty-ledger scope on top |
| `battleground/arena/ArenaRuntimeConfig.java` | **Reuse pattern** | Live-reloadable, volatile/swapped clamped config (30 ms / 256 blocks / 4 chunks defaults) |
| `battleground/arena/ArenaStore.java` prewarm (`prewarmNextMap`) | **Reuse pattern** | Sliding ticket window (≤ 8) for `getChunkAtAsync` prewarm, generation-guarded |
| `battleground/arena/restore/RestoreAnimator.java`, `ArenaEntryGuard.java`, `RoundController.java` | **Skip** | Cosmetic/round orchestration unrelated to Last Stand |
| `battleground/arena/WorldEditBridge.java` | **Skip** | WorldEdit is installed on the test server but no WorldEdit dependency is needed for §5 (console-first, numeric coordinates); optional later |

### 7.3 Explicitly not ported

Rounds, GUI, kits/loadouts, hub menus, `DiffRecorder`/`AsyncDiffWriter`/`DiffLog` dual-source-of-truth ledger (shenanigans-core itself abandoned it), NMS reflection, battlegrounds permissions/namespaces, WorldEdit selection flow. **One** restoration engine and **one** baseline format only.

---

## 8. Tower map and preset migration plan

### 8.1 Tower (`maps/tower`)

| Current | New (`maps/tower/map.yml` + dedicated world) |
|---|---|
| `world: world` with Watchtower PvP Arena installed as server `world` (`maps/tower/README.md`) | `world.name: laststand_tower`; import the Watchtower world (with the documented ground-floor entrances, spruce spiral staircase, organic clearing, lantern posts) into `maps/tower/pristine.zip` via `/laststand map import tower <source>`. Server `world` stays the hub |
| `arena: [-140,-64,-140]..[140,50,140]` | `bounds: [{ id: island, min: [-140,-64,-140], max: [140,50,140] }]` |
| `core: [5,-34,49]` | `objectives.core.at: [5,-34,49]`, `reach: 1.8`, `marker: EMERALD_BLOCK` |
| `no-build: [{min:[0,-56,44],max:[10,-26,54]}]` | `no-build` with `id: tower_interior` + auto-derived spawn pads |
| 4 spawns `[5,-53,9]`, `[5,-60,79]`, `[-35,-60,49]`, `[37,-60,49]`, `radius: 6` | 4 named `spawn-groups` with `radius: 6`, `weight: 2..3`, `surface.mode: derive`, `headroom: 3`, `max-rise/max-drop: 4`, `tolerance: 4`, `no-build: true`; Y verified against pristine world during `map validate` |
| `player-spawn: [5,-54,60]` (**below floor**, B6) | `player-spawns` with `lookout_deck` and `south_path`, `surface.mode: derive`, `headroom: 2`; exact feet Y computed from the pristine world |
| `blocks: {OAK_PLANKS:10, COBBLESTONE:18, STONE_BRICKS:24}` | `build.materials` identical; `build.max-height: 50` |
| `map-presets: false` | Key deleted; presets no longer exist |
| Watchtower README instructions | Update to describe the dedicated `laststand_tower` world, `pristine.zip`, `capture stage/confirm`, and `validate` |

Steps: (1) copy/zip the prepared Watchtower world as `pristine.zip`; (2) write `map.yml` (§4); (3) `/laststand map validate tower` → fix any surface/headroom FAILs; (4) `/laststand map capture stage tower` → `confirm` to produce `baseline.bin`; (5) `/laststand map select tower`; (6) run B6/B7 checks (player spawn on surface, zombies path from all 4 groups to core, no underground spawns).

### 8.2 Hardcoded presets (`testMap`, `firstMap`, `subwayMap`, `wall`, `fill`)

Issue #31 requires removing **all** hardcoded maps from `DevCommand`/`Arena`. Recommended cutover:
- **Retire `testmap` and `firstmap`** (dev-only sandboxes; no reason to carry their literals forward).
- **Port `subwaymap` only if wanted as a playable map:** run a one-off migration build (isolated branch/scratch server) that invokes the old `subwayMap()` once, saves the resulting world folder, imports it as `maps/subway/pristine.zip` with a `map.yml` using the `subway` geometry (trench/ceiling/tracks as immutable world blocks, spawn groups inside tunnels with `headroom` sized to ceiling height), then delete all preset code from `DevCommand` in the same commit that adds the imported map package.
- Delete `ArenaReset.java`, `VoidGenerator.java`, `ArenaWorld.ensure()`, `WorldPolicy`'s `worldName`/`decide`/`owned` (keep `leftoversBelongTo()` for `StateStore`), `map-presets` config key, and `setup`/`wall`/`fill` helpers. Update `WorldPolicyTest`. No map literal of any kind remains in `src/main/java`.

### 8.3 Legacy `config.yml` migration for existing installs

`/laststand map migrate-legacy` (or one-time boot migration guarded by an `active-map` absent + legacy `arena`/`core` keys present):
1. Read legacy `world`, `arena`, `core`, `no-build`, `spawns`, `player-spawn`, `blocks`, `world-settings.lock-gamerules`.
2. Create `maps/<id>/map.yml` with `id` derived from the configured world name (e.g. `world` → `legacy_world`), `world.name` kept as-is so the existing world is reused without copying, `spawn-groups` derived from `spawns` with `surface.mode: derive` (fixing bad Y), `player-spawns` derived from `player-spawn` with derive, `build.materials` from `blocks`.
3. Capture `baseline.bin` from the existing world once (admin runs `capture confirm --update-pristine`); until confirmed, `integrity.state` stays `DIRTY` and the map is `NEEDS_SNAPSHOT`.
4. Rename old `config.yml` to `config.yml.legacy.bak`, write the trimmed global config with `active-map: <id>`, and keep `state.yml` intact.

---

## 9. Staged, independently testable implementation plan

Each stage ends with a green `.\gradlew.bat clean build` + its own gate and an atomic conventional commit. No big-bang cutover: stages 1–4 are additive and leave current gameplay working; stage 5 removes the old architecture.

### Stage 1 — Pure map model, baseline codec, and unit tests (no runtime wiring)
- **Files:** `dev.laststand.map.{MapIds, MapDefinition, MapBounds, SpawnGroup, SpawnSelector, SpawnValidator}`, `dev.laststand.map.baseline.{BaselineCodec, BaselineValidator, BaselineChunk}`, `dev.laststand.map.restore.{WorkBudget, DirtyLedger, IntegrityMarker}`, pure tests.
- **Interfaces produced:** `MapDefinition.parse(YamlConfiguration)`, `SpawnSelector.choose(night, modifier, type, random)`, `SpawnValidator.surface(worldView, group, location)`, `BaselineCodec.encode/decode`, `WorkBudget`.
- **Gate:** JUnit tests for id/schema parsing, invalid `map.yml` rejection, group weighting/night/type/modifier gating, surface derivation from a fake world view, section-sparse codec round-trip + CRC corruption + oversize run rejection, budget clamping, dirty/integrity transitions. `clean build` green.

### Stage 2 — Baseline store, block entities, and diff/verify engine
- **Files:** `BaselineStore`, `BlockEntityRegistry` + 6 handlers (adapted), `ChunkDiff`/`CellComparer`/`PaperChunkComparer`/`PaletteBlockData` (adapted), `MapRestorer`, `RestoreBudget`, `TicketLedger`, `EntitySweeper`, `RestoreResult`, `MapProtection` (core), `MapEvacuation`.
- **Consumes:** Stage 1 codec/model; Paper API (`getChunkAtAsync`, `getChunkSnapshot`, `addPluginChunkTicket`, `setBlockData`).
- **Gate:** Integration test on mctest global server with a small scratch world: capture baseline → clear/placed blocks + spawn items → incremental reconcile restores only the dirty chunks (`RestoreResult.blocksWritten` ≈ placed count, `cellsSkipped` dominant) → full reconcile clears an injected remnant chunk → corrupted baseline is rejected → block entity (chest/sign) content restored. Verify `mspt` stays below budget on a 512×512 fixture.

### Stage 3 — World lifecycle manager and stable `Arena` facade
- **Files:** `MapWorldManager`, `ChunkTicketManager`, `MapRegistry`, `Arena` facade (`bind`), adapter edits in `Game`, `ZombieSpawner`, `ZombieGoal` (no change needed beyond `Arena` API), `BuildRules`/`BuildListener`/`BuildPieces` (multi-cuboid adapter), `StateStore`, `AdvancementLockout`, `LastStandPlugin`, `config.yml` trimmed + `active.yml`.
- **Consumes:** Stages 1–2. `Arena.holdChunks()` replaced by `ChunkTicketManager`; `ArenaWorld.lockDown` reused.
- **Gate:** Boot with two dedicated map worlds (`laststand_tower`, `laststand_subway`); `/laststand map list` and `select` switch maps cleanly with evacuation, unload, prewarm, and `Arena` rebinding; full match on each map (join, build, night spawns from weighted groups, core damage, dawn, stop); server restart resumes active map and integrity state; `Bukkit.unloadWorld` refusal aborts switch cleanly.

### Stage 4 — Admin command workflow, validation, and migration tool
- **Files:** `MapCommand`, `MapMigration`, `BaselineStore.stage/confirm/cancel`, `SnapshotDiff`-style capture report, command registration/tab completion in `plugin.yml` (or reuse `/laststand` tree), `maps/tower/map.yml` + `pristine.zip`.
- **Gate:** Every command in §5 exercised from console: `create`, `import`, `validate` (including deliberate bad spawn Y and out-of-height bounds FAILs), `capture stage` → diff preview → `confirm`/`cancel`, `select`, `regenerate`, `verify`, `reload`, `delete` (trash), `migrate-legacy`. `B6` (player spawn on surface) and `D-1` (no underground zombie spawns) verified on Tower.

### Stage 5 — Remove hardcoded maps and legacy config
- **Files:** Delete `ArenaReset.java`, `VoidGenerator.java`, `ArenaWorld.ensure()`, `WorldPolicy`, `DevCommand` preset methods + `map-presets` gate; update `README.md`, `IMPLEMENTATION_GUIDE.md`, `maps/tower/README.md`, `docs/weapon-visuals-map-reset-test-plan.md` (mark B1–B7 / D-1 resolved with evidence).
- **Gate:** `grep` proves zero hardcoded map literals in `src/main/java`; B1–B7 all PASS on the mctest server; no watchdog / mspt spikes during switches; zero leftover blocks or entities across 5 consecutive map switches.

### Stage 6 — Large-map hardening and failure-injection pass
- **Files:** Tuning defaults, `ChunkTicketManager` caps, tests/fixtures only (no new architecture).
- **Gate:** §10 performance and recovery matrix complete; any failures fixed in place before closing #31.

---

## 10. Testing strategy (incl. failure recovery and large-map performance)

### 10.1 Test environments
- **Unit:** JUnit 5 (`build.gradle.kts` existing), pure classes only (`dev.laststand.map`, `dev.laststand.map.baseline` codec, `dev.laststand.map.restore` budgets/ledgers), fake `CellComparer`/world view, no Bukkit runtime.
- **Integration/E2E:** mctest daemon global instance (Paper 26.3 / Leaf 26.3-27, Java 25, `-Xmx1024m`, Craftwire 0.11.2, WorldEdit + Multiverse-Core present), deploy via `mctest server deploy last-stand`, snapshot/reset via `mctest server snapshot|reset`. Use Craftwire bots/commands for E2E assertions, `spark`/`/mspt` for profiling. Record PASS/FAIL/BLOCKED with command output, log excerpt, coordinates, or screenshot per `docs/weapon-visuals-map-reset-test-plan.md`.

### 10.2 Unit test checklist
`MapIds` normalization/rejection; `MapDefinition` all valid/invalid cases from §5.1; `SpawnSelector` weights, night window, type/modifier gating; `SpawnValidator` with solid support, headroom blocked, out-of-tolerance Y; `BaselineCodec` section-sparse round-trip, palette canonicalization, CRC mismatch, truncated file, run overflow, >65,535 palette rejection; `BaselineValidator` bounds/Y/world-name-or-UUID; `ChunkDiff` (all-air skip, dirty section, exact mismatch offsets); `WorkBudget` time/write/chunk caps; `DirtyLedger`/`IntegrityMarker` transitions (CLEAN→DIRTY no-op on repeat, RESTORING after crash); `SnapshotDiff`-style report.

### 10.3 Integration and B1–B7 regression mapping
| Case | Assertion |
|---|---|
| B1–B4 (remnants) | Switch Tower ↔ Subway ↔ Tower 5×; compare sampled surface/underground coordinates and full verification (`/laststand map verify`) = 0 mismatches; no leftover rails/trench/stair blocks outside active baseline |
| B5 (ghost state) | Place/break blocks, drop items, fire projectiles, spawn zombies → `/laststand reset` → `placed=0`, `zombies=0`, dropped items/projectiles swept, no ghost placed blocks; next break attempt refused |
| B6 (player spawn) | Join on Tower and Subway → player feet on solid surface, ≥2 clear blocks above, inside bounds, not under map; `map validate` fails a deliberately bad `player-spawns[].at` Y |
| B7 (round flow) | `join` + `ready`/`start`, 30 zombies → all emerge from validated surface of active spawn groups, path to core, no stuck-in-block or underground spawns; dawn and shop-damage flow unchanged |
| Capture workflow | `capture stage` shows accurate diff → `cancel` leaves baseline unchanged; `stage` + `confirm` promotes atomically and `.bak1` holds prior baseline; `--update-pristine` reflected on next world recovery |
| Map select | Players evacuated to hub, old world unloaded (`Bukkit.getWorld(old) == null`), new world loaded with locked gamerules, tickets bounded to `tickets.max`, `Arena` facade rebound, match playable immediately |
| Multiverse coexistence | Multiverse-Core pre-loading `laststand_tower` does not cause duplicate-world error or UUID mismatch |

### 10.4 Failure-injection matrix (all must recover without manual file surgery)

| Injection | Expected |
|---|---|
| Delete `laststand_tower/level.dat` while stopped | Startup re-extracts `pristine.zip`, full reconcile, map READY |
| Corrupt `baseline.bin` (flip a byte) | CRC failure; `select` refused with clear message; `.bak1` recovery or recapture path works |
| Set `integrity.state = RESTORING` (simulated crash mid-reset) | Startup runs full reconcile before match opens |
| Set `integrity.state = DIRTY` with empty `dirty.chunks` | Full verification scan runs (fail-closed), then CLEAN |
| Inject extra non-baseline blocks in an in-bounds chunk absent from baseline index | `allow-extra-chunks` clears them during full reconcile |
| Block entity payload mismatch (chest/sign edited directly) | Semantic compare detects; apply restores; `strict: true` fails closed to LOCKED |
| Kill server during `/laststand map regenerate` | On restart, `RESTORING` → full reconcile; no leaked chunk tickets |
| Player attempts to enter world during restore | Entry cancelled, join redirected to hub, no block mutations |
| `/laststand map select` while another plugin refuses `unloadWorld` | Switch aborted, old map still active, tickets intact |
| Saved player inventory in `state.yml` references old world | `select` refuses unless `--force`; with `--force`, explicit warning and no item loss for online players |

### 10.5 Large-map performance benchmark

Fixtures: (a) `512×512`, multi-floor + underground tunnels, ~1,024 chunks; (b) `1000×1000`, ~3,900 chunks, sparse built geometry; both with 500 placed blocks, 50 zombies, 4 players, and populated chests/signs.

Measurements (Craftwire `profile`/`server_eval` + `/mspt` + `RestoreResult`):
1. **Capture time** from pristine world; file size vs built-section count (verify section sparsity; must not scale with bounding-box volume).
2. **Incremental reconcile:** dirty chunks = ≤ 40; assert `blocksWritten ≤ 500 + BE writes + small tolerance`, `cellsCompared` limited to dirty chunks, main-thread time < 1 s total, no single tick over `ms-per-tick` + fixed overhead, no watchdog.
3. **Full verify / full reconcile:** chunk-by-chunk budgeted; assert max tick ≤ `ms-per-tick` + fixed overhead and no watchdog; record wall time as the known upper bound for admin recovery (acceptable to take tens of seconds if responsive).
4. **Memory & tickets:** heap stable across 10 switches; active plugin tickets ≤ `tickets.max` (96 for Tower; bounded for 1000×1000); baseline LRU ≤ 64 chunks; no whole-world snapshot in heap.
5. **Map switch end-to-end:** unload → extract (only when missing) → load → prewarm → reconcile → playable; record p50/p95 wall time and mspt during switch with players online.

Pass criteria: mspt < 40 during gameplay and ≤ `ms-per-tick` + 8 ms during reconcile, zero watchdog crashes, zero leftover blocks/entities, zero ticket leaks, baseline memory independent of map bounding box.

---

## 11. Risks and deliberate limits

- **Dirty-ledger trust boundary:** tracked via `MapProtection` on all Bukkit mutation paths; untracked external edits require `/laststand map regenerate` or fail-closed `full-on-uncertain` (default on). Documented as a `shortcut:` comment in `MapProtection`.
- **No NMS section writer in v1:** API `Block.setBlockData` with section-empty skip is used throughout; if benchmarks show large dirty sections are too slow, add a section writer behind `WritePlanner`'s existing seam without changing the baseline format or command surface.
- **`AdvancementLockout.reloadData()`:** avoided during live switches by pre-installing the filter data pack into each `pristine.zip` at import; the per-world event listener still revokes vanilla advancements on the active world.
- **Multiverse-Core / WorldGuard coexistence:** `MapWorldManager` checks `Bukkit.getWorld` before create and checks `unloadWorld`'s return value; it never assumes sole ownership of a world name.
- **World UUID changes:** baseline validator accepts world name or UUID so re-extracted worlds remain valid; no persisted `world-id` hard-bind that would lock out recovery.
