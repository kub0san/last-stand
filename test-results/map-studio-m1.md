# Map Studio — Milestone 1 verification (create / enter / wire / validate)

Date: 2027-01-02 · Branch: `master` (feature commits `4b14157..63bd43b`)

## Scope covered

In-game map authoring Milestone 1: structured validator, safe store with history/undo,
`maps create|visit|leave|apply|undo|starter`, and the `maps studio` session/wand/selection/
point-capture/problems/preview/WorldEdit-import commands. Path recording (Milestone 2) and
world snapshot/package export (Milestone 3) are separate follow-ups.

## Automated verification (this run)

- `.\gradlew.bat build` — **BUILD SUCCESSFUL**; `build/libs/LastStand-0.1.0.jar` produced.
- Unit suite: **129 classes / 681 tests, 0 failures, 0 errors** (includes new
  `MapValidatorTest`, `MapConfigStoreTest`, `MapTemplatesTest`, `AuthorSessionsTest`,
  `ArgumentTypesTagsTest`, `WorldEditBridgeTest`, plus extended `MapEditorTest` and
  `TabCompleteTest`).
- Real Paper server integration test (explicit source set, cached Paper 26.3 build 278 +
  PacketEvents 2.15.1 + BetterModel 3.9.0):

  ```text
  .\gradlew.bat integrationTest --tests "...PluginBootIT.studioCreateAndValidateCommandsWorkOnRealServer"
  BUILD SUCCESSFUL in 1m
  ```

  Captured server log (`build/it-logs/studioCreateAndValidateCommandsWorkOnRealServer.log`):

  ```text
  [12:26:44 INFO]: [LastStand] Enabling LastStand v0.1.0
  [12:26:48 INFO]: Done (37.333s)! For help, type "help"
  [12:26:51 WARN]: [LastStand] No prebuilt world found for map warehouse; creating a generated void Paper world...
  [12:26:53 INFO]: [LastStand] Active map: warehouse (Warehouse) world=laststand_warehouse lobby=laststand_lobby 0.5 64.0 0.5
  [12:26:54 INFO]: Created map 'itlab' from the blank template. Next: /laststand maps visit itlab
  [12:26:54 INFO]: PASS: itlab (1 warning(s))
  [12:26:55 INFO]: Stopping server
  ```

  The warning is the designed "world `laststand_itlab` is not loaded; surface checks skipped"
  (the map was created but not visited in that test). The test also asserts the written
  `plugins/LastStand/maps/itlab/map.yml` contains `id: itlab`, no `Command failed` line, and
  clean exit code 0.

## What is verified by construction / unit tests

- Every YAML write passes temp-file parse + structured validation before replacing `map.yml`;
  invalid candidate leaves the original byte-identical and creates no backup.
- Backup → undo snapshot → restore, history retention and temp cleanup (`MapConfigStoreTest`).
- Blank/warehouse template rendering and the blank starter coordinate alignment
  (`MapTemplatesTest`); the blank template itself loads on the real server via the create+validate IT.
- Session/lock ownership, stale-lock policy, corner→`Cuboid` normalisation (`AuthorSessionsTest`).
- Tag token parsing and WorldEdit-absent behaviour; command tree/tab completion for the
  handler-less `studio` group (`TabCompleteTest`).

## Addendum — world snapshot (`maps snapshot`)

- `MapWorldZipperTest` round-trips a world-shaped folder (level.dat + region `.mca` + marker +
  `session.lock`) through `MapWorldZipper.zipWorld` → `MapWorldSupport.unzip`, asserting the
  single-top-folder unwrap, byte-identical region and `session.lock` exclusion.
- The real-server IT was extended with `laststand maps snapshot warehouse` and asserts a
  non-empty `plugins/LastStand/maps/warehouse/pristine.zip`, no `Snapshot failed`, clean exit.
  Observed log line:

  ```text
  Snapshot saved maps/warehouse/pristine.zip (0.2 MB, 28 entries). /laststand maps regenerate now restores this build.
  ```

- Full gate after this addendum: `.\gradlew.bat build` SUCCESSFUL; **682 unit tests / 130 classes,
  0 failures, 0 errors**. Snapshot restore via `regenerate` is covered by the pre-existing pristine
  restore pipeline/tests but was not re-run end-to-end with this exact zip in the IT (the zip uses
  the same single-root layout `unzip` already consumes).

## Addendum — path authoring (M2), clone and delete (M3 remainder)

- `WaypointSimplifierTest` (3D RDP corners, stair/ramp Y preservation, max-spacing, duplicates),
  `WaypointRecorderTest` (sampling rule), `MapEditorTest` path CRUD tests, `MapTemplatesTest`
  clone test, `MapPackageServiceTest` (active-map refusal, inactive folder deletion), and
  `TabCompleteTest` (handler-less `studio path` group) all pass.
- The real-Paper IT was extended with `maps clone itlab itclone` and
  `maps delete itclone --confirm itclone` and re-run with `--rerun`; observed:

  ```text
  Created map 'itlab' from the blank template. Next: /laststand maps visit itlab
  PASS: itlab (1 warning(s))
  Snapshot saved maps/warehouse/pristine.zip (0.2 MB, 28 entries). /laststand maps regenerate now restores this build.
  Cloned 'itlab' into 'itclone'. Next: /laststand maps visit itclone
  Deleted map 'itclone' (no owned unloaded world folder was found).
  ```

- Final gate at that point: 704 unit tests / 133 classes, 0 failures.

## Addendum — export/import packages (final planned item)

- `MapPackageArchiveTest` (10 tests) + `TabCompleteTest` (2 new tests) cover round-trips with and
  without `--with-world`, exclusion of `history/`/`*.tmp`/`session.lock`, unique export names,
  existing-id refusal, zip-slip/traversal/absolute-entry rejection, bad layouts and mismatched
  `map.yml` id.
- New real-Paper two-boot IT `mapPackageExportImportRoundTripOnRealServer` ran
  `setup → create itlab → export itlab → delete itlab → import itlab-20270102-133929-271.zip → validate itlab`
  and asserted the restored `maps/itlab/map.yml`, `PASS: itlab`, no `Command failed`, clean shutdowns.
  Observed log line:

  ```text
  Imported map 'itlab' from ...\map-exports\itlab-20270102-133929-271.zip. Next: /laststand maps visit itlab Reloaded maps: 3; ... Active runtime map: warehouse
  PASS: itlab (1 warning(s))
  ```

- **Final gate:** `.\gradlew.bat build` SUCCESSFUL — **716 unit tests / 134 classes, 0 failures,
  0 errors**. All planned implementation tasks in `docs/plans/2027-01-02-map-studio-implementation.md`
  are complete; only the live-client round below remains (blocked by ECONNREFUSED on the live MC MCP backends).

## Not yet manually exercised in a live client (next round)

These need a player client and were not driven by the console-based IT:

1. `maps visit dockyard` teleport into the generated starter and `studio enter dockyard`.
2. Golden-axe left/right click corners → action-bar dimensions → `studio bounds` /
   `studio region gate tags=PATH,ENTRANCE` / `studio no-build`.
3. `studio core|ammo|spawn|group` at position; `studio problems` click-to-teleport
   (verify the generated click command's leading `/` on Paper 26.3).
4. `studio preview 30` particle output (bounds/regions/core/spawns/ammo/problem markers).
5. Optional WorldEdit/FAWE: install WE 7.4.6/FAWE on the dev server, make a cuboid selection,
   run `studio we`, and confirm import.
6. `maps apply` hot-rebind; spawn debug zombies and confirm the new group/spawns are live.
7. `maps starter --confirm <id>` re-stamp after enlarging bounds.

Run evidence for the path recorder and snapshot loop will be added with Milestones 2–3.
