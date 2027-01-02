# Map Studio Implementation Plan

> **For agent:** Execute task-by-task in order. Every task ends with a green relevant test run and an atomic conventional commit. Do not push without explicit approval. Keep changes scoped; do not delete or rewrite unrelated work.

**Goal:** Let an op/admin create, enter, spatially wire, validate, apply-test and capture a map entirely in-game — wand selection + walk-to-record routes + optional WorldEdit import + world snapshot — without hand-editing `map.yml`.

**Design doc:** [`2027-01-02-map-studio-design.md`](./2027-01-02-map-studio-design.md) (read it first; it owns UX and architecture decisions).

**Architecture:** pure geometry/selection logic in `dev.laststand.core`; schema/file/validation/world logic in `dev.laststand.map`; session/interaction state in `dev.laststand.map.author`; commands in `dev.laststand.command.commands`; wiring in `LastStandPlugin` + `CommandDeps`. The schema stays **v1**; the studio only writes existing keys.

**Tech stack:** Java 25 toolchain, Paper API `26.3.build.277-stable`, Gradle wrapper 9.9.4, JUnit Jupiter 6.1.3, Mockito. Windows shell: use `.\gradlew.bat`.

**Branch/worktree:** branch `feature/map-studio`. If a worktree is used, follow the global convention `C:\Projects\.worktrees\map-studio` (the older in-repo `.worktrees/` path is not the current convention).

**Commands (from repo root `C:\Projects\last-stand`):**

- One test class: `.\gradlew.bat test --tests "dev.laststand.map.MapConfigStoreTest" --console=plain`
- Full gate: `.\gradlew.bat build --console=plain`
- IT compile: `.\gradlew.bat compileIntegrationTestJava --console=plain`
- Live server: `.\gradlew.bat runServer` (PacketEvents full shaded jar + compatible BetterModel must already be in `run/plugins/`).

**Conventions:** UTF-8 sources; never edit `build/` or `run/`; new user-facing commands/keys require README + CHANGELOG updates in the final docs task; live gameplay changes need evidence under `test-results/`.

---

## Execution status & review addendum (updated 2027-01-02)

**Milestone 1 is implemented and green** (681 unit tests + real-Paper `studioCreateAndValidateCommandsWorkOnRealServer` IT; evidence `test-results/map-studio-m1.md`). Commits, in order: `e935149` MapValidator · `04f054e` MapConfigStore · `c52d947` MapStudio/DI + edit-pipeline unification · `9e03e72` templates + `maps create` · `b4867b3` visit/leave · `cd8a529` apply/chunk-ticket + visit-teleport hardening · `5b22f29` apply/undo commands · `35a67f2` session/wand/overlay · `3b309f3` bounds/region/no-build + tags type · `57bdbb3` core/ammo/spawn/group · `1d95097` reflection WE bridge · `ea89038` problems/tp/preview · `1d58183` starter · `63bd43b` IT. Task 13 (docs/evidence) lands with this addendum.

**Deviations from the tasks below (supersede their text):**

- `studio` is a **handler-less group**; entry is `studio enter [id]`. A node with both handler and children takes the argument-completion branch and loses subcommand tab completion (audit B1).
- Command arguments are **strictly positional; optional args cannot be skipped**. `maps starter` is `starter --confirm [id]` (literal arg 0 required, id arg 1 optional); `maps delete` (M3) is three required ordered args `<id> --confirm <id>`; the region tag is ONE token parsed by `ArgumentTypes.tags()` (`PATH,ENTRANCE`, optional `tags=` prefix) — never `--tags a b`.
- Gates are **not inherited** from parent nodes: every studio/leaf command declares its own `.playerOnly(true)` / `.lobbyOnly(true)` as intended (permission IS inherited).
- WorldEdit is **reflection-only** (`map/author/we/WorldEditBridge`); no EngineHub dependency was added.
- Unit tests cannot fully `MapDefinition.load` material-bearing YAML (`Material.isSolid` needs the live `RegistryAccess`); use `WarehouseFixture`/structural YAML in unit tests and the integration test for real loads.
- Preview intentionally omits merged `noBuild()` cuboids (they include full-height auto spawn pads).
- `CommandDeps` now has a 10th component `MapStudio studio`; the 8-arg test constructor still exists (passes nulls).

**Milestone 2/3 corrections from the independent audit:**

- **M2 is DONE** (commit `8eb0ad3`): `WaypointSimplifier`, `WaypointRecorder`, MapStudio 2-tick sampler, `MapEditor` path transforms, `MapPreview` route polylines, and the handler-less `studio path` subtree (`record/stop/cancel/add/delete/add-wp/del-wp/check/preview`). Verified by 701 tests at that commit + real-Paper IT.
- **M3 is DONE:** `maps snapshot [id]` (`e2db5be`, `0.2 MB, 28 entries`), `maps clone` and guarded `maps delete` with marker-owned world-folder cleanup (`b17a561`), and `maps export <id> [--with-world]` / `maps import <file>` (`c831b10`, pure-NIO `MapPackageArchive` with zip-slip/staging/folder==id checks) are implemented. Real-Paper ITs cover `create → validate → snapshot → clone → delete` and a two-boot `export → delete → import → validate PASS` round trip. **All planned code tasks are complete** (716 unit tests, full `build` green); only the live-client checklist in `test-results/map-studio-m1.md` remains (live MC MCP backends returned ECONNREFUSED).
- **M3 snapshot zip layout (implemented):** archive the resolved world folder's contents under a single top-level `<worldName>/` directory (symmetric with `MapWorldSupport.unzip`'s one-top-folder unwrap and `PristineRestore`'s stage-root `level.dat|region/` usability check). Exclude `session.lock`; include `laststand-map.id`/`laststand-map.generator`; require at least `level.dat` or one `region/*.mca`; do all IO off-thread (#132). Source folder = `MapWorldSupport.worldFolderOnDisk(name)` (accepts Paper dimension folders with `region/` but no `level.dat`).
- **M3 delete:** deleting `maps/<id>/` alone leaves the live Paper dimension folder `dimensions/minecraft/<id>`; id reuse then resurrects old terrain. After switching away/unloading, also delete the resolved, marker-owned folder (`MapWorldSupport.worldFolderOnDisk` + `MapWorldSupport.hasMarker` + `MapWorldSupport.deleteFolder`) behind the typed confirmation, or explicitly document the orphan/resurrection caveat.
- **M3 export/import package:** a map package is multi-root (`map.yml` + `pristine.zip` and/or `world/`), so do NOT reuse the world-zip single-folder unwrap. Use a dedicated layout `<id>/map.yml`, `<id>/pristine.zip`, optional `<id>/world/...` and a dedicated reader with zip-slip checks.
- **M2 paths:** every path leaf carries its own gates; path delete must refuse while groups bind the id; reuse `MapPreview.line(...)` for polylines; the recorder's simplifier is pure `core/WaypointSimplifier` (3D RDP + max spacing, preserve Y ramps). One `undo` reverts only the newest backup; `undo-snapshot-*` files are not pruned yet.
- Verify the `studio problems` click `run_command` leading `/` on Paper 26.3 during the next live-client round (not covered by the console IT).

---

## Shared facts the tasks rely on (verified 2027-01-02)

- Command tree: `command/CommandManager.java` builds the full tree (maps group at line ~34) and a setup-only tree. Nodes use `CommandNode.builder(name).description(...).permission(...).playerOnly(true).lobbyOnly(true).arg(name, type, required).handler(ctx -> ...).build()`. Optional args: `.arg("x", ArgumentTypes.integer(...), false)` and `ctx.args().has("x")`.
- `CommandDeps` is a record with 9 components ending in `SetupService setup`, plus an 8-arg convenience constructor used by tests (`new CommandDeps(null ×8)`). **Add `MapStudio studio` as the 10th component after `setup`**; update the convenience constructor to pass `null, null`; the single production call is `LastStandPlugin.java:290`.
- Wiring order in `LastStandPlugin.startRuntime()`: listeners register ~lines 186–251; `lifecycle` is constructed at line 280; `registerCommands(true)` at 283/289. Construct `MapValidator`, `MapConfigStore`, `MapStudio` **after** `lifecycle` (line 280), register `new AuthorWandListener(studio)` there, assign the `studio` field, then let `registerCommands(true)` pick it up. Add `studio.shutdown()` to `onDisable()` via the existing `runDisableStage(...)` pattern.
- Write gate reference implementation: `MapCommands.editMap(...)` (~lines 282–314): reads UTF-8, transforms, writes a temp file in the map folder, `MapDefinition.load(temp)`, runs `validate(d, def)`, writes the real file, then `lifecycle.reloadDefinitions()`.
- Validation reference: `MapCommands.validate(CommandDeps, MapDefinition)` (~lines 352–401). It uses `d.plugin()`, `d.maps()`, `MapWorldSupport.surfaceY(...)`, and the `"warning:"` prefix convention.
- `MapDefinition.load(File)` is the parse gate and works in plain JUnit tests (existing `MapDefinition*Test` classes load YAML).
- `MapRegistry` scans `plugins/LastStand/maps/<dir>/map.yml`, enforces folder==id (#130), unique world names, and skips invalid maps with warnings. After writing a new map, call `lifecycle.reloadDefinitions()` so the registry picks it up.
- Activation: `MapLifecycle.activate(id, callback)` is async, lobby-gated, evacuates players, persists `active-map` (lines ~197–206) with rollback, and reports success via callback. `reloadDefinitions()` (~247) reloads registry + config + `game.reloadConfig()` but does **not** rebind `Arena`. Private `rebindRuntime(MapDefinition)` (~495) does `worlds.ensureWorld` → `arena.bind` → `holdChunks` → `store.rebind` → `lockout.rebind`.
- Starter floor rule: `MapStarter.floorY(def) = max(bounds.min.y, lowestPlayerSpawn.y - 1)`; generic starter fills the floor at that Y and a 9×9 two-layer platform around the core with glowstone at `floorY+2`.
- World folders: `MapWorldSupport.worldFolderOnDisk(worldName)` is public and accepts Paper dimension folders containing `region/`; `unzip(...)` unwraps a single top-level folder; `deleteFolder(Path)` exists.
- `Cuboid` already normalizes corner order (`core/Cuboid.java:4`). `BlockPos` is a record `(x,y,z)`.
- `MapRegion` constructor: `new MapRegion(String id, Cuboid bounds, Set<String> tags, Map<String,String> properties)`.
- `MapEditor` is static YAML-text→YAML-text; every new op must preserve unknown keys and be covered by a reload test.
- Permission: the `maps` group node already carries `CommandPermission.ADMIN`; children inherit. Do not change permissions in this plan.

---

# Milestone 1 — Create a map without opening a file

> Acceptance: on a clean dev server, an op can run `maps create`, `maps visit`, use the wand to set bounds/regions, capture core/ammo/spawns/group, validate, apply, and spawn debug zombies — all without editing YAML. Every write is validated, backed up and undoable.

## Task 1 — Structured validator (`MapProblem` + `MapValidator`)

**Files**

- Create: `src/main/java/dev/laststand/map/MapProblem.java`
- Create: `src/main/java/dev/laststand/map/MapValidator.java`
- Create: `src/test/java/dev/laststand/map/MapValidatorTest.java`
- Modify: `command/commands/MapCommands.java` (the `validate` command + edit gate call sites)

**Steps**

1. Define:
   ```java
   public record MapProblem(Severity severity, String path, BlockPos at, String message) {
       public enum Severity { ERROR, WARNING }
       public static MapProblem error(String path, BlockPos at, String msg) { ... }
       public static MapProblem warning(String path, BlockPos at, String msg) { ... }
   }
   ```
2. Port the pure checks from `MapCommands.validate` into a static, Bukkit-world-free method:
   ```java
   static List<MapProblem> validateData(MapDefinition def,
                                       Collection<MapDefinition> others,
                                       String primaryWorldName)
   ```
   covering: core in bounds; every player spawn in bounds; ≥1 spawn group; materials non-empty; world name present/not primary; cross-map world conflicts (exclude same id); each group non-empty/weight>0/locations in bounds. Attach coordinates (`at`) where the check has one.
3. Add an instance method `List<MapProblem> validate(MapDefinition def)` that runs `validateData` with `registry.all()` + the first loaded world name, then the live surface checks via `MapWorldSupport.surfaceY`: missing safe surface = **ERROR**; world not loaded = **WARNING** (preserve today's skip behavior).
4. Classify the old `"warning:"` strings as `WARNING`; everything else `ERROR`.
5. Update the `/maps validate <id>` command to render `ERROR`/`WARNING` sections and print `PASS` when there are **no errors** (warnings listed, not FAIL). Update `editMap`'s gate to block only on `ERROR` (same effective behavior as today's warning filter).
6. Tests (`MapValidatorTest`): build definitions from small YAML strings or the existing test fixtures; assert errors for out-of-bounds core/spawn/group, empty groups/materials, duplicate world conflict, and that a null/unloaded world yields a warning rather than an exception.

**Verify:** `.\gradlew.bat test --tests "dev.laststand.map.MapValidatorTest" --tests "dev.laststand.map.MapDefinitionValidationTest" --console=plain`
**Commit:** `refactor(map): extract structured MapValidator with error/warning problems`

---

## Task 2 — Safe file store with history/undo (`MapConfigStore`)

**Files**

- Create: `src/main/java/dev/laststand/map/MapConfigStore.java`
- Create: `src/test/java/dev/laststand/map/MapConfigStoreTest.java`

**Responsibilities**

- Owns `mapsDir` (production: `catalog.mapsDir()`; tests: `@TempDir`).
- `String read(String id)` (UTF-8; missing file → clear exception).
- `SaveResult save(String id, String yaml)`:
  1. write `map.yml.tmp-<n>` inside the map folder;
  2. `MapDefinition.load(tmp)` (parse gate) — on failure delete temp and return failure with the message;
  3. run the injected semantic check `Function<MapDefinition, List<MapProblem>>`; any `ERROR` → delete temp, return failure with problems;
  4. copy the current `map.yml` to `history/map-<epochMillis>.yml` (if it exists);
  5. atomic move temp → `map.yml` (`ATOMIC_MOVE`+`REPLACE_EXISTING`, fallback `Files.writeString`);
  6. prune `history/map-*.yml` to the newest 20 (best-effort).
- `SaveResult undo(String id)`: pick newest `history/map-*.yml`; first copy current `map.yml` to `history/undo-snapshot-<ts>.yml`; parse the backup through `MapDefinition.load`; restore it; prune; return the restored content/definition. Undo does **not** run semantic surface checks (the backup was previously accepted).
- `record SaveResult(boolean ok, String message, MapDefinition definition, List<MapProblem> problems)`.

**Tests (`@TempDir`)**

- valid YAML saves, replaces content, and creates one backup;
- invalid YAML / semantic ERROR leaves the original file byte-identical and creates no backup;
- `undo` restores the previous content and writes an undo snapshot;
- history pruning keeps exactly 20 `map-*.yml`;
- temp files are removed on both success and failure;
- missing map folder/file produces a friendly failure, not a stack trace.

**Verify:** `.\gradlew.bat test --tests "dev.laststand.map.MapConfigStoreTest" --console=plain`
**Commit:** `feat(map): validated atomic map.yml store with history and undo`

---

## Task 3 — `MapStudio` facade, DI wiring, and unify the edit pipeline

**Files**

- Create: `src/main/java/dev/laststand/map/author/MapStudio.java`
- Modify: `command/CommandDeps.java` (add `MapStudio studio` 10th component; update 8-arg ctor)
- Modify: `LastStandPlugin.java` (construct `MapValidator`, `MapConfigStore`, `MapStudio` after `lifecycle`; pass to `CommandDeps`; `studio.shutdown()` in `onDisable`)
- Modify: `command/commands/MapCommands.java` (`editMap` delegates to `studio.applyEdit(...)`; keep command behavior/messages)

**`MapStudio` initial API (grow in later tasks):**

```java
public final class MapStudio {
    public MapStudio(JavaPlugin plugin, MapCatalog catalog, MapRegistry registry,
                     MapLifecycle lifecycle, Game game, Arena arena, LobbyService lobby,
                     MapConfigStore store, MapValidator validator);

    public MapConfigStore.SaveResult applyEdit(String id, UnaryOperator<String> transform, String label);
    public String reloadAfterWrite(); // lifecycle.reloadDefinitions() result classification
    public void shutdown();
}
```

`applyEdit` = read → transform (catch `IllegalArgumentException` → failed result) → `store.save(...)` → on success call `lifecycle.reloadDefinitions()` and append its status (preserve today's "applied to disk but reload failed" wording). `MapCommands.editMap` becomes a thin caller so the legacy `maps edit` commands and the new studio share one writer.

**Tests:** compilation of all `new CommandDeps(...)` call sites (the 4 test files use the 8-arg ctor and must remain unchanged); add a small `MapStudioApplyEditTest` with a temp store + mocked lifecycle if straightforward, otherwise rely on store tests + command tree tests.

**Verify:** `.\gradlew.bat build --console=plain`
**Commit:** `refactor(map): route map edits through MapStudio safe-write pipeline`

---

## Task 4 — Blank template and `maps create`

**Files**

- Create: `src/main/resources/map-templates/blank.yml`
- Create: `src/main/java/dev/laststand/map/MapTemplates.java`
- Create: `src/test/java/dev/laststand/map/MapTemplatesTest.java`
- Create: `src/main/java/dev/laststand/command/commands/MapStudioCommands.java` (static node factories; lifecycle nodes first; studio subtree grows in Tasks 7–11)
- Modify: `command/commands/MapCommands.java` (mount the new nodes on the `maps` group with `.child(MapStudioCommands.create(d))` etc.). `CommandManager` needs **no** change — it already mounts `MapCommands.group(d)`.

**Blank template (ship exactly this, then adjust only if the test/live pass proves it):**

```yaml
schema: 1
id: __ID__
display-name: __DISPLAY__
world:
  name: __WORLD__
# No structure: the plugin stamps the generic starter (stone floor + 9x9 base platform).
bounds:
  - min: [-32, 76, -32]
    max: [32, 108, 32]
objectives:
  core:
    at: [0, 82, -20]
    reach: 1.8
  ammo-box: { at: [3, 82, -19], yaw: 180 }
player-spawns:
  strategy: spread
  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
  locations:
    - { at: [-2, 81, -14], yaw: 0, pitch: 0 }
    - { at: [0, 81, -14], yaw: 0, pitch: 0 }
    - { at: [2, 81, -14], yaw: 0, pitch: 0 }
spawn-groups:
  - id: gate
    locations: [[0, 81, 24]]
    radius: 2
    weight: 2
    no-build: true
    from-night: 1
    to-night: 99
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
build:
  materials:
    OAK_PLANKS: 10
    COBBLESTONE: 18
    STONE_BRICKS: 24
  max-height: 104
```

**`MapTemplates`:**

```java
static void create(File mapsDir, String id, String template) throws IOException;
// loads /map-templates/<template>.yml from the jar (blank|warehouse),
// replaces __ID__/__DISPLAY__/__WORLD__ (world = laststand_<id>),
// writes mapsDir/<id>/map.yml; refuses if mapsDir/<id> already exists.
```

For `warehouse`, read the bundled `maps/warehouse/map.yml` resource and apply the same substitutions (its `structure: warehouse` stays).

**Command:** `maps create <id> [template]` where `template` is an optional `choices(["blank","warehouse"])` defaulting to `blank`. Handler: validate id via `MapIds`/`ArgumentTypes.mapId()` semantics, refuse existing `registry.has(id)` or folder, call `MapTemplates.create`, then `lifecycle.reloadDefinitions()`, print next steps (`maps visit <id>`). Console-runnable.

**Tests:** load the shipped blank resource after substitution through `MapDefinition.load`; assert id/world/bounds/core/spawn/group/materials; assert `MapStarter.floorY(def) == 80` and core y == floor+2; create twice refuses; warehouse substitution loads and keeps `structure=warehouse`.

**Verify:** `.\gradlew.bat test --tests "dev.laststand.map.MapTemplatesTest" --console=plain` then `.\gradlew.bat build`
**Commit:** `feat(map): in-game map creation from blank/warehouse templates`

---

## Task 5 — `maps visit` / `maps leave`

**Files**

- Modify: `map/MapLifecycle.java` (add `visit(Player, String id, Consumer<String> callback)`)
- Modify: `command/commands/MapStudioCommands.java`

**Behavior**

- `visit` is player-only + lobby-only. Resolve the def; if the player's current world already equals `def.worldName()` and the world is loaded, teleport immediately. Otherwise call `activate(id, cb)`; in the callback (main thread), on success (`arena.definition().id()` equals id and world non-null) teleport the player to the first resolved player spawn via `MapWorldSupport.resolvePlayerSpawns(def, world)` with a fallback of `core.x+0.5, core.y+2, core.z+0.5`; send the activation result either way. Return the activation ack as today's `select` does.
- `leave` calls `lobby.teleport(player)` and reports.
- Command descriptions must state that `visit` activates and persists `active-map` and evacuates other players.

**Verify:** compile + `.\gradlew.bat build`; live check deferred to Task 13 script.
**Commit:** `feat(map): visit/leave commands to enter a map world for authoring`

---

## Task 6 — `maps apply` and `maps undo`

**Files**

- Modify: `map/MapLifecycle.java` (add `public String applyDefinition()` extracting/reusing `rebindRuntime`)
- Modify: `map/author/MapStudio.java` (`applyActiveDefinition()`, `undo(id)`)
- Modify: `command/commands/MapStudioCommands.java`

**Behavior**

- `applyDefinition()`: lobby phase check → run the same registry/config reload as `reloadDefinitions()` (reuse, do not duplicate) → fetch fresh def for the current active id → `rebindRuntime(fresh)` → return `"Applied map definition: <id>"`. If reload rejects, return its error and do not rebind.
- `maps apply [id]`: id defaults to the session map or active map; refuse if it names a different map than the bound one (tell admin to `visit` it first). Calls `studio.applyActiveDefinition()`.
- `maps undo [id]`: id defaults to session/active; calls `store.undo(id)` then `reloadDefinitions()`; reports restored backup timestamp.

**Verify:** `.\gradlew.bat build`; live apply/undo checked in Task 13.
**Commit:** `feat(map): apply edited definition to lobby arena and undo map edits`

---

## Task 7 — Studio session, wand, selection and overlay

**Files**

- Create: `map/author/AuthorSession.java`
- Create: `map/author/WandItems.java`
- Create: `map/author/AuthorWandListener.java`
- Create: `map/author/StudioOverlay.java`
- Modify: `map/author/MapStudio.java` (session map, locks, corner state, tasks)
- Create: `src/test/java/dev/laststand/map/author/AuthorSessionTest.java` (or `src/test/java/dev/laststand/map/...` matching test layout)
- Modify: `command/commands/MapStudioCommands.java` (`studio [id]`, `off`, `wand`, `status`, `pos1`, `pos2`)

**Behavior**

- `AuthorSession` stores: `UUID player`, `String mapId`, `long lastActionAt`, `BlockPos corner1/corner2`, plus later recorder/problem fields. No Bukkit `Player` in the state object.
- Locks: `Map<String,UUID> locks`; `start` refuses a map locked by another online player; `stop`/quit releases. `MapStudio` registers a `PlayerQuitEvent` listener (inside `AuthorWandListener` or a small session listener) to end sessions and remove tasks.
- `WandItems`: GOLDEN_AXE with name + lore + `PersistentDataContainer` key `new NamespacedKey(plugin, "studio_wand")`; `isWand(ItemStack)`.
- `AuthorWandListener`: on `PlayerInteractEvent` with wand in either hand: cancel; LEFT_CLICK_BLOCK → corner1 = clicked block; RIGHT_CLICK_BLOCK → corner2; update action bar via Adventure (`player.sendActionBar(Component.text(...))`). Cancel `BlockDamageEvent` when the wand is in hand. Ignore non-session players.
- `pos1/pos2` commands: no coords = player's block position; explicit `x y z` via integer args (or a single `[x y z]` triple — follow the codebase's arg style; three optional integer args is acceptable).
- `StudioOverlay`: a 4-tick repeating task drawing the selection cuboid (reuse particle style from `MapPreview.box` — expose a package/public helper or duplicate minimal dust drawing) and, later, the recording trail. `MapStudio.shutdown()` cancels it and the sampler.
- A phase watcher in the repeating task ends all sessions (and removes wands) when `game.match().phase() != LOBBY`.
- Tests: lock acquire/release/second-owner refusal; corner pair → normalized `Cuboid`; session end clears selection.

**Verify:** `.\gradlew.bat test --tests "*AuthorSessionTest" --console=plain` + `.\gradlew.bat build`
**Commit:** `feat(map): studio sessions, selection wand and live overlay`

---

## Task 8 — Geometry writes: bounds, region, no-build

**Files**

- Modify: `map/MapEditor.java` (`setBounds(String yaml, Cuboid)`, `addNoBuild(String yaml, Cuboid)`)
- Modify: `src/test/java/dev/laststand/map/MapEditorTest.java`
- Modify: `map/author/MapStudio.java` + `command/commands/MapStudioCommands.java` (`studio bounds|region|no-build`)

**Behavior**

- `setBounds` writes the preferred list form `bounds: [{min:[...], max:[...]}]` (matching warehouse); `addNoBuild` appends to the `no-build` list (create it when absent). Both round-trip through `MapDefinition.load` in tests.
- Commands require a complete selection; `bounds` additionally relies on the loader's 512-span validation to reject typos.
- `region <id> [tags=A,B]`: build `MapRegion` from the selection with uppercased comma tags and empty properties; call existing `MapEditor.addRegion`; duplicate id is rejected by validation and the file stays unchanged.
- All writes go through `studio.applyEdit(id, yaml -> ..., label)`.

**Verify:** `.\gradlew.bat test --tests "dev.laststand.map.MapEditorTest" --console=plain` + build
**Commit:** `feat(map): write bounds, regions and no-build cuboids from wand selection`

---

## Task 9 — Point captures: core, ammo, player spawns, spawn group

**Files**

- Modify: `map/MapEditor.java` (`setAmmo(String yaml, BlockPos at, float yaw)` with list-form detection)
- Modify: `MapEditorTest.java`
- Modify: `MapStudioCommands.java` (`studio core|ammo|spawn|spawn-remove|group`)

**Behavior**

- `core` → existing `MapEditor.setCore` (already list-form safe).
- `ammo` → new `setAmmo`: if `objectives` is a YAML list, throw `IllegalArgumentException` with the exact guidance from design §7.5; otherwise set `objectives.ammo-box.at` and `.yaw` (snap yaw to 90° increments like `DebugCommands.ammobox` does).
- `spawn` → existing `addSpawn(yaml, blockPos(loc), yaw, pitch)`; `spawn-remove <index>` → existing `removeSpawn`.
- `group <id> [weight] [radius]` → existing `addSpawnGroup` with player position; defaults weight `2`, radius `2` when args omitted (the existing command requires them; the studio supplies defaults).
- Each command uses the session map id and the player's location; all writes via `applyEdit`.

**Verify:** `.\gradlew.bat test --tests "dev.laststand.map.MapEditorTest" --console=plain` + build
**Commit:** `feat(map): capture core, ammo, player spawns and spawn groups in studio`

---

## Task 10 — Optional WorldEdit selection bridge

**Files**

- Modify: `build.gradle.kts` (EngineHub maven `https://maven.enginehub.org/repo/`; `compileOnly("com.sk89q.worldedit:worldedit-bukkit:7.4.6")` — allow transitives, never shade)
- Modify: `src/main/resources/plugin.yml` (`softdepend: [Multiverse-Core, WorldEdit]`)
- Create: `map/author/we/WorldEditBridge.java`
- Modify: `MapStudioCommands.java` (`studio we`)

**Behavior**

- `WorldEditBridge.available()` = plugin manager has enabled "WorldEdit" **and** `WorldEditBridge` class loads (isolate every `com.sk89q.*` reference inside this class; callers gate through `available()` so the class is never linked without WE).
- `Optional<Cuboid> selection(Player)`: `WorldEdit.getInstance().getSessionManager().get(BukkitAdapter.adapt(player))` → `getSelection(BukkitAdapter.adapt(player.getWorld()))`; only `CuboidRegion` supported; map `getPos1()/getPos2()` to `BlockPos`.
- `studio we` imports the cuboid into the session corners and confirms dimensions; non-cuboid selection gives a friendly message. FAWE works through the same API.
- If dependency resolution fails in this environment, stop and report; the documented fallback is a reflection-only reader with no Gradle change — do not silently commit a broken build.

**Verify:** `.\gradlew.bat build --console=plain` (must resolve the WE artifact); without WE installed, `studio we` reports unavailable and the plugin enables normally.
**Commit:** `feat(map): optional WorldEdit cuboid selection import in studio`

---

## Task 11 — Problems list, click-to-teleport, preview v2

**Files**

- Modify: `map/MapPreview.java` (draw path-free additions now: ammo marker, no-build boxes, problem markers; keep current API)
- Modify: `map/author/MapStudio.java` (store last `List<MapProblem>` per session; `tp` helper)
- Modify: `MapStudioCommands.java` (`studio problems`, `studio tp <x> <y> <z>`)

**Behavior**

- After each successful `applyEdit`/validate, store problems on the session; `studio problems` prints numbered lines; ERROR lines get an Adventure `ClickEvent.runCommand("/laststand maps studio tp <x> <y> <z>")` and hover text. Problems without coordinates are plain lines.
- `studio tp` teleports only within the session's loaded world (verify target world equals the session/arena world; reject otherwise).
- Extend `MapPreview.draw` to render ammo (yellow marker), each explicit no-build cuboid (thin red box), and pass a problem list for red markers — add an overload `start(player, def, seconds, List<MapProblem>)` or a small options object; keep the existing `start(...)` signature working.
- Path polyline/waypoint rendering is Milestone 2 (do not build it twice).

**Verify:** `.\gradlew.bat build`; command tree/tab tests green.
**Commit:** `feat(map): in-world problem markers and click-to-teleport validation list`

---

## Task 12 — Re-stamp starter (`maps starter`)

**Files**

- Modify: `command/commands/MapStudioCommands.java` (or `MapCommands.java`)
- Uses existing `MapStarter.build(world, def)` (main-thread, bounded by ≤512 spans).

**Behavior**

- `maps starter [id] --confirm` (literal flag arg, optional id defaulting to session/active): requires the map world loaded; runs `MapStarter.build(world, def)`; reports blocks stamped. Description warns it overwrites the floor/platform/structure blocks in the map footprint and does not touch blocks outside the blueprint. Lobby-only, admin.

**Verify:** `.\gradlew.bat build`
**Commit:** `feat(map): re-stamp deterministic starter layout into an authoring world`

---

## Task 13 — Docs, full gate, live evidence

**Files**

- Modify: `README.md` (maps command table ~line 105; "Map files" section ~132; add a "Creating a map in-game (Map Studio)" subsection with the golden path, wand, visit/active-map warning, data-vs-blocks caveat, history/undo, snapshot/export, optional WE)
- Modify: `CHANGELOG.md` under `## [Unreleased] → ### Added`
- Add: `test-results/<date>-map-studio-m1.md` with the live script results (commands run, screenshots/notes, server log excerpts)

**Live script (Milestone 1):** fresh `setup` → `maps create dockyard` → `maps validate dockyard` → `maps visit dockyard` → `studio dockyard` → wand corners → `studio bounds` → `studio core/ammo/spawn ×3/group gate` → selection region → `studio region gate --tags PATH,ENTRANCE` → `maps validate` (expect PASS) → `maps apply` → `/laststand debug zombie runner 5` (zombies spawn at the gate and reach the core) → `studio problems`/preview sanity → `maps undo` once and confirm revert → `maps leave`. Also confirm no wand item remains after `studio off` and that starting a match closes the studio cleanly.

**Verify:** `.\gradlew.bat build --console=plain` and `.\gradlew.bat compileIntegrationTestJava --console=plain`; optionally `.\gradlew.bat integrationTest` if Paper download cache is warm.
**Commit:** `docs: map studio workflow, commands and milestone-1 evidence`

---

# Milestone 2 — Walk-to-record routes and spawn tuning

> Acceptance: an admin walks a lane; the plugin writes clean, validated waypoints; `path check`/preview match the route; a bound debug group follows it. Directly eases the #214 tuning loop (does not claim to fix the runtime stall bug).

## Task 14 — `WaypointSimplifier` (pure, TDD)

**Files:** `core/WaypointSimplifier.java`, `src/test/java/dev/laststand/core/WaypointSimplifierTest.java`

- API sketch:
  ```java
  public final class WaypointSimplifier {
      public static List<BlockPos> simplify(List<BlockPos> raw, double epsilon, int maxSpacing);
  }
  ```
- Algorithm: 3D RDP (epsilon ≈ 1.0) then max-spacing subdivision (≈5–6 blocks) that interpolates integer points and **preserves Y changes** (ramps/stairs). Tests: empty/single; straight run collapses to endpoints then subdivides to max spacing; right-angle corner retained; vertical stair climb retains intermediate Y; no two consecutive duplicates; all output points are within the input bounding box.
- Commit: `feat(core): waypoint simplification with ramp-preserving spacing`

## Task 15 — Recorder state + sampler + record commands

**Files:** `map/author/WaypointRecorder.java`, extend `AuthorSession` (recording flag/path id/samples), `MapStudio` sampler task (2-tick), `MapStudioCommands` (`path record/stop/cancel`).

- Sampling rule: record block position when changed and (horizontal move ≥2 blocks OR Y changed); cap samples per session (e.g. 4096) with a clear error.
- `stop`: simplify → ensure every point inside `bounds` (refuse with first offending point otherwise) → `MapEditor.upsertPath` → validated save → reload; report point count.
- `cancel` discards samples.
- Commit: `feat(map): walk-to-record path sampling and simplification`

## Task 16 — Path YAML ops + CRUD commands

**Files:** extend `MapEditor` (`upsertPath`, `removePath`, `insertWaypoint`, `removeWaypoint`), `MapEditorTest`, commands `path add/delete/add-wp/del-wp`.

- `path delete` refuses while any spawn group binds the id (list the groups) — avoids the loader's unknown-path rejection.
- Waypoint index bounds errors are friendly and do not write.
- Commit: `feat(map): path and waypoint editing commands`

## Task 17 — Path check + path preview

**Files:** extend `MapPreview` (polyline via existing `line(...)` between consecutive waypoints + small waypoint cubes/labels-by-chat-index), `MapStudioCommands` (`path check [id]`, `path preview [id] [seconds]`).

- `check`: for each waypoint run `MapWorldSupport.surfaceY` with the path/group surface defaults; report unreachable surface, headroom, segment length and |ΔY| jumps; pure formatting over collected results.
- Preview draws the selected path (or all paths when id omitted) for 1–60 s.
- Commit: `feat(map): path validation report and waypoint preview`

## Task 18 — Full spawn-group and objective editing

**Files:** new `MapEditor` field ops (`setGroupField`, e.g. weight/radius/night window/modifiers/path/surface; objective add/remove/set), commands under `studio group …` / `studio objective …`, tests.

- Keep enum-like values validated against the same sets the loader accepts (modifier names, roles CORE/SECONDARY/OPTIONAL).
- Changing `path` to an unknown id is refused before write (mirror `validatePathBindings`).
- Commit: `feat(map): edit spawn-group fields and objectives in studio`

## Task 19 — Route live evidence

- Run the warehouse-style three-lane flow on the new/warehouse map: record each lane, bind groups, spawn debug zombies, capture whether they follow and where they stall; write `test-results/<date>-map-studio-paths.md`; note any data findings relevant to #214 (without claiming the runtime fix).
- Commit: `test: record path-authoring evidence for converging lanes`

---

# Milestone 3 — Capture, clone and share

## Task 20 — World snapshot to `pristine.zip`

**Files:** `map/MapSnapshotter.java` (same package as `MapWorldSupport`), `MapStudio.snapshot(id, cb)`, command `maps snapshot [id]`.

- Main thread: `world.save()`; folder via `MapWorldSupport.worldFolderOnDisk(name)` (fail clearly if null).
- Async: zip folder under `<worldName>/...` excluding `session.lock` to `pristine.zip.tmp`; require a `.mca` or `level.dat`; back up existing zip to `pristine.zip.bak`; atomic rename.
- Live round-trip: build → snapshot → `maps regenerate` restores the build; restart server and confirm markers/status. Evidence in `test-results/`.
- Commit: `feat(map): snapshot a built map world into pristine.zip`

## Task 21 — Export / import map packages

**Files:** `MapPackageService` (zip/unzip under `plugins/LastStand/map-exports/`), commands `maps export <id> [--with-world]`, `maps import <file>`.

- Export includes `map.yml` + `pristine.zip` (if present), excludes `history/` and temp files; `--with-world` adds the source `world/` folder.
- Import: resolve only files inside `map-exports/` (no path traversal), unwrap, validate `map.yml` + folder/id equality, refuse existing id unless a future `--force` is designed; then reload.
- Commit: `feat(map): export and import shareable map packages`

## Task 22 — Clone and delete

**Files:** `MapTemplates`/new `MapLifecycle`-adjacent service methods, commands `maps clone <src> <new>`, `maps delete <id> --confirm <id>`.

- Clone rewrites `id`, `world.name` (`laststand_<new>`), display name; writes via the same validation; does not copy worlds/pristine by default.
- Delete refuses the active id and requires `--confirm <id>`; removes only `maps/<id>/`; message clarifies the live Paper dimension world folder is not deleted (use the existing protected-world/unload tooling or a later `--delete-world`).
- Commit: `feat(map): clone and guarded delete for map definitions`

## Task 23 — History polish

- Configurable retention only if needed (otherwise keep the code constant); add `maps history [id]` listing backups and `maps restore <id> <timestamp>` as a thin wrapper over the store; tests.
- Commit: `feat(map): list and restore map edit history`

---

# Milestone 4 — Optional, only if real usage demands

- **Builder delegation:** add `laststand.mapbuilder` (default op) and per-node permission overrides so builders can studio/visit/apply/create/undo but not select/regenerate/delete/setup/global config; define the creative/build policy in map worlds. Requires a small `CommandNode` permission change (children currently inherit the group ADMIN).
- **Scalar studio GUI:** shop-style inventory screens for group night windows/modifiers, materials, environment and base settings, writing through `MapStudio.applyEdit` (never a second save path).
- **Offline preview/verify:** export the live world or `Blueprint` as `.schem`/`.litematic` for `C:\Tools\mc-build-kit` (`mcbuild` preview/verify) or extend `tools/buildkit/render.py`; no runtime dependency.
- **Consistent `--unload` snapshot** if hot-zip consistency ever bites.

---

## Definition of done for the feature

1. Milestone 1–3 tasks complete with per-task commits and a green `.\gradlew.bat build`.
2. A new map can be created, entered, wired, validated, applied, played, built, snapshotted, regenerated, exported and imported using in-game commands only.
3. No schema bump; existing maps, `maps edit`, setup, activation, regeneration and the integration harness keep working.
4. README + CHANGELOG updated; live evidence in `test-results/`; no push without approval.
