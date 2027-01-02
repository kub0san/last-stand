# Round: Lobby & Warehouse Map Redesign

Date: 2027-01-02
Branch: `feature/lobby-warehouse-redesign` (from `origin/master`, merged `origin/feature/setup-warehouse`)
Build: `LastStand-0.1.0.jar` (Java 25, Paper 26.3)

## Summary
Complete redesign of the setup lobby into a fortified survivor safe haven and the default `warehouse` map into a smaller, rundown rusty industrial hall with three zombie approach lanes converging into one main corridor in front of a detailed defended survivor base. Structures are generated deterministically from pure-Java blueprints with automated quality checks and offline preview renders.

## Blueprint pipeline
- `dev.laststand.map.Blueprint` / `BlockSpec`: pure voxel model with full block-state strings, shape helpers and `connectShapes()` for fences, walls, panes and iron bars.
- `dev.laststand.map.BuildQuality`: checks path clearance/floor presence, walkable reachability, connected components/floating blocks, symmetry, block-state sanity and forbidden blocks.
- `tools/buildkit/render.py`: offline isometric, cutaway and floor-plan rendering (with path/spawn/core overlays) from `build/blueprints/*.json`.
- `BlueprintExportTest` builds both blueprints, asserts zero quality issues and exports JSON + reports.

## Automated quality reports
| Map | Blocks | Connected components | Symmetry | Issues |
|-----|-------:|---------------------:|---------:|-------:|
| warehouse | 38,697 | 1 (largest 38,697) | 0.418 | 0 |
| lobby | 15,923 | 1 (largest 15,923) | 0.401 | 0 |

## Warehouse layout
- Bounds `[-42,96,-66]..[42,129,66]` (85×133, down from ~100×164); core `[0,102,-58]`, ammo box `[3,102,-57]`, six player spawns around the base platform.
- Weathered/oxidized waxed copper roof and siding, pitched roof with trusses, skylights, hanging lamps, gable windows, rust streaks, concrete floor seams/puddles/drain grates/hazard stripes, pallet racks, dock platforms, rubble and a fallen girder.
- Three entrances and three waypoint paths (`south`, `west`, `east`, 45 waypoints total) from spawn groups `gate`, `west-dock` and `east-dock`. All three converge at `[0,100,-20]` and share the main corridor `[0,100,-30] -> [0,100,-44] -> stairs -> [0,102,-48] -> [0,102,-56]` in front of the base.
- Defended base (`WarehouseBase`): raised platform, polished-andesite stairs with lanterns, sandbag firing line split around the stair opening, caged supply cache around the core, command and medical tents, generator station, ammo dump, floodlights, two flanking guard towers, steel bulkhead and chain-link partition with gate gaps, forklifts/crates/fallback sandbags.

## Lobby layout
- Two-block-thick stone/deepslate perimeter with pilasters, buttresses, firing slits and barbed wire; four corner watchtowers; south gatehouse with portcullis, spotlights and roof deck.
- Two-storey command post with porch, barred/glazed windows, map table, bookshelves, radio mast and lightning rod; motor pool with copper-roof shed, armoured truck and smithing station; fenced generator/supply yard; medical tent with red-cross roof and water tower; barracks tents and campfire mess; fallback jersey barriers and sandbag nests.
- Outside wasteland apron: scarred road, wrecked truck, Czech hedgehogs, breached barbed-wire fence, shell craters and dead bushes.

## Live server verification (mctest, Paper 26.3)
- Created a Paper 26.3 test server via `mctest`, deployed `LastStand-0.1.0.jar`, shaded `packetevents.jar` and `bettermodel-3.9.0-paper.jar`.
- `/laststand setup` -> generated `laststand_lobby` and `laststand_warehouse`: `[created] map 'warehouse' (world generated, 3 spawn groups, 3 paths, 45 waypoints)`.
- `/laststand maps validate warehouse` -> `PASS: warehouse`.
- `/laststand maps info warehouse` -> bounds, core, ammo box, 6 player spawns, 3 spawn groups, 10 no-build regions, 3 build materials.
- `/laststand match start dry`, `/laststand match skip`, `/laststand zombies spawn WALKER 2` and `/laststand match status` exercised without startup errors.

## Preview renders
Saved under `test-results/lobby-warehouse-redesign/screenshots/`:
- `warehouse.png`, `warehouse_cutaway.png`, `warehouse_plan_plan.png`
- `lobby.png`, `lobby_cutaway.png`, `lobby_plan_plan.png`

## Deferred / known issues
- Zombie pathfinding stalls/vanishes on the redesigned converging paths were reproduced live and filed as #214; temporary diagnostics and stall-skip workaround were removed and tracked for proper cleanup in #215. Map redesign work intentionally excluded AI/pathfinding changes.

## Build
`./gradlew.bat build` — BUILD SUCCESSFUL (all JUnit tests pass, including `BlueprintExportTest`, `WarehouseGeneratorTest`, `LobbyBuilderTest`).
