# Last Stand

A Paper zombie-defense minigame plugin. Players build defenses during the day, survive zombie waves at night, and protect the shop core.

[![CI](https://github.com/kub0san/last-stand/actions/workflows/ci.yml/badge.svg)](https://github.com/kub0san/last-stand/actions/workflows/ci.yml)
[![License: GPLv3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-25-orange.svg)
![Paper](https://img.shields.io/badge/Paper-26.3-lightgrey.svg)

## Overview

Last Stand runs a single match on one configured arena from a dedicated lobby. Players wait in the lobby, join the match queue before it starts, then alternate between a build phase and a zombie night: during the day players place defenses and prepare, at night zombies keep spawning and path toward the shop core until sunrise. The match ends when the configured nights are survived, the shop is destroyed, or no player is left standing; a short results summary is shown before participants return to the lobby. Players who arrive after a match starts stay in the lobby for the next one.

Global settings live in `config.yml`; map data lives in `plugins/LastStand/maps/<id>/map.yml`. There is no database, and placed blocks and saved inventories persist to `plugins/LastStand/state.yml` so they survive a crash. The plugin is unreleased (version `0.1.0`).

For the intended full-game direction (dedicated lobby, session/results lifecycle, base-first objective, assault waves, shop redesign, perks), see [GAME_DESIGN.md](GAME_DESIGN.md).

## Features

- **Dedicated lobby and match lifecycle** — players enter a configured persistent lobby world (never the survival overworld), join before a match starts, and see a victory/defeat results summary in chat before returning to the lobby. Saved inventories are restored through normal completion, stop, disconnect and crash recovery; the lobby world is protected from arena map operations.
- **Day/night match loop** — build by day, fight by night; nights end at sunrise on a countdown that grows longer each night, and the day/night switch fades the sky instead of jumping.
- **Ready vote** — during the day, players can ready up to skip the remaining day.
- **Zombie types** — Walkers (melee), Climbers (scale walls), Runners (fast, night 3+), Bombers (2 s fuse, night 7+) and the Brute boss (nights 5, 10 and 15), plus ten specials that replace walkers from night 2 on: Crawler, Armored, Spitter, Boomer, Toxic, Long Arm, Riot, Flamer, Electric and Guardian (see `config.yml` `zombies.disabled`).
- **Continuous horde** — zombies drip in every second all night, faster toward sunrise and with more players, capped by `match.max-alive`; the type mix scales with night number and zombie health increases each night; every fifth night brings a Brute at the midpoint.
- **Shop core** — has its own health pool; zombies damage it when they reach it.
- **Cash and shop** — personal cash for kills and nights survived; a shop emerald buys blocks, food, arrows, weapons, armor and shop repairs by day near the core.
- **Night modifiers** — from night 3 some nights add a twist: Thick Fog, Swarm or Climber Night. Thick Fog uses a depth-aware resource-pack post-effect (a light grey haze that thickens with distance), not particles or a potion effect; it is per-player, requires the resource pack, and keeps downed players in fog while OUT/spectators are clear.
- **Weapons** — the kit supplies an M9 pistol, bow/arrows, a Grenade Launcher (4 + 12), an M203 (single-shot, 1 + 12) and a Flamethrower; the shop sells the M1911 and Skorpion. The launchers share one explosion VFX design, guns use a carried reserve, and one shared ammo box restocks the team. Tune everything under `weapons` and `ammo` in `config.yml`.
- **Advancement toasts** — unlocking an achievement shows a genuine Minecraft advancement toast through a synthetic `laststand:` advancement definition, while vanilla advancements stay locked. Definitions are client-only and removed after the toast / on rejoin.
- **Bind key (F)** — during a match the offhand is locked and F becomes a context action: with a gun held it reloads (or refills when you are looking at the ammo box), and with the Shop emerald held it opens the shop. The action bar says what F would do.
- **Down / revive / bleed-out** — players who fall are downed, can be revived by teammates, and bleed out if nobody does.
- **Build rules and building pieces** — placement is limited to the arena bounds, a height limit, no-build zones and a material whitelist; the build tool can place wall/ramp/floor pieces as one piece when `building.pieces` is enabled.
- **Data-driven maps** — maps live in `maps/<id>/map.yml` with bounds, objectives, player/spawn groups, no-build zones and build materials. `active-map` selects the map; a bundled `testmap` is installed on clean setups. `/laststand maps` lists, inspects, selects, reloads and validates maps, and `/laststand maps regenerate` restores from pristine or performs a soft reset.
- **Admin/dev commands** — start (optionally dry), stop, skip, spawn zombies, status, ammobox, clear, reset, regenerate, map management and help. Map-preset/wall/setup commands were removed when maps became data-driven.

## Requirements

- **Required: [BetterModel](https://github.com/Toxicity188/BetterModel) (plugin id `BetterModel`) and [PacketEvents 2.15.1](https://www.spigotmc.org/resources/packetevents-api.80279/) (plugin id `packetevents`).** Last Stand declares both as hard dependencies (`depend` in `plugin.yml`) and does not shade them; install both before the server.
- **Paper 26.3** (`api-version: '26.3'` in `plugin.yml`).
- **Java 25** (the Gradle build uses a Java 25 toolchain).

## Installation

1. Build the jar (see [Building from source](#building-from-source)).
2. Place `LastStand-0.1.0.jar` in your server's `plugins/` folder together with BetterModel and PacketEvents.
3. Start the server once to generate `plugins/LastStand/config.yml` (the plugin disables with a clear lobby setup error until a dedicated lobby world is configured and loaded). On a clean setup the plugin also installs the bundled `maps/testmap/map.yml`. It loads the map named by `active-map` (default `testmap`) and ensures that map's world exists. If `maps/<id>/world` or `maps/<id>/pristine.zip` is present it uses that source; otherwise it creates an empty void world and logs a warning. Import a prebuilt world or pristine archive for full restoration.
4. Create and load a dedicated persistent lobby world (for example with Multiverse, or import its folder and add it to `bukkit.yml`), and set `lobby.world` plus `lobby.x/y/z/yaw/pitch` in `config.yml` to its spawn. The default is `laststand_lobby`; using a primary server world (`world`, `world_nether`, `world_the_end`) or leaving the lobby world unloaded is rejected at startup — there is no fallback. Then edit `config.yml` and/or map files as needed, and use `/laststand maps list`, `/laststand maps info <id>`, `/laststand maps select <id>`, `/laststand maps reload`, `/laststand maps validate <id>` and `/laststand maps regenerate`. Restart or reload the server.

The old flat config keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, `map-presets`) and the old `/laststand setup`, `testmap`, `firstmap`, `subwaymap` and `wall` commands are no longer part of the current model/commands. Maps are the source of truth.

## Building from source

Build and test with the Gradle wrapper from the repository root:

```powershell
.\gradlew.bat clean build
.\gradlew.bat test
```

The jar is written to `build/libs/LastStand-0.1.0.jar`. `runServer` starts a local Paper `26.3` test server via the `run-paper` plugin and copies PacketEvents into `run/plugins` automatically (Last Stand requires it). It does not install BetterModel, which is the other hard dependency: put a compatible BetterModel build in `run/plugins` before the first `runServer` (the build does not fetch it):

```powershell
.\gradlew.bat runServer
```

## Commands

All commands are under `/laststand` (alias `/lstand`). Players can use `join`, `leave`, `ready`, `advancements` and `help`; every other command group requires `laststand.admin`. Tab completion suggests the subcommands you can use and their arguments (zombie types, modifiers, map ids, numbers).

| Command | Description |
|---------|-------------|
| `/laststand join` | Join the match queue (only while no match is running) |
| `/laststand leave` | Leave the match |
| `/laststand ready` | Toggle ready to skip the rest of the day |
| `/laststand advancements` | Open your advancement progress |
| `/laststand perk` | Open the lobby perk menu (one perk per category; saves to your profile) |
| `/laststand match start [dry]` | Start a match; `dry` runs without players (console-friendly) |
| `/laststand match stop` | Stop the current match |
| `/laststand match skip` | Skip the current day |
| `/laststand match status` | Show phase, night, shop health, map/world, placed blocks and live zombies |
| `/laststand match modifier <none\|fog\|swarm\|climbers>` | Force tonight's night modifier (day only; refused when `modifiers.enabled` is false) |
| `/laststand zombies spawn <type> [count]` | Spawn zombies (`WALKER`, `CLIMBER`, `RUNNER`, `BOMBER`, `BOSS` or any special, 1–50 at a time) |
| `/laststand zombies clear` | Remove all live zombies |
| `/laststand maps` | Manage data-driven maps (group help) |
| `/laststand maps list` | List every map |
| `/laststand maps info <id>` | Show one map's definition |
| `/laststand maps select <id>` | Activate another map |
| `/laststand maps reload` | Reload map definitions from disk |
| `/laststand maps validate <id>` | Validate one map's definition |
| `/laststand maps regenerate` | Restore the active map from pristine source, or soft-reset it (lobby only) |
| `/laststand arena reset` | Remove zombies and all player-placed blocks (lobby only) |
| `/laststand debug status` | Show match and world state |
| `/laststand debug ammobox` | Show the shared ammo box stock and print the `map.yml` lines for your position |
| `/laststand help [topic\|command]` | List the subcommands/topics you can use, or show one |

`/laststand maps` subcommands: `list`, `info <id>`, `select <id>`, `reload`, `validate <id>`, and `regenerate` (restore/soft-reset the active map). Map selection/reload/validate/regenerate are admin actions; selecting a map or regenerating requires the lobby. Maps are loaded from `maps/<id>/map.yml`; `/laststand maps select` changes `active-map`. There are no map-preset overwrite commands — edit the map file or select another map.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `laststand.admin` | op | Use admin/dev commands (match, zombies, maps, arena, debug and admin help topics) |
| `laststand.bypass` | op | Ignore building rules while in creative mode |

## Configuration

`config.yml` is generated in `plugins/LastStand/` on first run. The authoritative defaults and every nested key are in `src/main/resources/config.yml`; copy/merge that file when upgrading. Current global areas:

| Area | Keys |
|------|------|
| Lobby/runtime | `lobby.world`, `lobby.x`, `lobby.y`, `lobby.z`, `lobby.yaw`, `lobby.pitch`, `active-map` |
| Match | `match.results-seconds`, `match.nights`, `match.day-seconds`, `match.night-base-seconds`, `match.night-growth-seconds`, `match.night-max-seconds`, `match.night-spawn-delay-seconds`, `match.shop-health`, `match.shop-hit`, `match.max-alive`, `match.revive-seconds`, `match.bleed-seconds` |
| Stragglers/building/instructions | `stragglers.glow-seconds`, `stragglers.remove-seconds`, `building.pieces`, `instructions.first-join`, `instructions.dawn-tips` |
| Boss/shop/modifiers/advancements/hud | `boss.scale`, `shop.range`, `shop.night-bonus`, `modifiers.enabled`, `modifiers.from-night`, `advancements.enabled`, `advancements.vanilla`, `hud.boss-bar`, `hud.sidebar`, `hud.tab`, `hud.notices` |
| Zombies/resource pack/ammo | `zombies.disabled`, `zombies.spawn-animation-ticks`, `zombies.step-height`, `resource-pack.enabled`, `resource-pack.port`, `resource-pack.host`, `ammo.box.capacity`, `ammo.box.refill-seconds`, `ammo.box.range`, `ammo.box.price-per-unit`, `ammo.box.min-lot` |
| Weapons | `weapons.model-effects`, `weapons.grenade-launcher.*`, `weapons.m203.*`, `weapons.flamethrower.*`, `weapons.m9.*`, `weapons.m1911.*`, `weapons.skorpion.*` |

Notable current settings: `lobby.*` names the dedicated persistent lobby world and its exact spawn (no fallback to `world`); `match.results-seconds` sets how long the results summary stays before everyone returns to the lobby; `match.max-alive` caps the living horde; `match.night-spawn-delay-seconds` delays the first spawns after night starts; `ammo.box` configures the shared team resupply; `weapons.<gun>` configures magazine/reserve/reload/damage/range/spread; `building.pieces` enables piece building; `advancements.vanilla` controls vanilla advancement locking; `hud.*` controls the boss bar/sidebar/tab/notices.

### Map files (`maps/<id>/map.yml`)

Each map is self-contained; the global config only selects it with `active-map` and defines the lobby. The bundled `testmap` (`src/main/resources/maps/testmap/map.yml`) is the reference shape:

```yaml
schema: 1
id: testmap
display-name: "Test Map"
world:
  name: laststand_testmap
bounds:
  - min: [-5, 95, -55]
    max: [5, 115, 15]
objectives:
  core:
    at: [0, 100, 10]
    reach: 1.8
  ammo-box: { at: [2, 100, 9], yaw: 180 }
player-spawns:
  - at: [0, 100, 7]
    yaw: 180
    surface: { mode: derive, headroom: 2, max-rise: 4, max-drop: 6 }
spawn-groups:
  - id: main
    locations:
      - [0, 100, -45]
    radius: 2
    weight: 1
    no-build: true
    from-night: 1
    to-night: 99
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
    surface: { mode: derive, headroom: 3, max-rise: 4, max-drop: 6, tolerance: 8 }
no-build:
  - min: [-4, 95, 5]
    max: [4, 115, 14]
build:
  materials:
    OAK_PLANKS: 10
    COBBLESTONE: 18
    STONE_BRICKS: 24
  max-height: 110
```

Field notes:

- `schema` is the map format version (currently `1`). `id`/`display-name` identify the map; `world.name` is the Bukkit world name.
- `bounds` is a list containing one inclusive arena cuboid (`min`/`max`). Build limits and automatic no-build pads are constrained by it.
- `objectives.core.at`/`reach` define the shop core; `objectives.ammo-box.at`/`yaw` is optional (defaults near the core).
- `player-spawns`: the first entry is the player spawn. `surface` is the vertical search (`mode`, `headroom`, `max-rise`, `max-drop`) used at runtime and for the automatic player-spawn no-build pad. The entry's `yaw` is the spawn facing.
- `spawn-groups`: `id`, `locations` (or `at`), `radius` (automatic no-build pad radius), `weight`, `no-build` (enable the automatic pad), `from-night`/`to-night`, optional `zombie-types`/`modifiers`, and `surface` (`mode`, `headroom`, `max-rise`, `max-drop`, `tolerance`) for zombie spawn resolution. The automatic pad extends from `location.y - maxDrop` to the arena top and covers the group radius; the player spawn gets a small pad from its surface range. Negative surface limits are rejected.
- `no-build` is an explicit list of cuboids; it is additive with the automatic spawn pads.
- `build.materials` maps a block to its toughness/claw hits; `build.max-height` is the build ceiling.
- World source: `maps/<id>/world` or `maps/<id>/pristine.zip`. If neither exists, an empty void world is created and `/laststand maps regenerate` can only soft-reset. `/laststand maps regenerate` restores from pristine when available, or soft-resets and re-acquires arena chunk tickets.

The old flat keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, global `no-build`, `map-presets`) are not the map model; use `maps/<id>/map.yml`.

## Development and testing

- Unit tests live in `src/test` and run with `.\gradlew.bat test` (JUnit 6). `.\gradlew.bat clean build` runs the full build and tests.
- Manual playtest evidence is kept under `test-results/` (for example `g4/g4b2/d3-retest/screenshots`); it is not generated by Gradle, and the Gradle test report lives under `build/`.
- `IMPLEMENTATION_GUIDE.md`, `IMPLEMENTATION_GUIDE_STEP2.md` and `TESTING_PLAN.md` document implementation and manual test plans.

See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup and contribution conventions.

## License

Last Stand is licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
