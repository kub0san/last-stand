# Last Stand

A Paper zombie-defense minigame plugin. Players build defenses during the day, survive zombie waves at night, and protect the shop core.

[![CI](https://github.com/kub0san/last-stand/actions/workflows/ci.yml/badge.svg)](https://github.com/kub0san/last-stand/actions/workflows/ci.yml)
[![License: GPLv3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-25-orange.svg)
![Paper](https://img.shields.io/badge/Paper-26.3-lightgrey.svg)

## Overview

Last Stand runs a single match on one configured arena. A match alternates between a build phase and a zombie night: during the day players place defenses and prepare, at night zombies keep spawning and path toward the shop core until sunrise. The match ends when the configured nights are survived, the shop is destroyed, or no player is left standing.

Global settings live in `config.yml`; map data lives in `plugins/LastStand/maps/<id>/map.yml`. There is no database. Placed-block snapshots are flushed to `plugins/LastStand/state.yml` every 100 ticks (5 seconds), so a hard crash can lose changes since the last successful flush. Pre-match player inventories are saved for recovery on join; in-match inventory changes are not continuously persisted. Clean shutdown and map transitions perform additional flushes. The plugin is unreleased (version `0.1.0`).

## Features

- **Day/night match loop** — build by day, fight by night; nights end at sunrise on a countdown that grows longer each night, and the day/night switch fades the sky instead of jumping.
- **Ready vote** — during the day, players can ready up to skip the remaining day.
- **Zombie types** — Walkers (melee), Climbers (scale walls), Runners (fast, night 3+), Bombers (2 s fuse, night 7+) and the Brute boss (nights 5, 10 and 15), plus ten specials that replace walkers from night 2 on: Crawler, Armored, Spitter, Boomer, Toxic, Long Arm, Riot, Flamer, Electric and Guardian (see `config.yml` `zombies.disabled`).
- **Continuous horde** — zombies drip in every second all night, faster toward sunrise and with more players, capped by `match.max-alive`; the type mix scales with night number and zombie health increases each night; every fifth night brings a Brute at the midpoint.
- **Shop core** — has its own health pool; zombies damage it when they reach it.
- **Cash and shop** — personal cash for kills and nights survived; the categorized shop (Base, Guns, Utilities, Medicine) sells blocks, food, arrows, weapons, armor, utilities and shop repairs by day near the core.
- **Perks** — lobby menu (`/laststand perk`): 12 tiered perks (3 per colour), each up to level 3; four colour-locked equip slots that unlock at player levels 1/5/15/30; matches grant perk XP (`perks.xp.*` in `config.yml`); perks, levels and slots persist in `profiles.yml` across matches and defeat.
- **Deployable utilities** — the Utilities category includes one-night Sentry Guns, Tripmines and Floodlights. Right-click the ground with one to deploy it; each type has a team-wide active cap. Sentries burn through a limited ammo pool, Tripmines arm for a moment and then detonate once when a zombie steps close, and Floodlights grant nearby allies night vision while slowing and revealing zombies in their radius. All deployed utilities are removed at sunrise, on match end, and on plugin disable. Tuning, caps and toggles live under `utilities` in `config.yml`.
- **Night modifiers** — from night 3 some nights add a twist: Thick Fog, Swarm or Climber Night.
- **Weapons** — the kit supplies an M9 pistol, bow/arrows, a Grenade Launcher (4 + 12), an M203 (single-shot, 1 + 12) and a Flamethrower; the shop sells the M1911 and Skorpion. The launchers share one explosion VFX design, guns use a carried reserve, and one shared ammo box restocks the team. Tune everything under `weapons` and `ammo` in `config.yml`.
- **Advancement toasts and tab** — unlocking an achievement shows a genuine Minecraft advancement toast and fills one persistent `laststand:root` tab in the vanilla advancements screen (press L), with all seven catalog nodes laid out in three lanes and lifetime progress. `/laststand advancements` remains the have/goal counter view. Vanilla advancements stay locked; synthetic definitions are client-only and refreshed on rejoin or cleared when advancements are disabled.
- **Bind key (F)** — during a match the offhand is locked and F becomes a context action: it refills at the ammo box when aimed at it, otherwise reloads a held gun, otherwise opens the shop when standing in range by day. The action bar says what F would do.
- **Down / revive / bleed-out** — players who fall are downed, can be revived by teammates, and bleed out if nobody does. Bleeding out marks a player `OUT` for the rest of that night; they are revived at sunrise (it is not permanent elimination). Disconnecting mid-match removes the participant from the running match — they return to the lobby on reconnect; mid-match rejoin is not supported, though their kills and XP from the match are still credited when it ends.
- **Build rules and building pieces** — placement is limited to the arena bounds, a height limit, no-build zones and a material whitelist; the build tool can place wall/ramp/floor pieces as one piece when `building.pieces` is enabled.
- **Data-driven maps** — maps live in `maps/<id>/map.yml` with bounds, objectives, player/spawn groups, no-build zones, build materials, optional `paths:` and `structure:`. `active-map` selects the map; the bundled maps are `mine` (default) and `warehouse` (installed on clean setups). `/laststand maps` lists, inspects, selects, reloads and validates maps, and `/laststand maps regenerate` restores from pristine or performs a soft reset.
- **Warehouse map** — the first playable map: a smaller, rundown rusty industrial hall (85×133 including outer walls, bounds `[-42..42, 96..129, -66..66]`) with corroded waxed-copper cladding, a pitched roof and trusses, broken/boarded windows, rust streaks, puddles, drain grates, collapsed pallet racks and three breached entrances (south gate, west loading dock, east service dock). Three waypoint paths (`south`, `west`, `east`) approach from those entrances and all converge at `[0,100,-20]` into a single main corridor in front of the defended base. The base at the north end is a raised fortified platform with stairs, a sandbag firing line, command and medical tents, a caged supply cache around the core, ammo dump, generator station, floodlights and two flanking guard towers. Its `structure: warehouse` build is generated deterministically into the world.
- **Mine map** — the default playable map, inspired by the "Underground" map from Final Stand 2: a dimly lit subterranean mine (`96×48×128`, bounds `[-48..47, 96..143, -64..63]`) with a shop hall at the north end beneath a tall jagged ceiling shaft that lets daylight filter in, a warm terracotta-and-red shop facade with glowing window bands, and three lanes running south toward the zombie tunnels. The west and east side pathways run alongside timber-supported minecart rails, ore veins, dripstone and wall lanterns, with a hidden **Secret Shop** alcove off the left pathway and four secondary side tunnels. An elevated timber-and-stone centre viaduct rises above the lower chasm and has drop-down stairs to either side lane. The three barricaded main tunnels (front ground level, west and east elevated) feed seven waypoint routes that converge at the firing line before the shop; core `[0,101,-50]`, ammo box `[4,101,-49]`. Its `structure: mine` build is stamped from a bundled Sponge v3 schematic (`/structures/mine.schem.gz`, generated by `tools/gen_mine_schematic.py`) into the void map world.
- **Fortified lobby** — the `laststand_lobby` world is a defended survivor safe haven: a two-block-thick stone perimeter with firing slits, barbed wire and four corner watchtowers, a south gatehouse with portcullis and spotlights, a two-storey command post with radio mast, a motor pool with armoured truck and smithing station, a fenced generator/supply yard, medical bay and water tower, barracks tents, campfire mess, fallback jersey barriers and sandbag nests, plus a wasteland apron with a scarred road, wrecked truck, Czech hedgehogs, breached barbed wire and shell craters.
- **One-command setup** — `/laststand setup [--reset]` bootstraps the whole game mode: builds the fortified `laststand_lobby` void world, installs bundled maps, generates missing map worlds with their builds, selects `active-map` and reports what was created, loaded or skipped. A fresh server without a lobby or map world boots into setup mode (only `/laststand setup` is available) instead of disabling.
- **Admin/dev commands** — setup, start (optionally dry), stop, skip, spawn zombies, status, ammobox, clear, reset, regenerate, map management and help.

## Requirements

- **Required: [BetterModel](https://github.com/Toxicity188/BetterModel) (plugin id `BetterModel`) and [PacketEvents 2.15.1](https://www.spigotmc.org/resources/packetevents-api.80279/) (plugin id `packetevents`).** Last Stand declares both as hard dependencies (`depend` in `plugin.yml`) and does not shade them; install both before the server.
- **Paper 26.3** (`api-version: '26.3'` in `plugin.yml`).
- **Java 25** (the Gradle build uses a Java 25 toolchain).
- **Folia is not supported** — the plugin uses the global Bukkit scheduler and assumes a single server thread.

## Installation

1. Build the jar (see [Building from source](#building-from-source)).
2. Place `LastStand-0.1.0.jar` in your server's `plugins/` folder together with BetterModel and PacketEvents.
3. Start the server once to generate `plugins/LastStand/config.yml`. On a fresh server the plugin boots into **setup mode** (it stays enabled and logs `Last Stand is not set up yet`): run `/laststand setup` to build the fortified survivor compound in `laststand_lobby`, install the bundled `mine` and `warehouse` maps, generate the active mine world (and any other selected map world), and select `mine` as `active-map`. Subsequent boots load the existing lobby and map worlds automatically and start the runtime (`Active map: mine`). The default `world-provider: paper` needs no external world or generator plugin. If `maps/<id>/world` or `maps/<id>/pristine.zip` is present it installs that **existing** world (your prebuilt terrain is preserved); otherwise it creates a generated void map with the map's structure or the generic starter. See [Map world generation](#map-world-generation) for starter blocks, regeneration, ownership and the optional Multiverse provider.
4. Edit `config.yml` and/or map files as needed, then use `/laststand maps list`, `/laststand maps info <id>`, `/laststand maps select <id>`, `/laststand maps reload`, `/laststand maps validate <id>` and `/laststand maps regenerate`. Restart or reload the server.

The old flat config keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, `map-presets`) and the old `testmap`, `firstmap`, `subwaymap` and `wall` commands are no longer part of the current model/commands. Maps are the source of truth; `/laststand setup` is now the one-command bootstrap that creates the lobby, map worlds and configuration.

### Resource pack hosting

Last Stand builds and self-hosts `laststand-resource-pack.zip` over HTTP on `resource-pack.port` (`34367` by default) and pushes it as a required pack. The advertised URL must be reachable from the **client's** network, not just the server's interfaces:

- **LAN server:** with `resource-pack.host: ""`, the plugin auto-detects a local IPv4 address and logs it. This only works for clients on the same LAN; a private address in the startup log is not reachable from the internet.
- **Container / NAT / port-forwarded server:** set `resource-pack.host` to the public hostname or IP clients use to join, and forward or reverse-proxy `resource-pack.port` to the server. The pack needs its own HTTP port and cannot share the Minecraft port. Verify from outside the server network with `curl -I http://<host>:<port>/laststand-resource-pack.zip` and compare `Content-Length` and the SHA-1 with the `[LastStand] Resource pack served at ...` startup line.
- **Strict host handling:** in container runtimes (Docker/Podman/containerd/LXC/Kubernetes), auto-detection is refused and the pack is disabled at startup with a clear error until `resource-pack.host` is set, so no required pack URL can fail for every remote player. Set `resource-pack.require-explicit-host: true` to apply the same strictness on non-container hosts behind NAT.

If your platform only exposes the game port, either expose the pack port or set `resource-pack.enabled: false` (custom models, fonts and the fog post-effect fall back to vanilla/particles).

## Building from source

Build and test with the Gradle wrapper from the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat test
```

The jar is written to `build/libs/LastStand-0.1.0.jar`. `runServer` starts a local Paper `26.3` test server via the `run-paper` plugin. It does **not** install PacketEvents or BetterModel — both are hard dependencies that must be placed in `run/plugins` manually before the first `runServer` (the build does not fetch them). Install the full shaded PacketEvents server plugin (not the thin Maven artifact) and a compatible BetterModel build:

```powershell
.\gradlew.bat runServer
```

## Commands

All commands are under `/laststand` (alias `/lstand`). Players can use `join`, `leave`, `ready`, `advancements`, `perk` and `help`; every other subcommand requires `laststand.admin`. Tab completion suggests the subcommands you can use and their arguments (zombie types, modifiers, map ids, weapon choices and numeric ranges).

| Command | Description |
|---------|-------------|
| `/laststand setup [--reset]` | One-command setup: creates the lobby world + structure, generates bundled map worlds with their builds, selects `active-map` and reports what was created/skipped; `--reset` wipes the plugin-owned lobby + active map world and rebuilds |
| `/laststand join` | Join the match |
| `/laststand leave` | Leave the match |
| `/laststand ready` | Toggle ready to skip the rest of the day |
| `/laststand advancements` | Open your have/goal advancement counter (tip: press L for the native tab) |
| `/laststand perk` | Open the perk menu (lobby only; buy/upgrade perks, equip slots; XP and loadouts persist) |
| `/laststand match start [dry]` | Start a match; `dry` is the zero-player console simulation and is refused while players are joined |
| `/laststand match stop` | Stop the current match |
| `/laststand match skip` | Skip the current day |
| `/laststand match status` | Show phase, night, shop health, map/world, placed blocks and live zombies |
| `/laststand match modifier <none\|fog\|swarm\|climbers>` | Force tonight's night modifier (day only; refused when `modifiers.enabled` is false) |
| `/laststand zombies spawn <type> [count]` | Spawn zombies (`WALKER`, `CLIMBER`, `RUNNER`, `BOMBER`, `BOSS` or any special, 1–50 at a time) |
| `/laststand zombies clear` | Remove all live zombies |
| `/laststand maps list\|info\|select\|reload\|validate\|regenerate\|create\|visit\|leave\|apply\|undo\|starter\|snapshot\|clone\|delete\|export\|import\|studio\|edit [args]` | Manage and author data-driven maps. Lifecycle: `create <id> [blank\|warehouse\|mine]`, `visit <id>`, `leave`, `apply`, `undo [id]`, `starter --confirm [id]`, `snapshot [id]`, `clone <source> <id>`, `delete <id> --confirm <id>`, `export <id> [--with-world]`, `import <file>`; in-game authoring under `studio ...` (see [Map Studio](#creating-a-map-in-game-map-studio)); legacy `edit ...` still supported |
| `/laststand debug ammobox` | Show the shared ammo box stock and print the `map.yml` lines for your position |
| `/laststand arena reset` | Remove zombies and all player-placed blocks (lobby only) |
| `/laststand maps regenerate` | Restore the active map from pristine source, or soft-reset it (lobby only) |
| `/laststand debug <status\|ammobox\|item\|zombie\|map\|night\|shop\|modifier\|reset> [args]` | Diagnostics and deterministic test hooks (alias `/laststand test`): `item <weapon> [ammo] [player]` gives a gun with clamped magazine/reserve (player name required from console), `zombie <type> [count]` spawns variants, `map <id>` switches maps, `night [n]` starts night `n` or toggles day/night, `shop <item>` simulates a purchase without a player, `modifier <none\|fog\|swarm\|climbers\|roll>` forces or rolls tonight's modifier, `reset` stops and clears match state, zombies, blocks and utilities |
| `/laststand help [topic]` | List the subcommands/topics you can use, or show one |

`/laststand maps` subcommands: `list`, `info <id>`, `select <id>`, `reload`, `validate <id>`, `regenerate` (restore/soft-reset the active map), `create <id> [blank|warehouse|mine]`, `visit <id>`, `leave`, `apply [id]`, `undo [id]`, `starter --confirm [id]`, `snapshot [id]`, `clone <source> <id>`, `delete <id> --confirm <id>`, `export <id> [--with-world]`, `import <file>`, the session-based `studio ...` subtree, and the legacy `edit <subcommand> <id>` authoring commands (`set-core`, `add-spawn`, `remove-spawn <index>`, `add-region <region> [radius]`, `remove-region <region>`, `preview [seconds]`). Every write validates the full definition before replacing `map.yml`, keeps a timestamped backup under `maps/<id>/history/`, and reloads definitions. Edits use a full YAML rewrite, so comments and hand formatting are not preserved (the regenerated file carries section comments). Map selection/reload/validate/regenerate and all authoring commands are admin actions; world switches, regeneration and authoring require the lobby phase. Maps are loaded from `maps/<id>/map.yml`; `/laststand maps select` and `visit` change `active-map`.

### Creating a map in-game (Map Studio)

Admins/ops can create and wire a map without editing YAML. All `studio` commands target the admin's active session map, are lobby-phase/admin-only, take one per-map edit lock, and the session closes automatically when a match starts.

1. `/laststand maps create dockyard` (or `... warehouse` / `... mine` to copy a bundled map) writes `maps/dockyard/map.yml` from a starter-aligned template and reloads the registry.
2. `/laststand maps visit dockyard` activates the map and teleports you into its generated void/starter world; `/laststand maps leave` returns to the lobby. Like any map switch, `visit` persists `active-map` and evacuates players in the old arena world — use it on a dev server.
3. `/laststand maps studio enter dockyard` starts the session and gives the golden-axe **studio wand**. Left/right-click blocks to set the two cuboid corners (or `studio pos1` / `studio pos2` at your position); the action bar shows the resulting size.
4. With a complete selection: `studio bounds` writes the arena cuboid, `studio region <id> [tags]` adds a tagged region (`tags` is one comma token, e.g. `PATH,ENTRANCE` or `tags=PATH,ENTRANCE`), and `studio no-build` adds an explicit protection cuboid.
5. Stand at each location and run `studio core`, `studio ammo`, `studio spawn` (repeat per player spawn), or `studio group <id> [weight] [radius]` for a zombie spawn group. Remove a player spawn with `studio spawn-remove <index>`.
6. `studio preview [seconds]` draws bounds, regions, core, ammo, spawns and validation markers; `studio problems` lists the latest validation problems and a located entry is click-to-teleport; `studio tp <x> <y> <z>` teleports within the map world.
7. `/laststand maps apply` reloads `map.yml` and rebinds the lobby arena to it without a world switch, so debug zombies/spawns use the edited data immediately.
8. Build the arena in creative. If [WorldEdit/FAWE](https://modrinth.com/plugin/worldedit) 7.4.x is installed, make a cuboid selection and run `studio we` to import its corners. After enlarging `bounds`, `/laststand maps starter --confirm <id>` re-stamps the deterministic floor/base (it overwrites any blocks at the blueprint coordinates).
9. `/laststand maps snapshot [id]` saves the live world and asynchronously zips it into `maps/<id>/pristine.zip` (the previous zip is kept as `pristine.zip.bak`); `/laststand maps regenerate` then restores that exact build. The zip uses the single-world-folder layout and excludes the live `session.lock`.

**Routes in-game:** `/laststand maps studio path record <path-id>` samples your position every 2 ticks while you walk a lane (on each 2-block horizontal move or any Y step); `studio path stop` simplifies the samples (3D RDP + ramp-preserving spacing, bounds-checked) and writes the waypoints, or `studio path cancel` discards them. `studio path add <id>`, `add-wp <id> [index]`, `del-wp <id> <index>` and `delete <id>` edit routes directly (deleting a path bound by a spawn group is refused). `studio path check [path-id]` reports surface/gap/spacing issues, and `studio path preview [path-id] [seconds]` draws the route polylines and numbered-color waypoint markers.

`maps clone <source> <id>` copies a definition under a fresh id/world name (the clone gets its own generated world on `visit`); `maps delete <id> --confirm <id>` refuses the active or loaded world and removes `maps/<id>/` plus that map's marker-owned unloaded world folder so reusing an id cannot resurrect old terrain. `maps export <id> [--with-world]` writes `plugins/LastStand/map-exports/<id>-<timestamp>.zip` containing `<id>/map.yml`, `<id>/pristine.zip` if present, and `<id>/world/` only with `--with-world` (history, temp files and `session.lock` are excluded). `maps import <file>` imports one of those `.zip` filenames as a new map via a staged, zip-slip-checked, folder==id-validated commit (never overwriting an existing id). `maps undo [id]` restores the newest `history/map-*.yml` backup (the pre-undo file is saved as an `undo-snapshot-*`). The legacy `/laststand maps edit ...` commands remain fully supported and share the same validated store.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `laststand.admin` | op | Use admin/dev subcommands (start, stop, skip, spawn, modifier, status, ammobox, clear, reset, regenerate, map, admin help topics) |
| `laststand.bypass` | op | Ignore building rules while in creative mode |

## Configuration

`config.yml` is generated in `plugins/LastStand/` on first run. The authoritative defaults and the static key set are in `src/main/resources/config.yml`; copy/merge that file when upgrading. A few keys are dynamic families shown as commented examples there: `rewards.<ZOMBIE_TYPE>` (per-type kill reward), `shop.prices.<item-id>` (fixed shop price override) and `shop.upgrade-costs.<track>.<level>` (upgrade-track costs). The ammo restock item is not a fixed-price purchase: it is priced per ammo unit via `ammo.box.price-per-unit` (plus the Quartermaster discount), so `shop.prices.ammo` is intentionally not charged. Current global areas:

| Area | Keys |
|------|------|
| Map/runtime | `active-map`, `lobby.world`, `lobby.x`, `lobby.y`, `lobby.z`, `lobby.yaw`, `lobby.pitch` |
| Match | `match.results-seconds`, `match.nights`, `match.day-seconds`, `match.night-base-seconds`, `match.night-growth-seconds`, `match.night-max-seconds`, `match.inter-assault-break-seconds`, `match.shop-health`, `match.shop-hit`, `match.max-alive`, `match.revive-seconds`, `match.bleed-seconds` |
| Stragglers/building/instructions | `stragglers.glow-seconds`, `stragglers.remove-seconds`, `building.pieces`, `instructions.first-join`, `instructions.dawn-tips` |
| Perks | `perks.xp.participation`, `perks.xp.per-night`, `perks.xp.per-kill`, `perks.xp.kill-cap`, `perks.xp.per-revive`, `perks.xp.win` |
| World provider | `world-provider` (`paper`, default, or explicit `multiverse`), `multiverse.generator` (`LastStand`, default, or `VoidGen` when the optional plugin is enabled) |
| Boss/shop/modifiers/advancements/hud | `boss.scale`, `shop.range`, `shop.night-bonus`, `modifiers.enabled`, `modifiers.from-night`, `advancements.enabled`, `advancements.vanilla`, `hud.boss-bar`, `hud.sidebar`, `hud.tab`, `hud.notices` |
| Zombies/resource pack/ammo | `zombies.models`, `zombies.disabled`, `zombies.spawn-animation-ticks`, `zombies.step-height`, `resource-pack.enabled`, `resource-pack.port`, `resource-pack.host`, `resource-pack.require-explicit-host`, `ammo.box.capacity`, `ammo.box.refill-seconds`, `ammo.box.range`, `ammo.box.price-per-unit`, `ammo.box.min-lot` |
| Utilities | `utilities.models`, `utilities.sentry.*`, `utilities.tripmine.*`, `utilities.floodlight.*` |
| Weapons | `weapons.model-effects`, `weapons.grenade-launcher.*`, `weapons.m203.*`, `weapons.flamethrower.*`, `weapons.m9.*`, `weapons.m1911.*`, `weapons.skorpion.*` |

Notable current settings: `match.max-alive` caps the living horde; `ammo.box` configures the shared team resupply; `weapons.<gun>` configures magazine/reserve/reload/damage/range/spread; `utilities.<type>` toggles each device and tunes its cap/combat values (`utilities.models` switches between BetterModel models and vanilla fallbacks); `shop.prices.<item-id>` overrides any shop price; `building.pieces` enables piece building; `advancements.vanilla` controls vanilla advancement locking; `hud.*` controls the boss bar/sidebar/tab/notices; `perks.xp.*` tunes perk progression (per match: participation, per night survived, per kill capped by `kill-cap`, per revive, and a win bonus).

### Map files (`maps/<id>/map.yml`)

Each map is self-contained; the global config only selects it with `active-map` and defines the hub. The bundled warehouse map looks like:

```yaml
schema: 1
id: warehouse
display-name: "Warehouse"
structure: warehouse
world:
  name: laststand_warehouse
bounds:
  - min: [-42, 96, -66]
    max: [42, 129, 66]
objectives:
  core:
    at: [0, 102, -58]
    reach: 1.8
  ammo-box: { at: [3, 102, -57], yaw: 180 }
player-spawns:
  strategy: spread
  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
  locations:
    - at: [-4, 102, -53]
      yaw: 0
      pitch: 0
    # ... five more spawn points
spawn-groups:
  - id: gate
    locations: [[0, 100, 62]]
    radius: 2
    weight: 2
    no-build: true
    from-night: 1
    to-night: 99
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
    path: south
    surface: { headroom: 3, max-rise: 4, max-drop: 4, tolerance: 8 }
  # west-dock -> west, east-dock -> east
paths:
  - id: south
    advance-radius: 2.5
    waypoints:
      - [0, 100, 58]
      - [0, 100, 44]
      # ... converges at [0, 100, -20] with the west and east paths
      - [0, 100, -20]
      - [0, 100, -30]
      - [0, 100, -44]
      - [0, 101, -46]
      - [0, 102, -48]
      - [0, 102, -56]
base:
  no-build-pad: 6
build:
  materials:
    OAK_PLANKS: 10
    COBBLESTONE: 18
    STONE_BRICKS: 24
  max-height: 112
```

Field notes:

- `bounds` is the inclusive arena cuboid. Build limits and automatic no-build pads are constrained by it.
- `objectives` (optional) declares the core and additional map objectives; the first entry is the core (the shop). The legacy map form using `objectives.core.at` and `objectives.ammo-box.at` is still fully supported. The new list form uses `objectives:` with `- id: ... at: ... reach: ...` entries where the first entry is the core and additional entries represent other gameplay elements (e.g. generators, terminals); absent defaults to the single core as before.
- `environment` (optional) customizes atmosphere: `time-offset` (`0..23999` ticks added to the match sky clock, so the map shifts lighting without taking over the day/night cycle), `weather` (`CLEAR`, `RAIN` or `THUNDER`, fixed on world bind), `fog` (optional visual effect identifier), `ambient-sounds` (list of sound keys) and `ambient-range` (blocks for proximity-aware ambience, default 32). Visual/audio fields are descriptive data for a separate ambience system; the world lifecycle applies only weather and initial time.
- `no-build` is an explicit list of cuboids; it is additive with the automatic spawn pads.
- `base` (optional) customizes the defendable base around the core: `health` (shop health override applied at match start; omit to use the configured `match.shop-health`), `repair-radius` (blocks around the core where the direct base repair interaction may happen; shop-menu repairs keep using `shop.range`) and `no-build-pad` (radius of an automatic no-build pad around the core; must stay inside `bounds`). When absent the configured defaults apply and no extra pad is added.
- `build.materials` maps a block to its toughness/claw hits; `build.max-height` is the build ceiling.
- `paths` (optional) declares named zombie routes: each entry has a unique `id`, a non-empty list of `waypoints` (`[x, y, z]`, all inside `bounds`) and an optional `advance-radius` (default `2.0`, must be positive). A zombie advances to the next waypoint once it comes within that radius (3D distance from the waypoint block centre).
- `spawn-groups[].path` (optional) binds a spawn group to a declared path id (case-insensitive); referencing an unknown path is rejected when the map loads. Zombies from a bound group follow the waypoints in order and resume normal core attacks after the last one; groups without `path:` keep free pathfinding to the core.
- `structure` (optional) names a built-in structure written into a freshly generated world; currently `warehouse` (rundown rusty industrial hall with three breached entrances, converging approach lanes and a fortified survivor base) or `mine` (underground mine cavern stamped from the bundled Sponge v3 schematic: skylight shaft, shop hall, three lanes, elevated centre viaduct and seven tunnel routes). Omit it for the generic starter.
- World source: `maps/<id>/world` or `maps/<id>/pristine.zip`. If neither exists, a generated void map with the generic starter (or the declared structure) is created; until you provide a pristine source, `/laststand maps regenerate` can only soft-reset (which re-acquires the arena chunk tickets). See [Map world generation](#map-world-generation) for starter bounds and regeneration rules.

The old flat keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, global `no-build`, `map-presets`) are not the map model; use `maps/<id>/map.yml`.

### Map world generation

**Native Paper (default).** `world-provider: paper` requires no external world-management or void-generator plugin. A map with no `world/` directory or `pristine.zip` is generated as a bounded all-air void with the `THE_VOID` biome: no natural terrain, structures, features, mobs or vanilla spawn platform. Paper registers the native world as `NORMAL` with a custom chunk generator; that does not mean it is a vanilla overworld. The plugin then writes the map layout from a deterministic pure-Java `Blueprint` (`dev.laststand.map.Blueprint`) with full block-state strings, auto-connected fence/wall/pane/bar shapes and automated structural quality checks: maps with `structure: warehouse` get the rundown rusty industrial hall (weathered copper roof and siding, trusses, skylights, three entrances, concrete floor with seams/rust/puddles, pallet racks, dock platforms, rubble and the fortified survivor base), and `structure: mine` stamps the bundled Sponge v3 schematic (`/structures/mine.schem.gz`) with the skylight shaft, shop hall, three lanes, elevated viaduct and timber-framed tunnels; any other map gets the generic starter: a flat stone floor across the bounds and a raised 9×9 stone-brick base platform at the core with a glowstone block on top. Every layout write is clipped to `map.yml`'s `bounds` and the world's height limits. Map `environment` time/weather settings still apply; vanilla sky/visual rendering is not disabled by the void generator.

**Prebuilt worlds.** Put your existing world in `maps/<id>/world` or archive it as `maps/<id>/pristine.zip` (a single top-level folder is unwrapped). Existing terrain is copied/imported without regenerating it; generator and biome settings are not changed. Only worlds marked as generated by Last Stand get automatic `THE_VOID` generation for new chunks. A prebuilt snapshot is never marked generated. When both a folder and archive exist the folder wins. Paper stores freshly created worlds in the primary level's `dimensions/minecraft/<world-name>` folder; a legacy server-root folder is used when it is the existing map folder. A running map's actual reported folder is always used.

**Restoring a generated map.** `/laststand maps regenerate` restores a pristine source after unloading the active map. A managed world that is already marked as generated stays marked as generated, even when restoring from an older snapshot that contains only terrain and ownership metadata. A generated map restored from its own pristine snapshot therefore keeps void generation on later restarts and continues to use `THE_VOID` for new chunks. A world first installed from an unmarked prebuilt source remains prebuilt across restores. The marker files are `laststand-map.id` (plugin map ownership) and `laststand-map.generator` (present on generated maps only). Keep them when replacing a world folder if the replacement is meant to keep that status; do not add the generation marker merely to hide an incompatible prebuilt restore. Backup stages retain these markers as part of the plugin-owned restore files.

**Ownership and protected worlds.** A map world needs an exact `laststand-map.id` matching ownership marker, and the plugin refuses to claim an existing unowned/foreign world. Server worlds (`world`, `world_nether`, `world_the_end`), the primary world, the lobby, and worlds without a valid ownership marker on the active provider are protected from unload/replacement. Stop the server and back up world data before manual edits. The plugin does not delete a map folder when a load or restore is refused.

**Optional Multiverse-Core.** Multiverse is not required and is never shaded. To opt in, install and enable [Multiverse-Core 5.9.x](https://github.com/Multiverse/Multiverse-Core) (without Multiverse, the default `paper` provider still works), set `world-provider: multiverse`, and restart. Multiverse owns world create/import/load/save/unload; the plugin validates through the provider boundary. Fresh maps use environment `NORMAL`, no structures, an explicit `multiverse.generator: LastStand` (built-in void generator), and `@single:minecraft:the_void`; no separate VoidGen plugin is needed. `multiverse.generator: VoidGen` is optional compatibility only when the separate VoidGen 2.4.x plugin is installed and enabled. A generated world is saved with explicit generator/biome and `auto-load: false`, and the loaded generator/biome is verified before it is used. Generated maps stay generated when restored from a matching generated snapshot. The Multiverse provider refuses incompatible restores before touching disk: for example, it will not restore an unmarked prebuilt snapshot into a generated world whose saved void generator would turn that terrain into a void, or restore a generated snapshot into a default/prebuilt world without explicit safe saved generator/biome configuration. Resolve such a replacement manually or use a compatible snapshot; the adapter does not edit Multiverse's saved generator/biome for you.

For an existing Multiverse-managed world you supply (`worlds.yml` already tracks it), the saved generator must be explicitly `LastStand` or enabled `VoidGen`, saved biome must be `@single:minecraft:the_void`, and saved environment `NORMAL`; a blank/default generator or biome is rejected for a generated world rather than silently falling back to vanilla. Prebuilt Multiverse worlds keep their existing saved settings and files (new chunks in a prebuilt world use its configured/default generator). A prebuilt world that happens to be configured with a custom void generator is not automatically converted: align its saved settings or use `world-provider: paper` for native prebuilt worlds. Owned worlds left with auto-load enabled are corrected to `auto-load: false` and saved through Multiverse. An existing unmanaged Bukkit world with a custom generator is not blindly wrapped; a prebuilt world loaded outside Multiverse with a custom generator is refused, and a generated one must match its actual built-in/VoidGen generator before wrapping. The optional adapter requires a working Multiverse save/load API; failures are reported and the plugin does not fall back to a different provider mid-run.

## Development and testing

- Unit tests live in `src/test` and run with `.\gradlew.bat test` (JUnit 6). `.\gradlew.bat clean build` runs the full build and tests.
- Manual playtest evidence is kept under `test-results/` (for example `g4/g4b2/d3-retest/screenshots`); it is not generated by Gradle, and the Gradle test report lives under `build/`.


See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup and contribution conventions.

## License

Last Stand is licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
