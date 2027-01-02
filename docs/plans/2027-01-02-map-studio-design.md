# Map Studio — In-Game Map Creation & Configuration Design

**Status:** Draft for approval (brainstormed 2027-01-02)
**Project:** last-stand
**Summary:** Give admins/operators a first-class in-game way to **create, enter, spatially wire, validate, test and capture maps** without editing `map.yml` by hand: a session-based "Map Studio" with a selection wand, walk-to-record zombie routes, one safe write/backup/validate path, an explicit apply-and-test step, optional WorldEdit selection import, and in-game world snapshot/export. The YAML schema and strict loader stay the single source of truth; the studio is a set of alternative front-ends to them.

---

## 0. Decisions locked from the brainstorm (2027-01-02)

1. **Interaction core:** wand + walk-to-record, **plus** an optional WorldEdit bridge. Inventory-GUI editing is explicitly *not* in the first version.
2. **First slice goal:** create a brand-new map entirely in-game (files → world → bounds/core/spawns → validate → apply → playable).
3. **Terrain workflow:** admins build terrain in the live map world (creative and/or WorldEdit/FAWE), then the plugin **snapshots the world into `pristine.zip`** for resets and sharing.
4. **Deliverable now:** this design doc + a phased implementation plan (`2027-01-02-map-studio-implementation.md`); no code in this change.

---

## 1. Problem and evidence

The map **data model and validation are already strong**; the missing piece is the authoring workflow and map lifecycle.

What already exists and must be reused, not replaced:

- Schema v1 and strict loader: `src/main/java/dev/laststand/map/MapDefinition.java` (bounds, objectives, player-spawns, spawn-groups, `paths`, regions, no-build, base, build, environment, objects).
- Semantic checks: the private `validate(CommandDeps, MapDefinition)` in `command/commands/MapCommands.java` (bounds/spawn/group containment, world conflicts, live surface checks).
- Safe edit pipeline: `MapCommands.editMap(...)` — transform YAML text → temp file → `MapDefinition.load` → semantic validate → replace → reload.
- Pure YAML transforms: `map/MapEditor.java`; particle wireframe: `map/MapPreview.java`.
- Lifecycle: `map/MapLifecycle.java` (`activate` async world switch with evacuation + `active-map` persist/rollback, `reloadDefinitions`, `regenerateActive`); `arena/Arena.bind(MapDefinition, World)` is the only place the live definition is swapped.
- World layer: `map/MapWorldProvider.java`, paper/Multiverse providers, `MapWorldSupport` (surface resolution, ownership markers, pristine unzip/restore, public `worldFolderOnDisk(name)`).
- One-shot bootstrap: `setup/SetupService.java`; GUI pattern: `game/ShopMenu.java` (InventoryHolder + PDC action keys).
- Offline review tooling already exists: `tools/buildkit/render.py` (isometric/cutaway/plan renders with path/spawn/core overlays), and the 2027-01-02 research notes in `docs/research/` (WorldEdit/FAWE 26.3 compatibility, schematic/preview pipeline).

Concrete gaps today:

1. **No create/clone/delete/visit/snapshot/export/undo.** A new map means creating a folder and hand-writing the ~183-line warehouse `map.yml` from F3 coordinates. `MapCommands.group()` only has list/info/select/reload/validate/regenerate/edit.
2. **Paths have zero editing commands**, despite being the most coordinate-dense data (warehouse: 3 lanes × 12–17 waypoints, including the 100→101→102 stair climb). Open high-priority **#214** (zombies stall on the converging lanes) is the runtime symptom of tuning routes blind.
3. Existing `maps edit` covers only `set-core`, `add-spawn`, `remove-spawn`, `add-spawn-group`, `add-region` (centered cube), `remove-region`, `preview` — append-only and ~6 of ~20 sections.
4. `MapPreview.draw()` renders bounds/regions/core/player spawns/group points only — no paths, waypoints, ammo box, no-build cuboids, or validation problems.
5. Every edit is a **comment-destroying full rewrite with no backup/history/undo** (`MapEditor` full-rewrite policy).
6. **The edit→see→test loop is unclear:** `reloadDefinitions()` refreshes the registry but the live `Arena` keeps its bound definition until activate/regenerate/restart (`MapLifecycle.reloadDefinitions` at line ~247 does not call `Arena.bind`; `Arena.java:30`). `regenerateActive` also reuses the old bound definition. There is no explicit "apply my edits to the test world" step.
7. **No admin way into a map world** — no visit/teleport command; ops currently use vanilla/Multiverse teleport. (`lobbyOnly(true)` means *match phase LOBBY*, not physically in the lobby world — `CommandDispatcher.java:102` — so editing while standing in the map world is already legal.)
8. **No world capture:** only `unzip(...)` exists; nothing writes `pristine.zip` from a built world, and no map-package export/import.
9. Permissions are all-or-nothing `laststand.admin` (`plugin.yml` default `op`). Operators already pass; the ask is usability, with delegated builders as a later option.

A key physical-world caveat: **editing data does not move blocks.** Changing `bounds` or spawn coordinates changes rules/validation and future generation; it does not rebuild the starter floor under the new footprint. The studio therefore needs an explicit "re-stamp deterministic starter" action and a snapshot step to preserve what was built.

---

## 2. Goals and non-goals

### Goals

1. A valid new map (folder + `map.yml` + generated void world with the generic starter) created and entered **without opening a filesystem or typing coordinates**.
2. Spatial capture for the error-prone data: two-corner cuboid selection for bounds/regions/no-build; click-to-capture points for core/ammo/spawns/groups; **walk-to-record path waypoints**.
3. One shared write path that always: validates parse + semantics before touching the real file, keeps a timestamped backup, writes atomically, and reloads the registry. Add `undo`.
4. An explicit **apply** step that rebinds the lobby `Arena` to the edited definition so changes are testable without a restart or full world switch.
5. In-world feedback: live selection/route overlay, extended preview (paths, ammo, no-build, problems), and click-to-teleport problem lists.
6. **WorldEdit/FAWE selection import** as an optional soft-depend (cuboid selections), never a required runtime dependency.
7. **Build in-game → `snapshot` to `pristine.zip`** → `regenerate` restores it; plus map-package export/import and clone/delete lifecycle.
8. Keep `map.yml` schema **v1** (the studio writes existing keys only), keep pure geometry/validation logic in `core`/unit-tested classes, and keep all file IO off the main thread where it can be large.

### Non-goals (this effort)

- **Not a WorldEdit replacement:** no brushes, terraforming, schematic editing or block palette tools. Geometry editing belongs to creative mode + WorldEdit/FAWE or the deterministic `Blueprint`/`WarehouseGenerator`.
- **No inventory-GUI map editor** in v1 (the brainstorm explicitly chose wand + commands + WE bridge). A GUI for scalar/list fields remains a later option.
- **No authoring a non-active map world in parallel.** Visiting a map activates it (the existing, tested activation path). Read-only side-loading of a second arena world is rejected as too complex for v1.
- **No schema change, no database, no new required config keys.**
- **No new permission role in v1** — all studio commands inherit `laststand.admin` (op default). A scoped `laststand.mapbuilder` is sketched in §12.
- **No AI/MCP/HTTP authoring endpoint** in v1; the command/file surface and the offline renderer remain the integration points for external tooling.
- The studio does **not** fix runtime pathing bugs such as #214; it makes authoring correct route data and diagnosing bad geometry much easier.

---

## 3. Users, permissions and phases

- **v1 user:** server owner / op / admin builder. Every new node is a child of the `maps` group, which already carries `.permission(CommandPermission.ADMIN)` (`MapCommands.group()`), so permission inheritance covers the whole subtree. Spatial commands are `playerOnly`; lifecycle/file commands (`create`, `validate`, `export`, `import`, `snapshot`) remain console-runnable where sensible.
- **Match gate:** all mutating/authoring commands are lobby-phase only (reuse `.lobbyOnly(true)`). The studio's own tick task also auto-closes sessions if a match starts.
- **Later:** a `laststand.mapbuilder` node that can use the studio/visit commands but not match control, global config, `setup --reset`, or world deletion (§12).

---

## 4. End-to-end golden path

The intended first-slice experience for a new map `dockyard`:

```text
1. /laststand maps create dockyard                 # writes maps/dockyard/map.yml from the blank template
2. /laststand maps visit dockyard                  # activates+generates the void starter world, teleports admin
3. /laststand maps studio enter dockyard           # starts session, gives the tagged wand
   # (the studio root is a handler-less group; `enter` is the entry leaf)
4. [wand] left-click / right-click two blocks      # selection corners; action bar shows cuboid size
   /laststand maps studio bounds                   # writes bounds from the selection (span-validated)
5. stand at the core spot: /laststand maps studio core
   stand beside it:        /laststand maps studio ammo
   face the lanes:         /laststand maps studio spawn   (repeat for each player spawn)
   stand at the gate:      /laststand maps studio group gate 2 2
6. /laststand maps studio region gate tags=PATH,ENTRANCE     # wand selection -> region
7. /laststand maps validate dockyard               # structured problems; click a line to teleport
8. /laststand maps apply                           # reload + rebind Arena to the edited definition
9. /laststand debug zombie runner 6                # watch spawns/pathing (existing debug hook)
10. build the arena (creative / WorldEdit); optionally /laststand maps studio we  (import WE selection)
11. /laststand maps snapshot dockyard              # save world + async zip -> pristine.zip
12. /laststand maps regenerate                     # proves the snapshot restores; /maps export dockyard shares it
```

> **Implementation status (2027-01-02, Milestone 1 shipped):** steps 1–10 (minus snapshot/export)
> are implemented and verified — 681 unit tests green plus a real-Paper integration test running
> `maps create itlab blank` → `maps validate itlab` (evidence `test-results/map-studio-m1.md`).
> Review-driven spec corrections: entry is **`studio enter <id>`** (a handler on the parent group
> breaks child tab-completion, audit B1); tags are one positional comma token
> **`studio region <id> PATH,ENTRANCE`** (a `tags=` prefix is also accepted); `maps starter`
> parses only as **`starter --confirm [id]`** (required literal first, optional id after); the
> `studio problems` click command includes a leading `/` (confirm on 26.3 live); the timed preview
> intentionally omits merged no-build cuboids (they include full-height automatic spawn pads);
> material-bearing `MapDefinition.load` needs the live registry, so template *load* is proven by
> the integration test while unit tests use `WarehouseFixture` and structural YAML assertions.
> `studio pos1/pos2` take no coordinate args: they use the player's block position (wand clicks
> give precise corners), and sessions only open while standing in the active map's loaded world.

Route authoring (phase 2) inserts between steps 5 and 7:

```text
/laststand maps studio path record south     # walk the zombie lane; samples + particle trail
/laststand maps studio path stop             # simplify -> waypoints written + validated
/laststand maps studio path check south      # segment surface/headroom report
/laststand maps studio path preview south 30 # particle polyline + numbered waypoints
```

`/laststand maps leave` returns the admin to the lobby spawn at any time; `/laststand maps studio off` removes the wand and releases the edit lock.

---

## 5. Command surface

All under `/laststand maps`. Existing commands (`list info select reload validate regenerate edit …`) are unchanged. New nodes:

### 5.1 Map lifecycle (top-level)

| Command | Phase | Purpose |
|---|---|---|
| `create <id> [blank\|warehouse]` | P1 | Create `maps/<id>/map.yml` from a bundled template (default `blank`), then reload the registry. Files only — does not switch worlds. |
| `visit <id>` | P1 | Lobby-only player command. Activates `<id>` if needed (existing async path), then teleports the admin to a safe spawn/core vantage in its world. |
| `leave` | P1 | Teleport back to the lobby spawn (`LobbyService.teleport`). |
| `apply [id]` | P1 | Reload definitions **and rebind the live `Arena`** to the fresh definition in lobby phase — the explicit edit→test step (§7.4). |
| `starter --confirm [id]` | P1 | Re-stamp the deterministic generic/warehouse `Blueprint` into the loaded world (extends a floor after enlarging bounds, repairs the starter). Overwrites blocks at blueprint coordinates (not only prior starter blocks); required literal comes first because positional args cannot skip. |
| `undo [id]` | P1 | Restore the most recent pre-edit backup through the same validation gate, then reload. |
| `clone <source> <new-id>` | P3 | Copy a map definition with a new id and `world.name`; fresh generated world on first visit (does not copy worlds by default). |
| `delete <id> --confirm <id>` | P3 | Delete `maps/<id>/` (definition, history, source `world/`, `pristine.zip`). Refuses the active map and mismatched confirm; never touches server worlds outside the map folder. |
| `snapshot [id]` | P3 | Save the live world and async-zip its resolved folder to `maps/<id>/pristine.zip` (§7.6). |
| `export <id> [--with-world]` | P3 | Zip the map package to `plugins/LastStand/map-exports/<id>-<ts>.zip` (map.yml + history excluded + `pristine.zip`; `world/` only with flag). |
| `import <file>` | P3 | Import a map zip from `map-exports/` (or a path under it) after id/folder validation; refuses to overwrite an existing id. |

### 5.2 Studio subtree (`maps studio …`)

`studio [id]` enters/resumes the session for `id` (defaults to the active map); every child operates on the session's map, so the id is omitted. All are player-only and lobby-phase.

| Command | Phase | Action |
|---|---|---|
| `studio off` | P1 | End session, remove wand, release lock. |
| `studio wand` | P1 | Re-give the tagged wand. |
| `studio status` | P1 | Show map, selection corners/size, lock owner, recording state, problem count. |
| `studio pos1 [x y z]` / `pos2 [x y z]` | P1 | Set/show selection corners; no coords = your block position. |
| `studio bounds` | P1 | Write top-level `bounds` from the selection (span-validated). |
| `studio region <id> [tags=A,B]` | P1 | Append a region from the selection cuboid. |
| `studio no-build` | P1 | Append an explicit `no-build` cuboid from the selection. |
| `studio core` | P1 | Set the first/core objective to your block position (reuses `MapEditor.setCore`, list-form safe). |
| `studio ammo` | P1 | Set `objectives.ammo-box` to your position + snapped facing; **refuses list-form objectives** with a clear message (§7.5). |
| `studio spawn` | P1 | Add a player spawn at your position + yaw/pitch (reuses `MapEditor.addSpawn`). |
| `studio spawn-remove <index>` | P1 | Remove a player spawn (reuses `MapEditor.removeSpawn`). |
| `studio group <id> [weight] [radius]` | P1 | Add a zombie spawn group at your position (reuses `MapEditor.addSpawnGroup`; defaults weight 2, radius 2). |
| `studio we` | P1 | Import the player's current WorldEdit cuboid selection as the studio selection (only when WorldEdit is installed). |
| `studio problems` | P1 | Re-print the last validation problems with click-to-teleport components. |
| `studio tp <x> <y> <z>` | P1 | Teleport within the studio world (target of problem chat clicks). |
| `studio path record <path-id>` | P2 | Start walk-recording a route (creates the path on stop if new). |
| `studio path stop` | P2 | Stop, simplify, validate and write the path waypoints. |
| `studio path cancel` | P2 | Discard the in-progress recording without writing. |
| `studio path add <path-id>` | P2 | Create an empty path with a default `advance-radius`. |
| `studio path delete <path-id>` | P2 | Remove a path and unbind it from groups (or refuse while groups reference it — chosen: refuse and list groups). |
| `studio path add-wp <path-id> [index]` | P2 | Insert your position as a waypoint (append or at index). |
| `studio path del-wp <path-id> <index>` | P2 | Delete one waypoint. |
| `studio path check [path-id]` | P2 | Per-segment surface/headroom/distance report using `MapWorldSupport.surfaceY`. |
| `studio path preview [path-id] [seconds]` | P2 | Particle polyline + numbered waypoint markers (extends `MapPreview`). |

The legacy `maps edit … <id>` commands are **kept and tested**; the studio is a session-based superset that calls the same store/editor internals. Nothing is removed in this effort.

---

## 6. Studio interaction design

### 6.1 Session and lock

- `MapStudio` (application service, `map/author/`) owns `Map<UUID, AuthorSession>` and `Map<String, UUID> locks` (map id → owner).
- `studio <id>` refuses if another online player holds that map's lock; the lock releases on `off`, quit, or auto-close when the match phase leaves LOBBY. Write-through per action means a disconnect loses at most an in-progress path recording, never saved edits.
- Session state is in-memory only; `map.yml` + `history/` are the durable record.

### 6.2 Wand and selection

- Item: `Material.GOLDEN_AXE`, display name "Map Studio Wand", PDC key `laststand:studio_wand` (`WandItems`). A distinct item from the WorldEdit wooden axe avoids muscle-memory collisions; WE selections are imported explicitly with `studio we`.
- Left-click a block = corner 1; right-click a block = corner 2. `PlayerInteractEvent` is cancelled for wand clicks (prevents log stripping etc.); `BlockDamageEvent` is cancelled while the wand is in hand so a misclick never breaks a block.
- Corners normalize through the existing `Cuboid` record (it already min/max-normalizes, `core/Cuboid.java:4`).
- Action bar shows `pos1 / pos2 / W×H×D`; a lightweight `StudioOverlay` task draws the selection box and the recording trail.
- The wand is removed on `studio off`; a periodic safety pass removes tagged wands if a session is gone (quit/match start).

### 6.3 Walk-to-record paths (phase 2)

- One sampler task (2-tick period) iterates recording sessions and stores the player's **block** position when the block position changed and either: moved ≥ 2 blocks horizontally, changed Y, or crossed a heading threshold. This captures stairs/ramps without one point per tick.
- On `stop`, raw samples pass through a new pure `dev.laststand.core.WaypointSimplifier`:
  1. 3D Ramer–Douglas–Peucker with a small epsilon (≈1.0 block) so corners and vertical steps survive;
  2. max-spacing resampling (≈5–6 blocks) so long straight lanes keep enough targets for `advance-radius` and navigation;
  3. output is `List<BlockPos>` inside `bounds` (recording refuses/warns on out-of-bounds samples).
- The result is written via a new `MapEditor.upsertPath(...)` / path waypoint ops through the same validated store. `advance-radius` defaults to the schema default (2.0).
- `path check` walks consecutive waypoint pairs and reports: segment length, whether the surface resolver finds ground at each point, headroom, and large Y jumps (ramp/stair sanity). It is a data-quality aid, **not** a guarantee against runtime stalls (#214 has navigation/confluence causes).

### 6.4 Feedback and problems

- `MapValidator` returns structured `MapProblem(severity, path, at, message)` instead of strings. The command renders them; the studio stores the latest list for `problems` and draws ERROR markers.
- Problem chat lines include a click event running `maps studio tp <x> <y> <z>` (the session world is loaded while the studio is open).
- `MapPreview` gains: path polylines + waypoint markers, ammo box marker, no-build boxes, and problem markers, with per-category draw methods so the studio overlay and the timed preview share rendering.

### 6.5 WorldEdit bridge

- New `map/author/we/WorldEditBridge` with **all** WorldEdit types isolated in that class (soft-depend pattern like `MultiverseMapWorldProvider`). It reads the player's `LocalSession` selection and returns a normalized `Cuboid`; non-cuboid selections report "only cuboid selections are supported".
- Gate: WorldEdit plugin enabled **and** bridge class present; `plugin.yml` `softdepend` gains `WorldEdit`; `build.gradle.kts` adds the EngineHub repo and a `compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.4.6")` (not shaded; version verified Paper 26.3-compatible in the 2027-01-02 research). If dependency resolution proves problematic, the fallback is reflection-only selection reading with no Gradle dependency.
- FAWE exposes the same WorldEdit API, so the bridge works with either.

---

## 7. Architecture

### 7.1 New and changed types

```text
dev.laststand.core
  WaypointSimplifier            (NEW, pure: RDP + max-spacing; unit tested)

dev.laststand.map
  MapProblem                    (NEW record: severity/path/at/message)
  MapValidator                  (NEW: port of MapCommands.validate; returns List<MapProblem>)
  MapConfigStore                (NEW: read + validated atomic write + history/undo)
  MapTemplates                  (NEW: write bundled blank/warehouse template with id/world substitution)
  MapSnapshotter                (NEW: main-thread save + async zip -> pristine.zip; same package as MapWorldSupport)
  MapEditor                     (EXTEND: setBounds, addNoBuild, setAmmo, path upsert/waypoint ops)
  MapPreview                    (EXTEND: paths, ammo, no-build, problems)
  MapLifecycle                  (EXTEND: visit(...), applyDefinition())
  MapWorldSupport               (REUSE: worldFolderOnDisk / resolveFolder / unzip / markers)

dev.laststand.map.author
  MapStudio                     (NEW facade: sessions, locks, applyEdit, visit, problems, sampler/overlay tasks)
  AuthorSession                 (NEW mutable per-player state)
  WandItems                     (NEW PDC-tagged wand factory + identification)
  AuthorWandListener           (NEW interact/break cancellation + corner capture)
  StudioOverlay                 (NEW particle task for selection/recording)
  WaypointRecorder              (NEW sampling state machine; delegates simplification to core)
  we.WorldEditBridge            (NEW isolated soft-depend)

dev.laststand.command.commands
  MapStudioCommands             (NEW: studio subtree + lifecycle nodes create/visit/leave/apply/starter/undo/...)
  MapCommands                   (CHANGE: group gains new children; editMap/validate delegate to store/validator)

dev.laststand
  LastStandPlugin               (CHANGE: construct MapConfigStore/MapValidator/MapStudio after lifecycle;
                                 register AuthorWandListener; pass studio in CommandDeps; shutdown studio)
  command.CommandDeps           (CHANGE: add MapStudio studio component; keep the 8-arg test constructor)
  resources/map-templates/blank.yml   (NEW resource, outside the scanned maps/ folder)
  resources/plugin.yml          (CHANGE: softdepend += WorldEdit)
  build.gradle.kts              (CHANGE: EngineHub repo + worldedit-bukkit compileOnly)
```

`MapStudio` is the command-facing deep module: handlers stay thin and call one method per use case. `MapConfigStore` owns file safety; `MapValidator` owns checks; `MapLifecycle` owns worlds/activation/rebind; the author package owns only session/interaction state.

### 7.2 The write path (single pipeline)

Today's `MapCommands.editMap` is generalized into `MapStudio.applyEdit(id, transform, label)`:

```text
read maps/<id>/map.yml (UTF-8)
  -> transform via MapEditor (IllegalArgumentException -> friendly failure, nothing written)
  -> write temp file in the map folder
  -> MapDefinition.load(temp)                         (parse gate, same as today)
  -> MapValidator.validate(def) ERRORs only           (semantic gate; warnings do not block)
  -> backup current map.yml -> history/map-<ts>.yml   (only after the edited content is valid)
  -> atomic move temp -> map.yml (fallback direct write)
  -> MapLifecycle.reloadDefinitions()                 (registry + config + game.reloadConfig)
  -> return structured result (disk ok / reload warning)
```

This preserves the current guarantee that an invalid edit never replaces the real file, and adds the missing backup. Existing `maps edit` handlers are refactored onto this pipeline so there is exactly one writer.

### 7.3 Templates and `create`

- New resource `src/main/resources/map-templates/blank.yml` (**not** under `resources/maps/`, which `MapRegistry` installs/scans). It is a deliberately small, self-consistent arena (proposed content in the implementation plan): bounds `[-32,76,-32]..[32,108,32]`, core `[0,82,-20]`, ammo `[3,82,-19]`, three player spawns at `y=81, z=-14` facing south, one `gate` group at `[0,81,24]`, default build materials, `max-height: 104`.
- Coordinate consistency follows `MapStarter.floorY(def) = max(bounds.minY, lowestSpawnY - 1)`: with spawns at y 81 the generic floor is y 80, the 9×9 base platform occupies y 81–82 around the core, and the core sits at y 82 (the glowstone/top layer), matching the warehouse convention core = floor + 2.
- `MapTemplates.create(mapsDir, id, template)` substitutes `__ID__` / `__WORLD__` (`laststand_<id>`) / `__DISPLAY__`, writes `maps/<id>/map.yml`, and the caller reloads the registry. The template is validated by a unit test that loads the shipped resource through `MapDefinition.load` and asserts floor/spawn/core consistency.
- `warehouse` template copies the bundled `maps/warehouse/map.yml` resource and rewrites id/world/display (the structure stays `warehouse`, so the new map gets the same deterministic hall until redesigned).

### 7.4 Visit and apply

- `MapLifecycle.visit(player, id, callback)`:
  - phase must be LOBBY; resolve the definition;
  - if the target world is already the bound world, teleport immediately;
  - otherwise call the existing `activate(id, …)` (which stages, switches, evacuates and persists `active-map`), and in the completion callback teleport the requesting admin to `MapWorldSupport.resolvePlayerSpawns(def, world).get(0)` with a core+2 fallback. Activation evacuates *all* online players to the lobby first — safe in the lobby phase, but the command description warns that `visit` switches the active map persistently.
- `MapLifecycle.applyDefinition()` (new, lobby-only): run the existing `reloadDefinitions()`; fetch the fresh definition for the current active id; call the existing private `rebindRuntime(freshDef)` logic (extract/reuse it) so `Arena.bind`, chunk tickets, `StateStore.rebind` and lockout rebind all happen against the new YAML without unloading the world. This is the missing "apply edits to the running lobby arena" action. It must not run during a match (the existing phase guard already rejects reload).

### 7.5 Known schema edge cases

- **List-form objectives vs ammo box:** `MapDefinition.readObjectives` rejects `objectives.ammo-box.at` when `objectives` is a list. The studio `ammo` action detects list form and returns: "ammo box position is implicit for list-form objectives (defaults to core+3); use a legacy `objectives.core/ammo-box` map or move the core." The blank template uses the legacy form so the common flow works.
- **Folder/id equality (#130):** `create` always writes `maps/<id>/map.yml` with `id: <id>`; `clone` rewrites both; `import` validates before extraction.
- **World-name uniqueness:** `MapValidator` keeps the existing cross-map world-name conflict check; `create` derives `laststand_<id>` and rejects collisions via the normal reload warnings plus an explicit pre-check.

### 7.6 Snapshot format

- `MapSnapshotter.snapshot(def, world, callback)`:
  1. main thread: `world.save()`; resolve the live folder with the public `MapWorldSupport.worldFolderOnDisk(world.getName())` (accepts Paper dimension folders that contain `region/` even without `level.dat`); fail clearly if null;
  2. async (`Bukkit` async scheduler or an injected executor, never main thread — lesson #132): zip the folder contents under a single top-level `<worldName>/` directory (symmetric with `MapWorldSupport.unzip`'s single-top-folder unwrap), excluding `session.lock`, to `pristine.zip.tmp`; require at least one `.mca` region file or `level.dat`;
  3. back up any existing `pristine.zip` to `pristine.zip.bak`, atomically move the temp zip into place;
  4. main-thread callback with size/path and the reminder that `regenerate` now restores it.
- The ownership/generation markers inside the folder are included (restore already treats them correctly).
- Consistency caveat: a hot zip after `world.save()` is safe for a lobby-phase build server with no match; the command warns builders to stay idle during the zip. A future `--unload` consistent snapshot is possible but not required.

### 7.7 Comments and YAML style

Bukkit's `YamlConfiguration` drops comments on parse, so studio edits cannot preserve hand-written comments (same limitation as today's `maps edit`). Instead, `MapConfigStore` writes through a small **canonical comment injector**: after `saveToString()`, insert a fixed header and section comments before known top-level keys (`bounds:`, `objectives:`, `player-spawns:`, `spawn-groups:`, `paths:`, `regions:`, `no-build:`, `environment:`, `base:`, `build:`). Injection is line-based and fail-safe: if the expected key layout is not found, the YAML is still written without comments. A golden-file test pins the output so a Bukkit serialization change is caught. Backups mean the pre-edit file is always recoverable.

---

## 8. On-disk layout (new artifacts only)

```text
plugins/LastStand/
  maps/
    <id>/
      map.yml
      history/
        map-<epochMillis>.yml          # pre-edit backups, newest 20 retained
        undo-snapshot-<epoch>.yml     # safety copies before undo (separate prefix)
      pristine.zip                    # created by /maps snapshot (phase 3)
      world/                          # optional prebuilt source (existing)
  map-exports/
    <id>-<epochMillis>.zip            # /maps export (phase 3)
```

No `config.yml` keys are required in v1 (history limit and sampler constants are code constants). If a setting proves necessary it follows the existing config-defaults + README/CHANGELOG convention.

---

## 9. Safety and concurrency

- **Validation before write** for every studio/edit/undo/import operation; invalid content never replaces `map.yml`.
- **Backups + undo** for every mutation; history pruning is best-effort and never blocks a write.
- **Atomic file move** with direct-write fallback; temp files are always deleted.
- **Lobby phase gate** on every mutating command and on `visit`/`apply`/`snapshot`; studio auto-closes when a match starts.
- **Per-map edit lock** prevents two admins overwriting each other; lock release on quit.
- **Activation side effects are explicit:** `visit` switches and persists `active-map` and evacuates players (existing behavior); the command says so. Experimentation is safe via `clone`.
- **Destructive commands are guarded:** `delete` refuses the active map and requires the id typed twice (`--confirm <id>`); `starter` requires `--confirm`; snapshot/export never delete the source world.
- **No main-thread zip/copy of worlds** (#132); only small YAML writes and particle/block operations run on the main thread.
- **Wand cannot alter blocks:** interact + block-damage cancellation while the tagged item is held; the item is harmless outside a session.

---

## 10. Testing and verification

### Automated

- **Pure unit tests (JUnit 6, `src/test/java/dev/laststand/`):**
  - `core/WaypointSimplifierTest` — straight line collapses, corners and vertical ramps retained, max-spacing subdivision, empty/single-point handling, epsilon behavior.
  - `map/MapTemplatesTest` — blank + warehouse templates load through `MapDefinition.load`; id/world substitution; floor/spawn/core consistency; no folder/id mismatch.
  - `map/MapConfigStoreTest` (`@TempDir`) — invalid transform/definition leaves the file untouched; valid write creates a backup; `undo` restores; history pruning; atomic temp cleanup.
  - `map/MapValidatorTest` — containment, duplicate ids, world conflicts, material/group checks with a null world (surface checks become warnings), warning vs error classification.
  - `map/MapEditorTest` extensions — `setBounds`, `addNoBuild`, `setAmmo` (legacy + list-form refusal), path upsert/waypoint ops; every result reloads.
  - `map/AuthorSessionTest` / selection — lock acquire/release/steal rules and corner→`Cuboid` normalization (no Bukkit player in the state object; store UUID + positions).
  - `MapYamlCommentsTest` — injector is idempotent-ish, output still loads, unknown keys survive.
  - Command tree tests: new nodes appear in help/tab completion and inherit admin permission; optional-arg parsing (extend `CommandTreeTest`/`TabCompleteTest`).
- **Build gate:** `.\gradlew.bat build` (compile + unit tests). `.\gradlew.bat compileIntegrationTestJava` stays green; the Paper integration harness remains explicit-only.

### Live verification (`runServer`, evidence to `test-results/` per `AGENTS.md`)

Scripted pass on the local Paper 26.3 server with PacketEvents + BetterModel in `run/plugins/`:

1. Fresh `setup` still works (no regression); `maps create dockyard` → file exists and `maps validate dockyard` passes.
2. `maps visit dockyard` → world generates, admin lands safely on/near the starter; `maps studio enter dockyard` gives the wand; corner selection + `bounds` round-trips into YAML and particles match.
3. Core/ammo/spawn/group/region/no-build captures write correct YAML; invalid actions (out-of-bounds corner, duplicate region) are refused with the file unchanged.
4. `maps apply` rebinds; `debug zombie` spawns at the new group and moves to the core (free pathfinding).
5. Phase 2: recorded path produces sane waypoints; `path check` and preview match the walked route; bound zombies follow it.
6. Build a small structure; `snapshot` produces a loadable `pristine.zip`; `regenerate` restores the built structure; restart keeps it.
7. `export` → delete → `import` round-trip; `undo` restores a prior version; `leave` returns to lobby.
8. Run a match start to prove studio state/wand is cleaned up and no wand item leaks into a kit.

---

## 11. Documentation and release

Per `CONTRIBUTING.md`/`AGENTS.md`:

- `README.md`: extend the `/laststand maps` command table and the "Map files" section with the studio workflow, templates, `history/`, snapshot/export, and the WE optional integration; document the data-vs-blocks caveat and the visit/active-map behavior.
- `CHANGELOG.md`: add entries under the existing `[Unreleased] → Added` (studio, create/visit/apply/undo, recorder, snapshot/export, WE bridge) and any changed behavior (validator warning/PASS reporting, `maps validate` output).
- No `config.yml` key changes in v1, so the config table is untouched.
- Each implementation task ends with a conventional commit (`feat:`, `test:`, `refactor:`, `docs:`); no push without approval.

---

## 12. Risks and open questions

1. **`applyDefinition` rebind correctness.** Reusing `rebindRuntime` touches `StateStore.rebind` and chunk tickets; must be lobby-only and verified live (placed-block tracking after apply). If rebind proves risky, the fallback is: `apply` performs a soft regeneration of the *same* world after reloading the definition (a new lifecycle path), but that is heavier.
2. **`visit` activation weight.** It unloads the current arena world and evacuates players. Acceptable in lobby phase; document loudly; provide `clone` for safe experimentation. A future read-only "authoring world" provider is possible but explicitly out of scope.
3. **Recorder tuning.** Sample spacing, RDP epsilon and max segment length are guesses until walked live on stairs/ramps; keep them constants in `WaypointRecorder`/`WaypointSimplifier` and tune from `test-results` evidence. Over-simplifying the warehouse-style stair climb would reintroduce path stalls.
4. **Snapshot folder layout.** Paper 26.3 stores API worlds under the primary level's `dimensions/minecraft/<name>`; `worldFolderOnDisk` already resolves and accepts that folder. The zip layout must stay symmetric with `unzip`'s single-top-folder unwrap; verify with a real `regenerate` round-trip before calling snapshot done.
5. **WorldEdit dependency.** Adding the EngineHub repo + `compileOnly` WE artifact must resolve in CI and locally; the bridge class must never load without WE. Fallback is reflection. WE remains optional and is never shaded.
6. **Comments loss.** Accepted (same as today's edit commands); canonical comments + backups mitigate. A comment-preserving YAML library is not worth a dependency in v1.
7. **Delegated builder role (later).** Would add `laststand.mapbuilder` (default false/op-only grant) allowed on `maps studio/visit/leave/apply/create/undo` but not `select/regenerate/delete/snapshot?/setup`; the `maps` group-level ADMIN permission means this needs per-node permission overrides rather than inheriting the group — a small command-framework change. Studio mode would also need a build-permission/creative policy in map worlds (today ops rely on creative + bypass).
8. **GUI editor (later).** Only if real usage shows scalar fields (group night windows/modifiers/materials/environment) are the bottleneck after the wand/recorder ships; it should edit through the same `MapStudio.applyEdit` pipeline.
9. **Offline/AI pipeline (later).** Export the live world or `Blueprint` as `.schem`/`.litematic` for the installed `C:\Tools\mc-build-kit` preview/verify tools, or feed `tools/buildkit/render.py`; the studio's command/file surface is the stable API for external agents.

---

## 13. Delivery

Work is broken into ordered, test-first tasks in
[`2027-01-02-map-studio-implementation.md`](./2027-01-02-map-studio-implementation.md):

- **Milestone 1 — create a map without opening a file** (store/validator/templates → create/visit/apply → wand selection + geometry/point captures → WE import → problems/preview → starter).
- **Milestone 2 — routes and spawn tuning** (recorder + simplifier + path CRUD/check/preview + full group/objective editing).
- **Milestone 3 — capture and share** (snapshot, export/import, clone/delete, history polish).
- **Milestone 4 — optional** (builder permission, scalar GUI, offline schematic export).
