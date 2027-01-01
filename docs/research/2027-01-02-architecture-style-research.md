# Architecture & Style Research — Fortified Lobby + Abandoned Warehouse

**Date:** 2027-01-02 · **Target:** Paper 26.3 (Minecraft 26.3) · **Drives:** deterministic Java generators (`LobbyBuilder`, `WarehouseGenerator`/`WarehouseBase`, `Blueprint`/`BlockSpec`).

> IDs below are vanilla Java `minecraft:` blocks; `Material` constants are UPPER_SNAKE (`waxed_exposed_cut_copper_stairs` → `WAXED_EXPOSED_CUT_COPPER_STAIRS`).
> **Verify against `org.bukkit.Material` in the Paper 26.3 API jar** before coding, especially waxed copper chain/lantern/bars, `resin_bricks*`, `pale_hanging_moss`, `shelf`. Everything else is long-standing (≤1.21.x) and safe.

---

## 1. Depth & Detail Rules (non-negotiables)

| Rule | Concrete target |
|---|---|
| **Never flat** | Visible walls ≥2 thick; pillars/buttresses protrude **1** block every **5/7/9** (odd) blocks, 1–2 wide; infill panels recessed 1; windows recessed 1 with slab/stairs sill + lintel. |
| **Three depths per wall** | Every wall run has at least: protruding frame (pillar/pilaster/truss), flush field, recessed panel/window/vent. Lighting does the rest. |
| **Trim lines** | Plinth band at y0 (contrasting block, 1 high) · string course every 5–6 rows (slab/stairs line or block band) · cornice at wall top (upside-down stairs/slabs) · roof **overhang 1** block past the wall. |
| **Roof shape** | Not a flat lid: sawtooth/raised skylight bays, overhanging eaves, ridge caps, vents, duct runs, sagging tarps. Exterior roofs: stairs `half=top` slopes + slab ridge, gable ends filled with contrasting block. |
| **Silhouette** | Every 20–30 blocks one vertical element breaks the roofline: mast, water tank, vent stack, broken skylight, watchtower, crane arm, flagpole. |
| **Half-step detail** | Slabs, trapdoors, walls/fences, iron bars, chains, buttons, levers break the 1 m grid — the single cheapest "pro" upgrade. |
| **Lighting** | **Pools, not grids.** Focal points bright (gate, core/cache, firing line), corners dark. Wall sconces on pillars at y3–4, pendants every 12–16 in rows, floodlights aimed at the kill zone. Hide the source behind `iron_trapdoor` hoods, `copper_grate`, `iron_bars`. Mix warm (`ochre_froglight`, `shroomlight`, `lantern`) with cold (`sea_lantern`, `soul_lantern`, `pearlescent_froglight`). |
| **Clutter** | Props come in **groups of 3–5** at a "station" (crates + barrel + tarp + lamp + cable), never one lonely prop. Vary rotation, height and lean (stairs facing sideways against a wall). |
| **Scale** | Doors ≥2×3, corridors ≥3 wide, platforms ≥13×13 if 4+ players stand on them, base walls ≥6 high. |

### Block mixing ratios (per material family)

- **Primary 55–65%** (e.g. `stone_bricks`) · **Secondary 20–25%** (a close-value, close-texture partner: `stone`, `andesite`) · **Weathering variants 8–12%** (`cracked_*`, `mossy_*`) · **Accent ≤5%** (one saturated color: hazard yellow, rust orange, or warning red — pick one per build).
- **Cluster, don't sprinkle.** Use low-frequency value noise (period 6–10 blocks, fixed seed) to gate a per-block roll; pure white noise reads as TV static. Clamp rare blocks: never let 3+ rare blocks form a solid clump.
- **Gradients need height.** Each gradient band ≥3 rows. Dark/damp/noisy at the bottom (`cobbled_deepslate`, `cracked_*`, `mossy_*`), clean/light at the top. Mossy only at base, under leaks, and near the loading dock. Rust heaviest at bottom rows, joints, bolt lines, under windows/skylights.
- **One family = max 4 blocks.** If it looks busy, remove a block before adding one.

---

## 2. Palette Quick Reference — (a) Rusty Industrial Warehouse

| Block ID | Role | Notes |
|---|---|---|
| `light_gray_concrete` / `smooth_stone` / `gray_concrete` / `andesite` | Floor | 55 / 25 / 10 / 10 mix; `polished_andesite` center-aisle stripe |
| `black_concrete` | Floor joints, hazard | 1-wide expansion joints every 12 blocks; stripe pairs with yellow |
| `yellow_concrete` | Hazard stripes, lane lines | Alternate 1:1 with black, ≤3% of area |
| `gravel` / `cobblestone` / `cracked_stone_bricks` | Grime & cracks | Low-frequency clusters only, 5–8% |
| `deepslate_tiles` (+ stairs/slab/wall), `cracked_deepslate_tiles` | Damp wall base (2–3 rows), pillar bases, truss feet | Bottom of the gradient |
| `deepslate_bricks`, `polished_deepslate`, `chiseled_deepslate` | Mid wall, pillar shafts, machine housings, capitals | `chiseled_` sparingly as vents/embossing |
| `tuff_bricks`, `polished_tuff`, `chiseled_tuff_bricks`, `tuff_brick_wall` | Grey-green industrial panels | Best modern mixing partner for deepslate |
| `stone_bricks`, `mossy_stone_bricks`, `smooth_stone` (+ slabs) | Upper walls, loading dock, roof deck, machine bases | Mossy near leaks and dock |
| `polished_andesite` (+ stairs/slab), `andesite_wall` | Structural steel stand-in: columns, beams, rack uprights, railings | Smooth vs. rough contrast with walls |
| `iron_block`, `heavy_core`, `netherite_block` | Heavy machinery, roller-door housings, cache/safe, anvils | Shiny/dark — keep under 5% combined |
| `raw_iron_block` | Rust-brown streaks & patches on iron, rusted beams | The best vanilla rust color; 3–5% |
| `waxed_exposed_copper` / `waxed_weathered_copper` / `waxed_oxidized_copper` (+ `_cut_` stairs/slab) | Corrugated sheet panels, awnings, roof sheets, skylight frames | exposed = fresh orange rust → weathered = green-brown → oxidized = teal patina. **Always waxed** (unwaxed oxidizes at runtime → non-deterministic) |
| `waxed_exposed_copper_grate`, `waxed_weathered_copper_grate`, `waxed_oxidized_copper_grate` | Vents, grilles, broken panels, cage windows | Transparent, lets skylight through |
| `waxed_exposed_chiseled_copper` (+ other stages) | Embossed rusty plates, vent covers | |
| `waxed_exposed_copper_trapdoor` / `waxed_weathered_copper_trapdoor` / `waxed_oxidized_copper_trapdoor` (+ `_door`) | Rusty hatches, shutters, dock doors (2-block) | `facing`, `half`, `open` |
| `waxed_copper_bulb[lit=true]` … `waxed_oxidized_copper_bulb[lit=true]` | Industrial cage lamps | Light dims with oxidation stage (15→12→8→4); verify `lit` persists without power |
| `exposed_copper_chain` / `weathered_copper_chain` / `oxidized_copper_chain` (+ `waxed_`) | Rusty hanging chains, hoist cables | `axis=x\|y\|z`; verify constants |
| `spruce_planks` / `spruce_trapdoor` / `spruce_slab` / `spruce_stairs` | Pallets, rack decks, crates | |
| `pale_oak_planks` / `pale_oak_trapdoor` / `pale_oak_log` | Sun-bleached grey boards, nailed window boards | |
| `note_block`, `barrel[axis=y]`, `composter`, `cauldron`, `water_cauldron[level=3]`, `lava_cauldron`, `hopper[facing=…]` | Crates, drums, bins, pipes, hoppers | `note_block` = wooden crate; `cauldron` = open drum |
| `observer[facing=…]`, `piston[facing=…]`, `dispenser[facing=…]`, `crafter`, `blast_furnace[facing=…]`, `smoker[facing=…]`, `anvil[facing=…]`, `grindstone[face=wall,facing=…]`, `stonecutter[facing=…]`, `smithing_table`, `fletching_table`, `loom[facing=…]`, `target`, `lodestone` | Machines, workbenches, meters | Keep furnaces `lit=false` (block entity re-evaluates) |
| `iron_bars`, `iron_trapdoor`, `chain[axis=…]`, `lightning_rod[facing=…]`, `end_rod[facing=…]`, `scaffolding`, `ladder[facing=…]` | Cages, rails, hanging, tubes, temp towers | `iron_bars`/`chain` auto-connect only after a physics pass |
| `cobweb`, `dead_bush`, `moss_block`, `moss_carpet`, `pale_hanging_moss`, `dried_kelp_block` | Dust, weeds, overgrowth, olive tarps | `pale_hanging_moss` needs state check |
| `sea_lantern`, `ochre_froglight[axis=…]`, `pearlescent_froglight[axis=…]`, `verdant_froglight[axis=…]`, `shroomlight`, `glowstone`, `jack_o_lantern[facing=…]`, `lantern[hanging=…]`, `soul_lantern[hanging=…]` | Always-on lights | **Prefer these over `redstone_lamp[lit=true]`** (lamps re-check power on neighbor update and go dark) |
| `glass`, `gray_stained_glass` (+ `_pane`), `light_blue_stained_glass` | Dirty skylights, broken windows | Leave 30–40% air gaps for "broken" |

## 3. Palette Quick Reference — (b) Zombie-Apocalypse Fortified Base

| Block ID | Role | Notes |
|---|---|---|
| `stone_bricks` + `stone` + `andesite` + `cracked_stone_bricks` + `mossy_stone_bricks` | Main walls | 55 / 15 / 15 / 8 / 7 mix; `chiseled_stone_bricks` as capitals/keystones; `stone_brick_wall/stairs/slab`, `mossy_stone_brick_*` |
| `cobbled_deepslate`, `deepslate_tiles`, `cracked_deepslate_tiles`, `polished_deepslate`, `deepslate_tile_wall` | Wall base course (2 high gradient), foundations, gate frame | Dark grounded bottom |
| `tuff_bricks`, `polished_tuff`, `chiseled_tuff_bricks`, `tuff_brick_wall` | Cool grey-green "reinforced concrete" sections, bunker trim | Contrast band against warm stone |
| `polished_blackstone`, `polished_blackstone_bricks`, `cracked_polished_blackstone_bricks`, `chiseled_polished_blackstone`, `polished_blackstone_wall/stairs/slab`, `gilded_blackstone` | Command post, checkpoint, turret mounts, supply cache, heavy doors | `gilded_blackstone` very rare (loot/valuables) |
| `smooth_stone` (+ slab), `polished_andesite` (+ stairs/slab), `light_gray_concrete`, `gray_concrete` | Walkways, pads, helipad, machine housings, counter tops | Man-made clean layer |
| `yellow_concrete` + `black_concrete`, `orange_concrete`, `red_concrete`, `white_concrete` | Hazard stripes, gate markings, med cross, warning bands | Accent only, ≤5% |
| `smooth_sandstone`, `smooth_sandstone_slab`, `smooth_sandstone_stairs`, `sandstone_wall`, `stripped_birch_wood[axis=…]`, `smooth_red_sandstone_slab`, `dried_kelp_block`, `hay_block[axis=…]` | **Sandbags**, straw bales, camo tarp | Sandbag = `smooth_sandstone` base row + `smooth_sandstone_slab[type=bottom]` upper row; `stripped_birch_wood[axis=x]` = lighter filled bag |
| `iron_bars`, `chain[axis=…]`, `cobweb`, `tripwire_hook[facing=…,attached=false]`, `waxed_oxidized_copper_bars` (verify) | **Barbed wire**, window bars, chain-link, hooks | `iron_bars` rail + `chain[axis=x]` top strand + `cobweb` tangles at posts |
| `waxed_weathered_cut_copper` (+ stairs/slab), `waxed_exposed_cut_copper`, `waxed_oxidized_copper_grate`, `iron_trapdoor`, `iron_block` | Scavenged corrugated sheets, welded patches, gates | Sheet block + vertical rib (`iron_bars` column or `copper_grate`) every 2–3 |
| `spruce_log` / `stripped_spruce_log[axis=y]`, `spruce_planks/stairs/slab/trapdoor/fence/fence_gate`, `dark_oak_*`, `pale_oak_*`, `oak_fence` | Watchtowers, palisades, gates, furniture, crates | Dark oak = heavy framing; pale oak = weathered grey scrap |
| `white_wool`, `light_gray_wool`, `green_wool`, `brown_wool`, `white_carpet`, `moss_carpet`, `bamboo_mosaic` | Tents, canopies, bedding, woven mats | Wool = canvas; `bamboo_mosaic` = woven tan |
| `iron_block`, `iron_door`, `iron_trapdoor`, `copper_grate`, `waxed_weathered_copper_trapdoor` | Vault/gate/cache, shutters | |
| `lantern[hanging=true]`, `soul_lantern[hanging=true]`, `copper_lantern` (verify), `sea_lantern`, `ochre_froglight`, `pearlescent_froglight`, `glowstone`, `shroomlight`, `jack_o_lantern[facing=…]`, `campfire[lit=true,signal_fire=…]`, `soul_campfire[lit=true]`, `candle[lit=true]` | Sconces, floodlights, campfire, work lights | `campfire[signal_fire=true]` = tall beacon smoke (lobby centerpiece) |
| `glass`, `gray_stained_glass` (+ `_pane`), `white_stained_glass` | Windows, greenhouses, vehicle glass | |
| `lectern[facing=…,has_book=true]`, `cartography_table`, `smithing_table`, `fletching_table`, `brewing_stand`, `cauldron`, `anvil[facing=…]`, `grindstone[face=wall,facing=…]`, `bell[attachment=…,facing=…]`, `loom[facing=…]`, `composter[level=…]`, `chiseled_bookshelf[facing=…]`, `bookshelf`, `note_block`, `target` | Command post, armory, med bay, radio, storage | Some are block entities — safe to place as plain blocks |

---

## 4. Prop Recipes (anchor = floor cell at front-left; all IDs `minecraft:`)

### Fortified base (lobby + warehouse north base)

| Prop | Footprint | Blocks & block states |
|---|---|---|
| **Sandbag wall** | 3×1×1.5 | y0: `smooth_sandstone` ×3 (1-in-4 → `stripped_birch_wood[axis=x]` or `smooth_red_sandstone`) · y1: `smooth_sandstone_slab[type=bottom]` at both ends only (gap = firing notch) · ends: `sandstone_wall` post. Corner variant: `smooth_sandstone_stairs[facing=…,half=bottom]` at the turn. |
| **Barbed-wire fence** | 4×1×2 | Posts every 4: `spruce_fence` y0–y1 + `cobweb` on top · y1 rail: `iron_bars` ×3 · y2 strand: `chain[axis=x]` ×3 (sag: drop one cell to y1 mid-span) · occasional `tripwire_hook[facing=east,attached=false]` on posts. |
| **Jersey barrier** | 3×1×1.5 | y0: `smooth_stone` ×3 · y1: `smooth_stone_slab[type=bottom]` ×3 · every 2nd barrier swap middle block for `yellow_concrete` with `black_concrete` neighbours. |
| **Ammo crate** | 2×1×1.5 | y0: `barrel[axis=y]` ×2 (or `note_block` = wooden crate) · y1: `spruce_trapdoor[facing=north,half=bottom,open=false]` as lids · front: `oak_button[face=wall,facing=south]` latch. Open variant: same lid with `open=true` (raised lid), one crate swapped for `spruce_planks`. |
| **Floodlight tower** | 3×3×7 | Base `smooth_stone` 3×3 y0 + `stone_brick_slab[type=top]` corners · pole `polished_blackstone_wall` y1–y4 · head y5–y6: `deepslate_tiles` 3×2×1 housing, front face `sea_lantern` ×2 (or `pearlescent_froglight[axis=z]`), hood `iron_trapdoor[facing=south,half=top,open=false]` above, side `iron_bars` cage · `chain[axis=y]` cable + `lever[face=floor]` at base. |
| **Watchtower** | 5×5×12 | Legs `spruce_log[axis=y]` at 4 corners y0–y3 · platform y4: `spruce_planks` 5×5 with `spruce_trapdoor[half=top,open=false]` hatch · rail `oak_fence` on edges with `spruce_fence_gate[facing=…]` · parapet `smooth_sandstone_slab[type=bottom]` on south edge · roof y8: `spruce_stairs[half=top,facing=…]` pyramid + `spruce_slab` cap · `lantern[hanging=true]` under roof corners · `ladder[facing=…]` up one leg. |
| **Generator** | 3×2×2 | y0: `blast_furnace[facing=south]` + `smoker[facing=south]` + `cauldron` (fuel drum) · y1: `copper_block` (or `waxed_exposed_copper`) over the machines, `hopper[facing=down]` exhaust · side: `lever[face=wall,facing=…]`, `copper_bulb[lit=true]` (or `shroomlight` behind `iron_bars`) indicator · `chain[axis=x]` conduit into wall · `iron_bars` cage around. |
| **Radio mast** | 1×1×12 | `polished_andesite` base · `iron_bars` column y1–y10 (connects vertically) with `chain[axis=x]` cross-arms at y5 and y8 + `iron_bars` tips · y10 `sea_lantern` beacon · top `lightning_rod[facing=up]` · mid `daylight_detector` panel as dish. |
| **First-aid station** | 3×1×3 | Wall: 3×3 `smooth_quartz` panel with `red_concrete` cross (center + N/S/E/W = 5 blocks) · below: two `iron_trapdoor[facing=south,half=top,open=false]` cabinet doors · side `white_bed[facing=…]` cot (foot+head) · `brewing_stand` on `smooth_quartz_slab[type=top]`. |
| **Tent & cot** | 3×3×3 | Poles `spruce_fence` at 4 corners y0–y1 · ridge y2: `white_wool` ×3 along X · slopes y2: `white_wool_stairs[facing=north/south,half=top]` · camo variant `green_wool`/`dried_kelp_block`/`moss_carpet` · inside: `light_gray_bed[facing=…]` (foot+head), `barrel[axis=y]` nightstand. |
| **Campfire mess** | 3×3×2 | Center `campfire[facing=…,lit=true,signal_fire=false]` (or `soul_campfire`) · ring `stone_bricks` + `cracked_stone_bricks` + `cobbled_deepslate` · seats `hay_block[axis=x]` or `stripped_spruce_log[axis=x]` at 2 sides · `chain[axis=y]` + `lantern[hanging=true]` overhead. |
| **Checkpoint gate** | 5×2×4 | Posts `stone_bricks` 1×2 y0–y2 on `chiseled_stone_bricks` base, `polished_blackstone_bricks` cap + `redstone_lamp`→`copper_bulb[lit=true]` warning light · gate leaves `iron_bars` 2 wide × 2 high (closed) or open against posts · boom arm y1: `iron_bars` ×3 + `red_concrete` tip, winch `chain[axis=y]` + `lever[face=wall]` · threshold `deepslate_tiles` with `yellow_concrete`/`black_concrete` chevrons · side booth 2×2: `smooth_stone` + `iron_trapdoor[facing=…]` shutter window. |
| **Turret nest** | 3×3×2 | Ring: `smooth_sandstone_slab[type=bottom]` + `smooth_sandstone` alternating, 1 high, open on firing side · mount `polished_blackstone_wall` center · gun `chipped_anvil[facing=south]` on mount + `iron_bars` barrel ×2 at y2 + `iron_trapdoor[facing=south,half=top,open=false]` shield plate · side `observer[facing=south]` sensor, `copper_bulb[lit=true]` lamp. |
| **Helipad** | 9×9×1 | Disc r=4 `black_concrete`, ring r=4 `yellow_concrete`, `white_concrete` "H" (2 bars ×3 + crossbar) · cardinal edge `sea_lantern` lights · curb `polished_andesite_slab[type=bottom]`. Flush with floor (y0) or raised 1. |
| **Supply cache / shop-core shell** | 3×3×4 | Plinth `polished_blackstone_bricks` 3×3 y0 with `chiseled_polished_blackstone` corners · 4 corner posts `polished_blackstone_wall` y1–y2 · cage sides `iron_bars` / `waxed_oxidized_copper_grate` (leave core block visible at center y1) · roof `waxed_weathered_cut_copper_slab[type=top]` + `sea_lantern` beacon · `barrel[axis=y]` + `note_block` crates stacked at base. |

### Warehouse / industrial

| Prop | Footprint | Blocks & block states |
|---|---|---|
| **Pallet rack bay** | 3×1×5 | Uprights (0,z) & (2,z): `polished_andesite_wall` y0–y4 · deck levels y1 & y3: `spruce_trapdoor[facing=north,half=top,open=false]` ×3 (or `spruce_slab[type=top]`) with `iron_bars` beam line at the front · loads on y0/y2/y4: `barrel[axis=y]`, `note_block`, `dried_kelp_block`, `spruce_planks` + lid `spruce_trapdoor[half=bottom]`. Leave 1–2 slots empty/askew. |
| **Crate barricade** | 3×1×3 | Pyramid: y0 `note_block` ×3 + `barrel[axis=y]` ends · y1 center `note_block`, sides `spruce_trapdoor[facing=south,half=bottom,open=false]` lids · top `smooth_sandstone_slab[type=bottom]` · fill gaps with `smooth_sandstone` bags. |
| **Oil drum cluster** | 3×2×2 | Drums: `cauldron` (open), `water_cauldron[level=3]` (rain-filled), `lava_cauldron` (glowing hazard), `barrel[axis=y]` (wooden) · hazard drum: `lava_cauldron` or `yellow_concrete` cube capped with `smooth_stone_slab[type=top]` · stack one on `smooth_stone_slab` · `hopper[facing=north]` tipped drum · `cobweb` + `dead_bush` in corners. |
| **Forklift** | 2×3×3 | Chassis y0: `yellow_concrete` 2×2×2 + `black_concrete` counterweight rear · seat `black_wool` + `smooth_stone_slab[type=top]` roof on 4 `iron_bars` posts · mast front: 2× `iron_bars` y0–y2 + `chain[axis=y]` lift · forks `smooth_stone_slab[type=top]` ×2 protruding · wheels hinted by `black_concrete` floor corners. |
| **Broken skylight** | 5×5 (in roof) | Frame `deepslate_tiles` border · mullions `iron_bars` grid at roofY · glass `light_blue_stained_glass` / `glass_pane` with 35% air holes (low-frequency) · one bent panel `iron_trapdoor[half=top,open=true]` · `cobweb` + `pale_hanging_moss` hanging · `sea_lantern` at roofY+1 hidden above opening for a light shaft. |
| **Pendant lamp** | 1×1×3 | `chain[axis=y]` y-1, `chain[axis=y]` y-2, `lantern[hanging=true]` y-3 · high-bay variant: `chain[axis=y]` + `iron_trapdoor[facing=north,half=top,open=false]` shade + `end_rod[facing=down]` tube · rusty variant `weathered_copper_chain` + `oxidized_copper_lantern[hanging=true]` (verify). |
| **Chain hoist** | 1×1×5 | `hopper[facing=down]` motor under roof beam · `chain[axis=y]` ×3 · `tripwire_hook[facing=north,attached=false]` hook · optional load: `anvil[facing=north]` or `barrel[axis=y]` hanging 1 block above floor. |
| **Wall fan** | 3×3×1 | Ring `polished_blackstone_wall` / `deepslate_tile_wall` 3×3 (or `iron_bars` frame) · hub `iron_block` · 4 blades `iron_trapdoor[facing=south,half=top,open=true]` at N/E/S/W of hub · guard `iron_bars` in front · `observer[facing=south]` control box. |
| **Loading dock bay** | 5×3×4 | Platform y0–y1: `smooth_stone` top, `stone_bricks` face, edge `stone_brick_stairs[facing=south,half=bottom]` · bumpers `black_concrete` · shutter 4×3: `light_gray_concrete` header, door `waxed_weathered_cut_copper` panels with `iron_bars` ribs, one `iron_trapdoor[half=top,open=true]` askew · side `chain[axis=y]` pulls · hazard chevrons `yellow_concrete`/`black_concrete` on dock edge · staged `note_block` crates + `cauldron` drum. |
| **Rust wall panel** | 4×1×5 | Sheet: `waxed_exposed_cut_copper` / `waxed_weathered_cut_copper` mix · rib column every 2–3: `waxed_exposed_copper_grate` or `iron_bars` · bottom row `waxed_oxidized_cut_copper` (leak) · rust streaks `raw_iron_block` under sills/joints · patch `waxed_oxidized_copper_grate` (teal holes) · steel H-beam posts `polished_andesite_wall` every 6–8, `oak_button` as rivets. |
| **Chain-link partition** | 5×1×3 | Posts `polished_andesite_wall` y0–y2 every 4–5 · mesh `iron_bars` y0–y2 (two rows) · gate `iron_bars` 2 wide with `lever[face=wall]` · torn section: drop 2–3 `iron_bars` for air, add `cobweb` · top strand `chain[axis=x]`. |

---

## 5. Zombie-Apocalypse Defense Layout (reads visually, top-down)

**Lobby compound — rings, south → north:**
1. **Outer warning line** (6–10 blocks out): `gravel`/`coarse_dirt` scarred apron, Czech hedgehogs (`polished_blackstone_wall` + `iron_bars` cross), barbed-wire fence modules with 2–3 deliberate breaches, wrecked car/truck silhouette (`gray_concrete` + `black_concrete` + `iron_trapdoor` windows).
2. **Outer barricade**: jersey barriers set at 15–25° angles + sandbag clusters + crate stacks, leaving one obvious **funnel** toward the gate. Gaps = kill zone entry.
3. **Kill zone (clear 8–12 blocks)**: flat `stone`/`andesite`/`gravel` mix, scattered `cobweb`, nothing tall to hide behind; lit by 2–4 floodlight towers so the danger reads bright.
4. **Inner wall**: 6–8 high, 2–3 thick; `cobbled_deepslate`/`deepslate_tiles` base 2 rows → `stone_bricks` mix → `chiseled_stone_bricks` cap; buttresses every 7; firing slits (1-block gap at y3, `stone_brick_slab[type=top]` sill, `iron_bars` optional); overhanging walkway on `stone_brick_stairs[half=top]` brackets with `stone_brick_slab` parapet.
5. **Gate checkpoint**: 5-wide opening, twin towers, boom barrier, hazard-striped threshold, sign band.
6. **Inner yard**: tents (in rows, not scattered), campfire mess, generator + cable run (`chain[axis=…]` at y2–3 along walls), med station, ammo crates at each firing step, helipad, command post with radio mast — **each is a 3–5 prop "station"**, separated by 6–10 blocks of walkway and clutter.
7. **Fallback ring**: second sandbag/barrier line around the command post + supply cache, 1 block lower, lit warmer — "last stand" reads instantly.
8. **Corners**: watchtowers at 2–4 corners; flag/antenna on the tallest point.

**Warehouse north base (inside the 96×160 hall, gate at south +Z):**
- **Forward barricade** 6–8 blocks south of the platform: crate barricade + jersey barriers staggered to form a shallow V (kill pocket fed by the 6-wide aisle), 1 gap on each flank.
- **Firing line**: platform edge = sandbag parapet with **3 firing bays** (1-block gaps every 3–4), `smooth_sandstone_slab[type=bottom]` upper row, ammo crate + `lantern` at each bay, 2 floodlights on the platform corners aimed down-aisle (`sea_lantern` + `iron_trapdoor` hood).
- **Platform** (raise to 13×13, 2 high): `deepslate_tiles` face, `polished_andesite` top with `black_concrete` edge stripe, wide central `polished_andesite_stairs[facing=south]` steps flanked by `polished_blackstone_wall` newel posts with `copper_bulb[lit=true]` caps.
- **Core = supply cache** on `polished_blackstone_bricks` plinth, caged in `iron_bars` + `waxed_oxidized_copper_grate`, beacon `sea_lantern`, flanked by generator (west) and med station (east).
- **Turret nests** at the two south platform corners (anvil gun + iron-bar barrel pointing down the aisle).
- **Side wings**: chain-link partitions from platform sides to the hall walls, with a sandbag fallback arc behind them.
- **Ceiling drama**: roof trusses (`polished_andesite` chords + `iron_bars` web + `raw_iron_block` gussets) every 12 blocks, 2–3 broken skylights over the aisle (light shafts), pendant lamps between, duct run down one side, hanging chain hoists over the racks.

---

## 6. Common Mistakes in Code-Built Structures (and fixes)

1. **One block per surface** → apply §1 ratios and a seeded low-frequency mix on every visible surface (floor, walls, roof, platform).
2. **White-noise texturing** → cluster via value noise + height gradient; clamp rare-block clumps to ≤2 adjacent; re-roll if a 2×2 rare clump appears.
3. **Perfect mirror symmetry** → mirror only structure; randomize prop variants/rotations/loot gaps per station with a seeded RNG.
4. **Everything on the integer grid** → slabs/trapdoors/walls/chains/buttons for half- and quarter-steps; recess windows 1; overhang roofs 1.
5. **Flush wall-to-roof and wall-to-floor joints** → always add plinth band, cornice and overhang.
6. **Uniform light grid / torch spam** → pools of light, dark corners, focal highlights, hidden sources behind grates/trapdoors.
7. **Block entities and stateful blocks treated as plain blocks** → avoid signs/banners/pots/chests-with-loot unless the plugin fills them; beds and doors need **both halves** with matching `facing`; never use `redstone_lamp[lit=true]`, `furnace[lit=true]`, or `tnt`; campfires are fine (`lit=true` default, `signal_fire` optional).
8. **Unwaxed copper / gravity blocks / fluids** → copper oxidizes over time (use `waxed_*` to freeze the gradient); never `sand`/`gravel`/`concrete_powder` (fall on update); avoid water/lava (flow, lighting updates, grief).
9. **Forgetting neighbor updates** → fences, walls, `iron_bars`, panes, `copper_bars` stay unconnected if placed with `setType(m, false)` and never updated; stairs won't shape corners. Do a **second physics pass** over placed connectables (`block.setBlockData(block.getBlockData(), true)`), or set `MultipleFacing` states manually.
10. **Default block states used blindly** → `lantern` defaults to `hanging=false`; trapdoors default closed/bottom; stairs default `facing=north, half=bottom`; logs/pillars default `axis=y` (horizontal beams need `axis=x/z`); chains default `axis=y`; slabs default `type=bottom`; `wall_sign`/wall torches etc. need `facing`.
11. **Non-deterministic generation** → no `Math.random()`/unseeded `Random`, no hash-set iteration order; seed noise by world coordinates so regeneration is identical.
12. **Over-writing air / huge loops** → only write non-air cells; batch per chunk; ~380k cells (96×160×25) is fine if air is skipped.

---

## 7. Generator API Implications (current `MapStarter.BlockWriter`)

Current interface only has `set(x,y,z,Material)` and `stairs(x,y,z,Material,BlockFace)`. The redesign needs:

```java
void set(int x, int y, int z, Material m, UnaryOperator<BlockData> edit); // createBlockData → edit → setBlockData(d, false)
// convenience: slab(Slab.Type), trapdoor(BlockFace, boolean open, boolean topHalf),
// lantern(boolean hanging), chain(Axis), pillar(Axis), facing(BlockFace), bed(BlockFace, boolean head),
// fenceGate(BlockFace, boolean open), door(BlockFace, boolean hingeRight, boolean upper)
```

- Apply with `setBlockData(data, false)` during layout; then one **physics pass** (`setBlockData(block.getBlockData(), true)`) over connectable/stairs cells only.
- Keep a `Palette` helper: `Material pick(int x,int y,int z)` using `(primary, secondary, variant, accent)` weights + seeded value noise + height bias; one helper per family (wall/floor/rust) so every map reuses the same ratios.
- Key `BlockData` interfaces: `Stairs` (facing/half/shape), `Slab` (type), `TrapDoor` (facing/half/open), `Door`, `Bed`, `Lantern` (hanging), `Chain` (axis), `RotatedPillarBlock` (axis), `MultipleFacing` (fence/wall/bars/pane), `Directional` (furnace/observer/hopper/anvil/grindstone/campfire/ladder/lectern), `Lightable`/`Campfire` (lit, signal_fire), `Lever` (face/facing), `TripWireHook` (facing/attached).

---

## 8. Source Notes

- minecraft.net — *Make Your Houses Better* (Avomance tips: depth/overhangs, texture mixes, detail blocks, exterior).
- minecraft.pl wall-texturing guide & minecraftmaps.com wall pattern generator (20–30% variant mix, 15% cap on strong-pattern blocks, ≥3 rows per gradient band, 4 blocks max per mix).
- oreate.ai castle-wall guide (3-thick walls, pillars every 5/7/9, recessed infill, string courses, lanterns on chains under overhangs).
- eathealthy365 andesite guides (stone-brick 60–70 / andesite 20–30 / cracked 5–10 / cobble <5; 3:1:1 weathered gradient).
- Minecraft 1.21.9 "Copper Age" changelog + Hypixel review (copper chains, lanterns, bars, torches, waxed variants) — confirm exact Material names in Paper 26.3.
- Tripwire-hook placement rules (solid opaque mount, ≤40 blocks, hooks face each other) for barbed-wire accents.
