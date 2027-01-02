# Mine map — schematic polish and real-server verification

Date: 2027-01-03 · Map id: `mine` · Display name: `Mine`

## Scope

Refined the user-supplied `underground.schem` (Sponge v3, 182×98×183 mostly solid stone with a rough carved cavern) into a compact, fully connected 96×48×128 mine schematic and wired it into the plugin as a bundled default map.

## Schematic refinement (`tools/gen_mine_schematic.py` → `src/main/resources/structures/mine.schem.gz`)

- Trimmed ~1.27B raw blocks of unused rock down to 589,824 blocks (111,860 bytes gzipped, 50 block states).
- Layout inspired by Final Stand 2 "Underground": survivor shop hall with a tall jagged ceiling shaft, warm orange/terracotta walls and a red-and-dark shop facade with glowing yellow window bands; three lanes (west/east side pathways plus an elevated spruce-and-stone centre viaduct with drop-down stairs); hidden secret shop alcove off the left pathway; four secondary tunnel alcoves; three barricaded main tunnel portals (front ground-level, west/east elevated); minecart rails, timber support arches, lanterns, exposed ore veins, dripstone, gravel and water pools.
- Generator validation: all 7 player spawns, core/ammo box, all 7 zombie spawn groups and all 93 path waypoints have a solid floor and >=3 blocks of headroom; flood fill from the core reaches every zombie spawn (5,846 connected walkable cells).

## Map configuration (`src/main/resources/maps/mine/map.yml`)

- `id: mine`, `display-name: "Mine"`, `world.name: laststand_mine`, `structure: mine`, `active-map: mine` in `config.yml`.
- Bounds `[-48..47, 96..143, -64..63]`, core `[0,101,-50]`, ammo box `[4,101,-49]`, 7 spread player spawns facing south down the lanes, 7 spawn groups (3 main tunnels + 4 secondary), 7 bound waypoint paths, 10 tagged regions, cave ambience, `build.max-height: 116` and mine-appropriate build materials.

## Verification

- `.\gradlew.bat build` — **BUILD SUCCESSFUL** (755 JUnit tests, 0 failures; new `MineSchematicTest` covers palette parsing, walkable surfaces for every spawn/objective/waypoint, map.yml fields and template rendering).
- Real Paper 26.3 server via mctest (Paper 26.3-280 + PacketEvents 2.15.1 + BetterModel 3.9.0 + LastStand 0.1.0):
  - `/laststand setup` created `laststand_lobby` + `laststand_mine`, installed both bundled maps (`mine`, `warehouse`), and logged: `Built map layout for mine inside Cuboid[min=BlockPos[x=-48, y=96, z=-64], max=BlockPos[x=47, y=143, z=63]]`, `Active map: mine (Mine)`, `[created] map 'mine' (world generated, 7 spawn groups, 7 paths, 93 waypoints)`, `Setup complete`.
  - `/laststand maps validate mine` → `PASS: mine` (live surface/headroom checks).
  - `/laststand match start dry` → `Night 1 is coming: Build your defenses` / `Match started`.
  - Generated dimension `laststand_mine` contains 3 region files (219 KB) with exposed-block-only stamping; no invalid block-state errors.

## PR #219 review follow-ups

An independent code review of `feature/mine-map` found and the branch now fixes:
- `PluginBootIT.studioCreateAndValidateCommandsWorkOnRealServer` assumed `warehouse` was the active map; it now snapshots the active `mine` map (`maps/mine/pristine.zip`) so CI passes with `mine` as default.
- `MineSchematic.build(Blueprint, Cuboid)` clips placement to the map definition's bounds (`MapStarter` passes `def.bounds()`), with a new `buildClipsToDeclaredBounds` test.
- Exposed-block stamping no longer treats buried out-of-schematic neighbours as air (35,283 placed blocks instead of ~67,910), and `MapStarter.placeInto` caches parsed `BlockData` per distinct block state.
- NBT reader validates schematic version 3 and palette size ≤256; `Blueprint.isPassableMaterial` includes `IRON_CHAIN`; stale comments/docstrings updated.
