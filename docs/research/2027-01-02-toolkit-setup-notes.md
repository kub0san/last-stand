# Toolkit Setup Notes — Local Reference Kit for AI Minecraft Building Tools

Date: 2027-01-02 · Author: hands-on setup pass (general-purpose teammate)
Scope: clone the guide-recommended building tools into a local reference kit, find out what actually
runs on this Windows machine, and flag anything reusable for Last Stand's preview/validation workflow.
Nothing in `C:\Projects\last-stand` was modified except this file. No Minecraft servers were started,
nothing was installed system-wide.

Machine: Windows 11, Git Bash · Python 3.13.14 · Node 22.23.4 · Java 25.0.5 (Zulu) · Gradle 9.8.2 ·
installed Minecraft client jars: 1.21.11, 26.3, 26.4, 26.4.1 (in `%APPDATA%\.minecraft\versions`).

---

## 1. Cloned repositories

All six cloned with `git clone --depth 1` into `C:\Tools\mc-build-kit\`. Every repo cloned successfully.

| Folder (under `C:\Tools\mc-build-kit\`) | Language / stack | What it is | MC / Paper target | Runnable on Windows? | License |
|---|---|---|---|---|---|
| `minecraft-builder-mcp` (emil28092005) | Java 25 (Maven) + Node 22 bridge + Fabric camera mod | Paper plugin + editing core + MCP/ACP bridge + Fabric spectator camera mod. Strict Sponge v2 `.schem` subset codec, checked apply/undo/journal, terrain recipes, layout/survey scripts | Paper **26.2** only, verified on Linux x64 | **No** (not as-is). Build needs Maven + JDK 25 (not installed; `mvnw` bootstraps a pinned JDK+Maven cache, heavy). Helper scripts `scripts/terrain.py`, `layout.py`, `foundation-survey.py` import `fcntl` → Unix-only, and need the plugin running | none (no LICENSE file) |
| `minecraft-builder-mcp-alt` (3-03) | Python 3.10+ (numpy, Pillow, stdlib only) | MCP server (stdio) that drives a local server over RCON; world-file reader; **textured isometric renderer**; ASCII-layer `build_layers`; map generator for bundled Sky Gardens map | MC Java **26.x** (bundled map for 26.3) | **Yes** — unit tests pass, renderer tested | MIT |
| `minecraft-build-design` (yimeng-YM) | Python 3.10+ (numpy, Pillow) + single-file HTML/WebGL viewer | Agent Skill + `mcbuild` toolkit (`scripts/mcb.py`): terrain/site reading, code-designed builds, `.litematic`/`.schem`/`.nbt` export & read, rules pass, acceptance verification (supports, lighting, walkability), materials CSV, **offline 3D preview HTML**, PNG drawings | Bundled block data **1.21.11**; target-version flag for 1.20.1–1.21.10; newer versions load via Litematica conversion | **Yes** — full offline pipeline verified | MIT |
| `minecraft-builder-skill` (wzhaoMS) | Node 22 (ESM; mineflayer, prismarine-nbt, minecraft-data) | Agent Skill + `mcb` CLI: ASCII-layer JSON blueprints, JS DSL, 24 generators, **preview PNG sheet** (iso/top/elevations), lint/validate, export `.schem`/`.litematic`/`.nbt`/`.mcfunction`/datapack, greedy `/fill` planner, live build/verify/undo via bot or RCON, `mcb mcp` | Node 22+; mineflayer bot 1.8–26.1, RCON any version; block data defaults 1.21.11 | **Yes** (offline commands verified; live build needs a server, not tested) | package.json says ISC; **no LICENSE file** |
| `MineAgent` (TicoCh1) | Java 21, Fabric 0.19.2 (Gradle/Loom) | Fabric client+server mod: WorldEdit-style edit core, built-in AI host loop, HTTP MCP endpoint (41 tools), browser Web UI, GPU depth/section captures, palette search, structure tracing, Python scripting | MC **1.21.10 Fabric only** — cannot run on Paper 26.3 | **No** (Fabric mod; Loom build not attempted). Pure-Java classes and data files are readable/reusable | GPLv3 |
| `aibuild` (Nitro70) | Java 25, Fabric (Gradle/Loom) | Fabric mod `/aibuild` (direct or `/setblock`+`/fill` commands mode), HTTP MCP server on `127.0.0.1:25586`, control port, multi-provider LLM clients. **`core` module is pure Java (no Minecraft imports)** | MC **26.3** Fabric (client mod or server mod); not a Paper plugin | **Partly**: `core` module unit tests pass standalone with system Gradle + JDK 25. The Fabric mod itself was not built | MIT |

Clone commits (shallow): builder-mcp `0fc4b15` (2026-09-21) · builder-mcp-alt `9bc11ff` (2026-11-05) ·
build-design `a7bf40c` (2026-12-24) · builder-skill `b389252` (2026-10-17) · MineAgent `ccf507a` (2026-11-30) ·
aibuild `46ba281` (2026-11-27).

---

## 2. What was installed (all inside `C:\Tools\mc-build-kit\`)

| What | Where | Details |
|---|---|---|
| Python venv | `C:\Tools\mc-build-kit\.venv` (~105 MB) | `numpy 2.6.0`, `Pillow 13.0.0`, `pytest 9.2.0`. Created from `python -m venv`; nothing global. Optional extras (zstandard, scipy, playwright, edge-tts) were **not** installed |
| Node deps for builder-skill | `C:\Tools\mc-build-kit\minecraft-builder-skill\node_modules` (94 packages, ~466 MB with repo) | `npm install --no-audit --no-fund` inside the cloned tool dir |
| aibuild `core` build output | `C:\Tools\mc-build-kit\aibuild\core\build`, `aibuild\core\.gradle` | `gradle test -Pgson_version=2.14.0 -Pjunit_version=5.11.4 --no-daemon` run from `aibuild/core` (system Gradle 9.8.2 + JDK 25; pulled gson/junit from Maven Central into the Gradle cache) |
| Scratch / demo outputs | `C:\Tools\mc-build-kit\_scratch\demo` (build-design demo project), `_scratch\alt_isorender_test.png` | Safe to delete; useful as a working example |

Side effects outside the kit folder: build-design's `doctor`/`selftest` touched `%USERPROFILE%\.mcbuild`
(profile dir; reported empty), and Gradle populated its normal user cache. No registry/PATH/system changes.

Reproduce:
```bash
PY=/c/Tools/mc-build-kit/.venv/Scripts/python.exe
cd /c/Tools/mc-build-kit/minecraft-build-design && $PY scripts/mcb.py doctor --brief && $PY scripts/mcb.py selftest
$PY scripts/mcb.py -p "C:/Tools/mc-build-kit/_scratch/demo" all --no-shots
cd /c/Tools/mc-build-kit/minecraft-builder-skill && node bin/mcb.js preview examples/blueprints/cottage.json -o out/cottage.png
node bin/mcb.js validate examples/blueprints/cottage.json && npm test
cd /c/Tools/mc-build-kit/minecraft-builder-mcp-alt && $PY -m pytest tests -q
```

---

## 3. What was verified to work

### minecraft-build-design (`mcbuild`) — fully working offline on Windows
- `mcb.py doctor --brief`: `[ok] design / export / verify (numpy 2.6.0, Pillow 13.0.0)`, `[ok] textured previews`
  (found the 1.21.11 client jar at `%APPDATA%\.minecraft\versions\1.21.11\1.21.11.jar`), `[ok] game folders` (3 found).
  Missing optional extras: Playwright screenshots, zstandard/Voxy, Litematica in-game test, edge-tts/scipy video.
- `mcb.py selftest`: **PASSED 7/7** — bundled block data, grass/soil rules, `.litematic`+`.schem` export,
  starter project (zh + en) with verify PASS, world writer+reader round-trip, F3 camera parsing.
- Full pipeline on the starter project (`_scratch/demo`, source `none`): `design → export → verify → materials → preview → release`
  all succeeded. Output in `_scratch/demo/release/`: `DemoCottage-1.21.11.litematic` (1.3 KB, 407 blocks),
  `Demo Cottage-preview.html` (927 KB, self-contained WebGL 2 page, textured from the local client jar, 36 atlas tiles,
  10 camera views), `materials.csv`, `README.md`. Also `artifacts/drawings/*.png`, `verification.json`, `design.npz`.
- Preview HTML is written to `artifacts/preview/index.html` (+ `scene.js`, `page.js`, `views.json`); the release copy
  is a single inlined HTML. Not opened in a browser here (WebGL page); it is the same page the project's CI/selftest produces.

### minecraft-builder-skill (`mcb`) — working offline on Windows
- `node bin/mcb.js doctor`: node ✓, deps ✓; only complaint is "no server" (expected).
- `mcb preview examples/blueprints/cottage.json -o out/cottage.png` → 946×794 PNG sheet: iso view + top view (north up)
  + south/east elevations, flat-shaded block colours, compass and dimensions. Good enough for quick visual diffs.
- `mcb validate` → "500 blocks, all block states valid for Minecraft 1.21.11".
- `mcb export` → `.schem` (565 B), `.litematic` (966 B), `.nbt` (1.8 KB) all written without a server.
- `mcb generators` lists 24 generators (house, castle, tower, bridge, road, fountain, tree, pixelart, text, city…).
- `npm test`: **295 tests, 295 pass, 0 fail** (~14 s, no server needed).

### minecraft-builder-mcp-alt — Python parts working
- `pytest tests -q`: **14 passed** (NBT round-trip, fill splitting, world reader on the bundled Sky Gardens map).
- `isorender.render(ids, palette, a=12)` tested on a synthetic 7×6×7 voxel array: produced a textured isometric PNG
  (`_scratch/alt_isorender_test.png`, 192×180) using textures read from the installed 26.4.1 client jar (auto-detected
  newest installed version). Simplified block models (stairs render as flat cubes), but genuinely textured.

### aibuild — `core` module working
- `gradle test` in `aibuild/core` (standalone, system Gradle 9.8.2, JDK 25): **131 tests in 11 suites, 0 failures**
  (plan parsing/validation, placement ordering, command batching, rotation, scene description, MCP server, LLM clients).
- Fabric mod build not attempted (Loom would download Minecraft/Fabric; `gradle.properties` points at a
  `D:/tools/jdk25/...` toolchain that does not exist on this machine).

### Not runnable / not attempted
- `minecraft-builder-mcp` (emil): Maven build not attempted (wrapper downloads a pinned JDK 25 + Maven 3.9.11);
  helper scripts are Unix-only (`fcntl`); bridge needs `npm install` + Codex sign-in; plugin targets Paper 26.2.
- `MineAgent`: Fabric/Loom build not attempted (MC 1.21.10 Fabric, wrong loader and version for our Paper 26.3).

### Cross-tool interop check (works both ways)
- build-design `schematic.read_any` read builder-skill's `cottage.schem` (1089 cells), `cottage.litematic` (1089 cells)
  and its own `.litematic` (2640 cells).
- builder-skill `mcb info` read build-design's `DemoCottage-1.21.11.litematic` correctly: 16×11×15, 407 blocks,
  33 block types with full block states.

---

## 4. Reusable pieces for Last Stand

### Schematic readers / writers
| Piece | Path | Notes |
|---|---|---|
| Python codec (read+write) | `minecraft-build-design/scripts/mcbuild/schematic.py` | `export_litematic`, `read_litematic`, `litematic_cells`, `write_schem`, `read_schem`, `read_structure`, `read_any`. Pure Python + numpy. Litematic write/read, Sponge `.schem` v3 write/read, vanilla `.nbt` read. Handles multi-region packing, tile entities |
| JS codec (read+write) | `minecraft-builder-skill/src/io/formats/` (`litematic.js`, `sponge.js`, `structure-nbt.js`, `nbt-util.js`, `legacy.js`) via `src/io/blueprint.js` | Reads `.schem`, `.schematic`, `.nbt`, `.litematic`; writes `.schem`, `.litematic`, `.nbt`, `.mcfunction`, datapack |
| Java codec (write/read, strict) | `minecraft-builder-mcp/paper-plugin/src/main/java/io/github/minecraftbuilder/paper/SchematicAssets.java` | Dependency-free Sponge v2 subset: gzip, big-endian NBT, palette varints; max 4096 blocks; rejects entities/block-entities. Good reference for strictness, not needed as code |
| NBT / region reader | `minecraft-builder-mcp-alt/mcp_minecraft/nbt.py`, `mc.py` (`WorldReader`) | Pure-Python NBT + `.mca` region reading; reads blocks directly from world files |

### Preview / renderers
| Piece | Path | Output |
|---|---|---|
| **Offline 3D preview page** | `minecraft-build-design/scripts/mcbuild/preview.py` + `web/{index.html,main.js,viewer.bundle.js,packs.js,sunlight.js}` | Single HTML, WebGL 2: orbit, floor cutaways, day/night + soft shadows, materials list, screenshot comparison, local texture/shader pack import. Uses vanilla models/textures from the local client jar; falls back to map-coloured shapes without one |
| **PNG contact sheet** | `minecraft-builder-skill/src/render/{preview.js,colors.js,block-colors.json,font.js,png.js}` | One PNG: isometric + top + 4 elevations, `--cut <y>` floor plans, flat colours from `block-colors.json` (1.21.11) |
| Textured isometric PNG | `minecraft-builder-mcp-alt/mcp_minecraft/isorender.py` (`render(ids, palette, a=...)`) | PIL image from an int voxel array + palette; textures from client jar; simplified geometry |
| Plan drawings | `minecraft-build-design/scripts/mcbuild/maps.py` / `mcb draw` | Top-down and elevation PNGs |

### Block palette / colour data
- `minecraft-build-design/scripts/mcbuild/data/1.21.11/`: `blocks.json.gz` (block states + properties), `facts.json.gz`
  (per-block facts: shapes, support, light, collision…), `items.json.gz`, `registries.json.gz`, `tags.json.gz`, `meta.json`.
- `minecraft-builder-skill/src/render/block-colors.json`: average top/side colours for 1.21.11 blocks; plus
  `minecraft-data` npm package in `node_modules` (multi-version block registry).
- `MineAgent/docs/minecraft_block_color_palette.csv` (and `src/main/resources/data/mineagent/block_material_analysis.json`):
  1168 block types with average colour RGB/hex, alpha coverage, model category, geometry family, support class,
  face colour summary, tint policy, material tags — the richest palette/geometry table found. 1.21.10 data.

### Validation / quality-check logic
- `minecraft-build-design/scripts/mcbuild/verify.py` (+ `rules.py`, `light.py`, `rotate.py`): independent bit-unpack of
  the written schematic, palette-state validation against the game version, design-vs-export cell equality,
  connections (stairs/pane/fence/wall shapes), door/bed/double-plant pairs, leaf decay, block support, gravity blocks,
  fluid containment, overwriting player builds, floating parts, spawn-proof block-light check, player BFS walkability
  with real collision boxes. Closest thing to a ready-made acceptance test for generated builds.
- `minecraft-builder-skill/src/core/lint.js` (+ `blockinfo.js`, `blockstate.js`, `structure.js`): block-state validation
  with typo suggestions, auto-completion of doors/beds/tall plants, support warnings, gravity warnings, renamed-block
  translation.
- `aibuild/core/src/main/java/dev/nitro/aibuild/core/`: `validate/PlanValidator.java`, `order/PlacementOrderer.java`
  (bottom-up, support-first pass ordering), `scene/{SceneDescriber,BoxMerger,SceneGrid}.java`, `transform/PlanRotation.java`.
  Pure Java, 131 passing tests — directly readable patterns for a Java generator.
- `minecraft-build-design/scripts/mcbuild/schematic.py::plan_regions`: splits a design into Litematica sub-regions.

### Blueprint / ASCII-layer formats
- `minecraft-builder-skill/docs/blueprint-format.md` + `src/io/blueprint.js`: JSON blueprint with palette + ASCII layers /
  fills / blocks / generator / parts; JS/MJS parametric blueprints; orientation rules (front = south, y=0 above ground).
- `minecraft-builder-skill/examples/blueprints/cottage.json`, `watchtower.mjs`, `examples/scenes/gt-campus.mjs`.
- `minecraft-builder-mcp-alt/mcp_minecraft/mc.py::layers_to_array` + `build_layers` tool: ASCII layers + legend → voxel array.
- `minecraft-build-design/references/api.md`, `design-guide.md`, `style.md`, `pitfalls.md`: design guidance and the
  `Build`/`Frame`/`shapes`/`nature` Python API for writing `design.py`.

### Agent skills / MCP / docs worth reading
- `minecraft-build-design/SKILL.md` + `references/` (workflow, design guide, style, pitfalls, API).
- `minecraft-builder-skill/SKILL.md` + `docs/{building-guide,generators,troubleshooting}.md`.
- `minecraft-builder-mcp/docs/{TERRAFORMING,DECORATION,MATERIALS,DESIGN}.md` — terrain recipes, placement rules.
- `MineAgent/docs/block-color-analysis.md`, `minecraft-camera-capture-strategies-analysis.md`, `mcp-tool-inventory.md`.

---

## 5. Caveats

- **Block-data version**: both Python and Node toolkits bundle **1.21.11** block data, while Last Stand runs Paper **26.3**.
  The tool READMEs note renames in newer versions (`chain` → `iron_chain`, gamerule renames in 1.21.9/1.21.11); 26.x
  may have more. Use these tools for structure/preview/design checks, but treat 26.3 block-state validity as needing
  confirmation against the 26.3 registry (e.g. `mcb validate --version` if supported, or the server itself).
- **Licensing**: `minecraft-builder-skill` has no LICENSE file (package.json says ISC) and `minecraft-builder-mcp`
  (emil) has no license at all → use as local reference/helpers, do not copy code into the Last Stand repo.
  build-design (MIT), builder-mcp-alt (MIT), aibuild (MIT) are permissive; MineAgent is GPLv3 (reference only).
- **Runtime mismatch**: none of these are Paper 26.3 plugins. MineAgent (Fabric 1.21.10) and aibuild (Fabric 26.3)
  cannot run on Paper; emil's plugin is Paper 26.2 Linux-only prototype. They are design references only.
- build-design `preview` HTML needs a WebGL 2 browser; headless screenshots need Playwright (not installed).
- `_scratch/`, `.venv/`, `out/` and `node_modules/` are local-only under `C:\Tools\mc-build-kit`; nothing here is
  referenced by the Last Stand build.

---

## 6. Recommendation for our preview / validation workflow

1. **Primary preview: `minecraft-build-design` (`mcbuild`) 3D preview HTML.** It already works end-to-end on this
   machine, renders the design with real textures from the installed client jar, and is a single portable HTML file
   that can be opened by reviewers or attached to a report. Export the generator's output as a `.litematic` (or feed
   a design script) and run `export → preview`. For a paper-Paper-26.3 world, verify block ids separately.
2. **Primary validation: `mcbuild verify` + `mcbuild rules`**, complemented by `minecraft-builder-skill`'s
   `mcb validate`/`lint` (typo suggestions, two-block completion, support/gravity checks). Between them they cover
   support, connections, lighting, fluid containment, walkability and "does the file round-trip" checks.
   Read `verify.py` for check ideas even if we only run the CLI.
3. **Quick visual diffs during iteration: `minecraft-builder-skill`'s `mcb preview` PNG sheet** (fast, flat-shaded,
   iso + top + elevations, supports `--cut y`), or `builder-mcp-alt`'s `isorender.py` if we want a textured PNG from a
   raw voxel array in our own Python tooling.
4. **Cross-format bridge**: both toolkits read/write `.litematic`, `.schem` and `.nbt` and interoperate with each other
   (verified). If our Java generator emits a Sponge `.schem` or `.litematic`, both preview/validation paths can consume it.
5. **Skip for now**: emil's Paper plugin/bridge/camera (Linux prototype, Paper 26.2, unlicensed), MineAgent (Fabric
   1.21.10, GPLv3), aibuild's Fabric mod (reference its pure-Java `core` patterns only if we want placement ordering /
   plan-validation logic in our generator). `builder-mcp-alt`'s MCP server needs a live server and is not needed for
   offline previews.
