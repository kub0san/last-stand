# External AI Building Tools — Research Report

Date: 2027-01-02 · Author: research pass for Last Stand (Paper 26.3, Java 25)
Scope: evaluate the guide's recommended external AI-building tools as **design / preview / validation aids** only.
Last Stand's deliverable is an in-plugin deterministic Java world generator, so nothing below becomes a runtime dependency.

## Summary table

| # | Project | What it actually is | Stack | MC / Paper fit (as of 2027-01-02) | License | Activity | Verdict |
|---|---------|---------------------|-------|-----------------------------------|---------|----------|---------|
| 1a | emil28092005/minecraft-builder-mcp | Paper plugin + editing core + MCP/ACP bridge + Fabric camera mod | Java 25, Node 22, Fabric | Verified only on **Paper 26.2**, Linux x64; scope = 1 owner/1 world, 4096 blocks/plan | **None** (no LICENSE file) | Sep 2026, 1 star, prototype | Reference only |
| 1b | 3-03/minecraft-builder-mcp | Python MCP server: RCON + world-file reader + isometric renderer + ASCII layers | Python 3.10+ (numpy, Pillow) | Minecraft Java **26.x**, bundled map for **26.3** | MIT (README; GitHub API says "Other") | Nov 2026, 3 stars | **Clone for reference** |
| 2 | yimeng-YM/minecraft-build-design | Agent Skill + `mcbuild` Python toolkit: terrain read, `.litematic`, 3D preview, materials | Python 3.10+ | Block data bundled for **1.21.11**; newer versions load via Litematica conversion | MIT | Dec 2026, 32 stars, CI on Windows | **Install as design aid** |
| 3 | wzhaoMS/minecraft-builder-skill | `mcb` CLI: 24 generators, blueprints, preview, build/verify/undo, MCP mode | Node 22 (mineflayer, prismarine-nbt) | Mineflayer bot 1.8–**26.1**; RCON any version; local Paper 1.21.11 | **None** (API license: null) | Oct 2026, 23 stars | Reference only (unlicensed) |
| 4 | TicoCh1/MineAgent | WorldEdit-style Fabric mod + AI host + MCP + browser UI + Python exec | Java 21, Fabric 0.19.2 | **MC 1.21.10 Fabric only** — cannot run on Paper | GPLv3 | Nov 2026, 0 stars | Ignore as runtime; skim for ideas |
| 5 | Nitro70/aibuild | `/aibuild` AI build mod + local MCP server | Java 25, Fabric | **MC 26.3, Fabric** (server-side jar exists); not a Paper plugin | MIT | Nov 2026, 1 star | Reference only |
| 6 | FastAsyncWorldEdit | Async WorldEdit fork, 200+ commands, WE API | Java | **Supports Paper 26.3** (2.16.3 / 2.17.0) | GPL-3.0-only | Very active (2.17.0 today) | Optional dev-server validation tool |
| 7 | WorldEdit | In-game editor, commands/API/CraftScript | Java 25 | **Supports Paper 26.3** (7.4.6 stable, 7.4.7-beta for 26.4) | GPL-3.0-only | Very active | Optional dev-server validation tool |
| 8 | GDPC | Python client for the GDMC HTTP Interface mod | Python | Mod is **1.21.11** (Fabric/NeoForge) for GDMC 2026 — not 26.3 | MIT | Sep 2026 | Ignore (version + mod loader mismatch) |
| 9 | Mineflayer + minecraft-mcp-server | Bot library / MCP wrapper | JS/TS, Node | Mineflayer 1.8–**26.1**; MCP server states **1.21.11** | MIT / Apache-2.0 | Active / Apr 2026 | Ignore for building |
| 10 | Litematica + litemapy | Client schematic mod + Python `.litematic` reader/writer | Java / Python | Format is NBT + DataVersion; litemapy reads/writes | LGPL (mod) / GPL-3.0 (litemapy) | Active | Useful for preview/export pipeline |
| 11 | Amulet Core | Python library to read/write MC save formats offline | Python/C++ | Versions not listed on README; 26.3 unverified | Custom ("Other") | Active (Dec 2026) | Optional offline world inspector |
| 12 | Prismarine Viewer | Web 3D viewer for mineflayer bots/worlds | JS | Textures/models up to **1.21.4** | MIT | Oct 2026 | Ignore |
| 13 | Axiom | Fabric all-in-one world editor (client+server) | Java, Fabric | Supports **26.3** on Fabric; **not Paper** | ARR / commercial | 20 days ago | Ignore (license + Fabric) |
| 14 | GDMC competition | Annual settlement-generation contest | — | 2026 edition: **1.21.11** + GDMC-HTTP 1.8.4 | — | Annual | Ignore (reference reading only) |

## Reality check on guide claims

- **Paper 26.3 / Minecraft 26.x is real.** Paper "26.3" was posted 2026-09-26; our own `build.gradle.kts` compiles against `paper-api:26.3.build.277-stable` with Java 25. Paper 26.4 followed on 2026-12-10. Versioning is year-based (`26.x`); Paper now uses a descriptive version scheme instead of `-R0.1-SNAPSHOT`.
- **FAWE supports 26.3 on Paper.** Modrinth lists compatibility 26.4.x, 26.3, 26.2, 26.1.x, 1.21.x, 1.20.x; `2.16.3` (5 weeks ago) and `2.17.0` (today) both list 26.3/26.4 on Paper. The old `intellectualsites.github.io/download/fawe.html` page is an **archive** ("all builds shown here are unmaintained") — use Modrinth as source of truth.
- **WorldEdit supports 26.3.** Modrinth: `7.4.6` (Bukkit for 1.21.4–26.3, 11 weeks ago) and `7.4.7-beta-01` (1.21.4–26.4, 19 days ago). Java >= 25 required.
- **Mineflayer stops at 26.1.** README (v4.39.1, 2026-12-13): "Supports Minecraft 1.8 to 26.1" (latest listed: 26.1). It does **not** list 26.3. Mineflayer is a bot that places blocks one at a time, has no world-edit API, and pathfinding is a third-party plugin.
- **`GDPC-Dev/gdpc` is a dead URL (404).** The maintained repo is **avdstaaij/gdpc** (MIT). The companion mod `Niels-NTG/gdmc_http_interface` ships one jar for Fabric and NeoForge; latest release 1.8.4 targets **MC 1.21.11** (GDMC 2026). No 26.x build found.
- **`Moulberry/Axiom` GitHub URL is 404** (source not public). Axiom is distributed via Modrinth as a Fabric mod under an ARR/commercial license.

## 1. minecraft-builder-mcp (two different projects)

**a) emil28092005/minecraft-builder-mcp** — "Paper backend, MCP/ACP bridge, Fabric camera worker".
- Provides: bounded region reads; box/line/cylinder/repeated-element builds applied in checked slices with conflict detection, undo, crash journal; named parts; Sponge v2 `.schem` subset import/export; 19 MCP tools; `/ai` chat via a pinned `codex-acp` adapter; block catalog discovery from the running server; deterministic **terrain recipes** (hills, ridges, plateaus, dry basins/channels, terraces) with `terrain_preview` heightmaps and resumable `terrain_prepare` plans; relative terrain brushes (raise/lower/flatten/smooth).
- Stack: Java 25 Paper plugin + editing core, Node 22 bridge, Fabric camera mod for spectator screenshots.
- Compatibility: README "Verified environment: Linux x64, Minecraft/Paper **26.2**, Java 25, and Node.js 22.22.3+". Scope: one owner, one project, one world, **max 4096 blocks per plan**, loaded chunks only; `.schem` codec rejects block-entity payloads.
- License: **none declared** (GitHub API `license: null`) → all rights reserved; do not copy code.
- Activity: created 2026-09-12, last push 2026-09-21, 1 star. Early working prototype.
- Windows: build/setup scripts are bash/Python and only verified on Linux; would need porting.
- For us: the **terrain recipe + preview + checked-apply design** is the closest match to a deterministic in-plugin generator, but the code is unlicensed and targets 26.2. Read the docs (`docs/DESIGN.md`, `docs/TERRAFORMING.md`), do not copy.

**b) 3-03/minecraft-builder-mcp** — "ASCII-layer builder".
- Provides: MCP server that drives a local vanilla server over **RCON**: `fill` (auto-split, chunk-loading), `build_layers` (whole structure as ASCII layers + legend), `place_blocks` with block states, `clone`, `get_blocks`, `render` (textured isometric/top-down PNG), `player_info`, `world_import`/`world_export`, `datapack_write` + `/reload`. Bundled procedural map "Sky Gardens" built with the same `mapgen/` numpy code (`mc.place_array` batches runs into `/fill`).
- Stack: Python 3.10+, numpy + Pillow, no mods. Starts a server from the installed client jar; Windows supported (`python install.py`).
- Compatibility: Minecraft Java **26.x**; bundled map made for **26.3**. RCON is vanilla `/fill`, so the same approach works against Paper, but the tool manages its own server instance.
- License: MIT per README (GitHub API classifies it as "Other"/NOASSERTION — check `LICENSE` before reuse). Activity: Nov 2026, 3 stars.
- For us: **best reference for ASCII-layer blueprint format, isometric renderer, and script-driven `/fill` batching**. Worth cloning to read `mcp_minecraft/mc.py`, `isorender.py`, `mapgen/`.

## 2. yimeng-YM/minecraft-build-design (Agent Skill + mcbuild)

- Provides: agent-neutral `SKILL.md` workflow — read real terrain (saves, Voxy/Bobby caches, Litematica areas), design in code, verify block states/connections/supports/lighting, output **`.litematic`** (optionally WorldEdit/Axiom `.schem`), an **offline HTML 3D preview** (orbit, cutaways, day/night, materials list, texture pack ZIP), survival materials CSV, placement guide. Optional real-client paste test (JDK 21 + Litematica).
- Stack: Python 3.10+ (numpy, Pillow); runs on Windows/macOS/Linux with CI; everything local/offline.
- Compatibility: bundled block data is **Java 1.21.11**. "Schematics load in newer versions (Litematica converts them)"; for 1.20.1–1.21.10 a target version is set. No 26.3 block data.
- License: MIT. Activity: very recent (last commit 2026-12-23, 32 stars).
- For us: **lowest-friction preview/validation aid**. Its `mcbuild` code can render our generated layouts offline if exported as `.litematic`, but 1.21.11 block IDs mean 26.3-only blocks will be flagged. Use as a design review tool, not as a source of truth for 26.3 block states.

## 3. wzhaoMS/minecraft-builder-skill (`mcb` CLI)

- Provides: one Node CLI covering `doctor`, `server setup/start`, `generators` (24 parametric generators), `validate`, `preview` (isometric/top/front/side PNG), `plan`, `build`, `watch`, `undo`, `snapshot`, `export` (`.schem`, `.nbt`, `.json`, `.mcfunction`), `where`, `cmd`, `mcp`. Accepts `.schem`, `.schematic`, `.nbt`, `.litematic`; rotates block states with the build; orders torches/plants after supports, fluids last; works tile-by-tile because 1.21.9+ no longer keeps spawn chunks loaded; `--verify` reads every block back and repairs mismatches; undo snapshots capture sign text/block entities.
- Stack: Node 22, mineflayer + minecraft-data + prismarine-nbt; transports: mineflayer bot (needs op) or RCON; Windows via `setup.ps1`.
- Compatibility: bot **1.8–26.1**; RCON "any version"; bundled local server Paper 1.21.11. On Paper 26.3 only the RCON path could be assumed to work, and it is untested by the author.
- License: **none** (GitHub API `license: null`, no LICENSE file on `master`). Activity: Oct 2026, 23 stars.
- For us: excellent **reading material** for placement ordering, orientation, chunk loading, verification, and undo semantics — all problems our Java generator will hit. Because it is unlicensed, treat it as reference only, no code reuse.

## 4. TicoCh1/MineAgent

- Provides: WorldEdit-style sandbox (boxes, ellipsoids, cylinders, lines, curves, replace, move, copy, paste, stack, rotate, flip, undo/redo), Python procedural generation (`mineagent_python_execute`, CPython 3.10+ on the server host), mesh/surface tools, raycast + GPU depth captures + architectural section renders, palette search, browser Web UI (`//mineagent web`), external MCP endpoint, built-in OpenAI/Claude host loop.
- Stack: Java 21, Fabric Loader 0.19.2, Fabric API 0.138.4+1.21.10. Fixed stack **Minecraft 1.21.10**.
- License: GPLv3. Activity: pushed 2026-11-30, 0 stars, single author.
- For us: **Fabric-only client mod on 1.21.10 — cannot run on Paper 26.3**, and GPLv3 prevents code borrowing into our plugin. Skim the permission/sandbox and depth-capture ideas; do not install.

## 5. Nitro70/aibuild

- Provides: `/aibuild` chat command + providers (Gemini, OpenAI, Anthropic, DeepSeek, Groq, Ollama, `claude-cli`, etc.), scene reading (32x32 default), block-state validation with one repair pass, redstone-safe placement (suppress neighbour updates, final pass), undo/cancel/marks, and a local **MCP server** at `127.0.0.1:25586` with `look_around`, `read_blocks`, `build`, `undo`, `cancel`, `block_info`, `screenshot`.
- Stack: Java 25, Fabric; `core` module has no Minecraft imports. A `-server.jar` variant is server-side only.
- Compatibility: **Minecraft 26.3, Fabric, Java 25**. README notes MC 26.1+ ships unobfuscated, so no remap. Commands mode works on servers without the mod via `/setblock`/`/fill` — but that still needs the Fabric client mod and OP.
- License: MIT. Activity: pushed 2026-11-28, 1 star. Windows: Gradle build, no special steps.
- For us: **not a Paper plugin**, so it cannot load on our server. Useful reference for (a) block-state validation + repair before applying, (b) neighbour-update suppression for redstone-sensitive placements. Also confirms the 26.3/Fabric/Java 25 toolchain.

## 6–7. FastAsyncWorldEdit and WorldEdit

- **FAWE** (GPL-3.0-only): WorldEdit fork with async chunk/CFI placement, 200+ commands, per-player limits, brushes/masks/patterns, heightmap brushes, schematic repair, WorldEdit-compatible API. Modrinth: Paper/Bukkit/Spigot/Purpur; `2.16.3` and `2.17.0` list **26.3 and 26.4**; 2.16.3 is 5 weeks old, 2.17.0 released today. Actively maintained.
- **WorldEdit** (GPL-3.0-only): Java >= 25; Bukkit/Spigot/Paper/Folia/Fabric/NeoForge/Sponge. `7.4.6` (Bukkit for 1.21.4–**26.3**) is the current stable; `7.4.7-beta-01` adds 26.4. Actively maintained (Dec 2026 commits, 7.4.x branch).
- Scripting: in-game commands, CraftScript (`contrib/craftscripts`), and a Java API (FAWE keeps WorldEdit API compatibility, async). Schematic formats: `.schem` (Sponge v2/v3), `.schematic` (legacy MCDEdit), `.nbt` structure files; **`.litematic` is not a native WorldEdit format** — convert via litemapy/mcb/minecraft-build-design first.
- For us: the only two tools here that **genuinely run on Paper 26.3 today**. Both are optional dev-server helpers: paste/compare an exported `.schem` against our generator's output, or let a human builder touch up a layout. They must not become runtime dependencies of the plugin; if we ever shipped a `.schem` export it would be an offline asset, not a runtime paste.

## 8. GDPC + GDMC HTTP Interface

- **GDPC** (maintained fork: `avdstaaij/gdpc`, MIT): Python bindings + high-level tools (`Editor`, `Block`, `geometry`, `lookup`, `transform`, `vector`) over the GDMC HTTP Interface mod. Last meaningful commit 2026-09-30 (connection pooling); docs at gdpc.readthedocs.io.
- **GDMC HTTP Interface** (`Niels-NTG/gdmc_http_interface`): one jar for Fabric **and** NeoForge; runs on client or server; HTTP at `localhost:9000` with endpoints for `/commands`, `/blocks` (GET/PUT), `/biomes`, `/chunks`, `/structure`, `/entities`, `/players`, `/buildarea`, `/heightmap`.
- Compatibility: latest release **GDMC-HTTP 1.8.4 for MC 1.21.11** (GDMC 2026); older releases for 1.21.4, 1.20.2, 1.19.2, 1.16.5. **No 26.x build, and it is a mod, not a Paper plugin.**
- For us: ignore for Paper 26.3. The HTTP endpoint design (bulk block PUT, heightmap, build area) is a useful API-shape reference if we ever expose a debug HTTP surface.

## 9. Mineflayer + minecraft-mcp-server

- **Mineflayer** (MIT, JS, Node >= 18/22): bots that join as players; block knowledge, dig/build one block at a time, inventory, entities, physics, chat; pathfinding is third-party (`mineflayer-pathfinder`). Supports **1.8–26.1** only (v4.39.1, 2026-12-13). No world-edit API.
- **minecraft-mcp-server** (Apache-2.0, TypeScript, 870 stars): MCP wrapper over Mineflayer with `place-block`, `dig-block`, `find-blocks`, `move-to-position`, `fly-to`, inventory/furnace/chat tools. README: "Currently supports Minecraft version **1.21.11**. Newer versions may not work." Last push 2026-04-04.
- For us: cannot connect to 26.3 reliably, and block-by-block bot placement is the wrong tool for a deterministic generator. Ignore.

## 10. Supplementary

- **Litematica `.litematic`** (client mod, LGPL; requires malilib; Fabric on 1.14+): gzipped NBT schematic with named regions (position, size, block-state palette, packed block arrays), metadata (name, author, description, total volume/blocks), pending block ticks, entities/tile entities, preview. It is version-tagged via DataVersion and Litematica converts across versions. `litemapy` (Python, GPL-3.0, active Apr 2026) reads/writes `.litematic` fully for blocks, partially for entities/tile entities/previews — the easiest way to get our generator output into a preview tool.
- **Amulet Core** (Amulet-Team, "Other" license, pushed 2026-12-22, 251 stars): Python library to read/write Minecraft save formats offline (no game needed); 2.0 branch, split into `amulet-nbt`, `amulet-io`, etc. Supported MC versions are not listed on the README; **26.3 support is unverified**. Could later validate our generated region files without booting the server, but do not assume it opens 26.3 worlds.
- **Prismarine Viewer** (MIT, pushed 2026-10-06): web 3D viewer for mineflayer bots or standalone worlds; textures/models up to **1.21.4** (newer versions render with the nearest supported models). Ignore.
- **GDMC** (gendesignmc.wikidot.com): annual settlement-generation competition; 2026 edition runs on **MC 1.21.11** with GDMC-HTTP 1.8.4. Useful only as reading on terrain-adaptive procedural settlement design.
- **Axiom** (Fabric, ARR/commercial, updated ~20 days ago): client+server world editor supporting **26.3** on Fabric; free for singleplayer/localhost, private multiplayer needs whitelist. Not Paper, not open source, cannot be automated from our plugin. Ignore.

## Recommendations for Last Stand

**Clone / read for reference (no code reuse unless license allows):**
1. **3-03/minecraft-builder-mcp** (MIT) — ASCII-layer format, isometric renderer, `/fill` batching via `mc.place_array`, numpy `mapgen/`. Best fit for our "design as data, render offline, apply deterministically" workflow.
2. **emil28092005/minecraft-builder-mcp** — read docs only (unlicensed): terrain recipe model, preview → prepare → checked apply/undo pipeline, bounded-plan limits.
3. **wzhaoMS/minecraft-builder-skill** — read only (unlicensed): placement ordering, block-state orientation/rotation, chunk loading, verify/repair, undo snapshot semantics. Do not copy code.

**Actually install and use in the workflow:**
- **minecraft-build-design** (MIT) as a local design/preview aid: export a generated layout to `.litematic` (via a small script or litemapy) and use its HTML 3D preview + materials list for map review. Accept that its block data is 1.21.11, so 26.3-only blocks need manual review.
- **WorldEdit 7.4.6** and/or **FAWE 2.16.3+** on our **dev Paper 26.3 server** only: human paste/compare/validation of exported `.schem` snapshots against the Java generator's output. Optional, dev-only, never shaded or required.
- **litemapy** (GPL-3.0, Python) as an offline converter if we want `.litematic` output; GPL only matters if we redistribute its code, not its output files.

**Ignore (do not install):**
- **MineAgent** (Fabric 1.21.10, GPLv3), **aibuild** (Fabric 26.3, not Paper), **Axiom** (Fabric, ARR), **GDPC / GDMC HTTP** (1.21.11 mod), **Mineflayer / minecraft-mcp-server** (max 26.1 / 1.21.11), **Prismarine Viewer** (models up to 1.21.4), **Amulet Core** (26.3 unverified), **GDMC** (1.21.11).

**Bottom line:** none of the external AI-building tools can run against our Paper 26.3 server as a runtime tool except WorldEdit/FAWE, and those are generic editors rather than AI builders. The real value is in the *patterns* (deterministic recipes, preview-before-apply, placement ordering, block-state validation, verify/undo) and in one offline preview pipeline built from minecraft-build-design + litemapy.

## Sources

- https://github.com/emil28092005/minecraft-builder-mcp (README; API metadata: license null, pushed 2026-09-21)
- https://github.com/3-03/minecraft-builder-mcp (README; API metadata: pushed 2026-11-04)
- https://github.com/yimeng-YM/minecraft-build-design (README; API metadata: MIT, pushed 2026-12-23)
- https://github.com/wzhaoMS/minecraft-builder-skill (README; API metadata: license null, pushed 2026-10-17)
- https://github.com/TicoCh1/MineAgent (README; LICENSE; API metadata: pushed 2026-11-30)
- https://github.com/Nitro70/aibuild (README; API metadata: MIT, pushed 2026-11-28)
- https://github.com/IntellectualSites/FastAsyncWorldEdit and https://modrinth.com/plugin/fastasyncworldedit/versions
- https://intellectualsites.github.io/download/fawe.html (archive page, legacy builds)
- https://github.com/EngineHub/WorldEdit and https://modrinth.com/plugin/worldedit/versions
- https://github.com/avdstaaij/gdpc (the guide's `GDPC-Dev/gdpc` URL returns 404)
- https://github.com/Niels-NTG/gdmc_http_interface
- https://gendesignmc.wikidot.com/ and https://gendesignmc.wikidot.com/wiki:2026-settlement-generation-competition
- https://github.com/PrismarineJS/mineflayer (README: supports 1.8–26.1; v4.39.1, 2026-12-13)
- https://github.com/yuniko-software/minecraft-mcp-server (README: supports 1.21.11)
- https://github.com/PrismarineJS/prismarine-viewer
- https://github.com/maruohon/litematica and https://github.com/SmylerMC/litemapy
- https://github.com/Amulet-Team/Amulet-Core
- https://modrinth.com/mod/axiom (the guide's `Moulberry/Axiom` GitHub URL returns 404)
- https://papermc.io/news/26-3 (Paper 26.3, 2026-09-26) and https://papermc.io/news/ (26.4, 2026-12-10)
