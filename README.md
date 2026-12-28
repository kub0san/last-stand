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
- **Deployable utilities** — the Utilities category includes one-night Sentry Guns, Tripmines and Floodlights. Right-click the ground with one to deploy it; each type has a team-wide active cap. Sentries burn through a limited ammo pool, Tripmines arm for a moment and then detonate once when a zombie steps close, and Floodlights grant nearby allies night vision while slowing and revealing zombies in their radius. All deployed utilities are removed at sunrise, on match end, and on plugin disable. Tuning, caps and toggles live under `utilities` in `config.yml`.
- **Night modifiers** — from night 3 some nights add a twist: Thick Fog, Swarm or Climber Night.
- **Weapons** — the kit supplies an M9 pistol, bow/arrows, a Grenade Launcher (4 + 12), an M203 (single-shot, 1 + 12) and a Flamethrower; the shop sells the M1911 and Skorpion. The launchers share one explosion VFX design, guns use a carried reserve, and one shared ammo box restocks the team. Tune everything under `weapons` and `ammo` in `config.yml`.
- **Advancement toasts and tab** — unlocking an achievement shows a genuine Minecraft advancement toast and fills one persistent `laststand:root` tab in the vanilla advancements screen (press L), with all seven catalog nodes laid out in three lanes and lifetime progress. `/laststand advancements` remains the have/goal counter view. Vanilla advancements stay locked; synthetic definitions are client-only and refreshed on rejoin or cleared when advancements are disabled.
- **Bind key (F)** — during a match the offhand is locked and F becomes a context action: it refills at the ammo box when aimed at it, otherwise reloads a held gun, otherwise opens the shop when standing in range by day. The action bar says what F would do.
- **Down / revive / bleed-out** — players who fall are downed, can be revived by teammates, and bleed out if nobody does.
- **Build rules and building pieces** — placement is limited to the arena bounds, a height limit, no-build zones and a material whitelist; the build tool can place wall/ramp/floor pieces as one piece when `building.pieces` is enabled.
- **Data-driven maps** — maps live in `maps/<id>/map.yml` with bounds, objectives, player/spawn groups, no-build zones and build materials. `active-map` selects the map; a bundled `testmap` is installed on clean setups. `/laststand map` lists, inspects, selects, reloads and validates maps, and `/laststand regenerate` restores from pristine or performs a soft reset.
- **Admin/dev commands** — start (optionally dry), stop, skip, spawn zombies, status, ammobox, clear, reset, regenerate, map management and help. Map-preset/wall/setup commands were removed when maps became data-driven.

## Requirements

- **Required: [BetterModel](https://github.com/Toxicity188/BetterModel) (plugin id `BetterModel`) and [PacketEvents 2.15.1](https://www.spigotmc.org/resources/packetevents-api.80279/) (plugin id `packetevents`).** Last Stand declares both as hard dependencies (`depend` in `plugin.yml`) and does not shade them; install both before the server.
- **Paper 26.3** (`api-version: '26.3'` in `plugin.yml`).
- **Java 25** (the Gradle build uses a Java 25 toolchain).

## Installation

1. Build the jar (see [Building from source](#building-from-source)).
2. Place `LastStand-0.1.0.jar` in your server's `plugins/` folder together with BetterModel and PacketEvents.
3. Start the server once to generate `plugins/LastStand/config.yml`. On a clean setup the plugin also installs the bundled `maps/testmap/map.yml`. It loads the map named by `active-map` (default `testmap`) and ensures that map's world exists. If `maps/<id>/world` or `maps/<id>/pristine.zip` is present it uses that source; otherwise it creates an empty void world and logs a warning. Import a prebuilt world or pristine archive for full restoration.
4. Edit `config.yml` and/or map files as needed, then use `/laststand map list`, `/laststand map info <id>`, `/laststand map select <id>`, `/laststand map reload`, `/laststand map validate <id>` and `/laststand regenerate`. Restart or reload the server.

The old flat config keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, `map-presets`) and the old `/laststand setup`, `testmap`, `firstmap`, `subwaymap` and `wall` commands are no longer part of the current model/commands. Maps are the source of truth.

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

All commands are under `/laststand` (alias `/lstand`). Players can use `join`, `leave`, `ready`, `advancements` and `help`; every other subcommand requires `laststand.admin`. Tab completion suggests the subcommands you can use and their arguments (zombie types, modifiers, map ids, materials, numbers).

| Command | Description |
|---------|-------------|
| `/laststand join` | Join the match |
| `/laststand leave` | Leave the match |
| `/laststand ready` | Toggle ready to skip the rest of the day |
| `/laststand advancements` | Open your have/goal advancement counter (tip: press L for the native tab) |
| `/laststand match start [dry]` | Start a match; `dry` runs without players (console-friendly) |
| `/laststand match stop` | Stop the current match |
| `/laststand match skip` | Skip the current day |
| `/laststand match status` | Show phase, night, shop health, map/world, placed blocks and live zombies |
| `/laststand match modifier <none\|fog\|swarm\|climbers>` | Force tonight's night modifier (day only; refused when `modifiers.enabled` is false) |
| `/laststand zombies spawn <type> [count]` | Spawn zombies (`WALKER`, `CLIMBER`, `RUNNER`, `BOMBER`, `BOSS` or any special, 1–50 at a time) |
| `/laststand zombies clear` | Remove all live zombies |
| `/laststand maps list\|info\|select\|reload\|validate\|regenerate\|edit [args]` | Manage data-driven maps (`info`/`validate` take an id, `select` takes an id; `edit` provides authoring + preview subcommands) |
| `/laststand arena ammobox` | Show the shared ammo box stock and print the `map.yml` lines for your position |
| `/laststand arena reset` | Remove zombies and all player-placed blocks (lobby only) |
| `/laststand arena regenerate` | Restore the active map from pristine source, or soft-reset it (lobby only) |
| `/laststand debug <status\|ammobox\|item\|zombie\|map\|night\|shop\|modifier\|reset> [args]` | Diagnostics and deterministic test hooks (alias `/laststand test`): `item <weapon> [ammo] [player]` gives a gun with clamped magazine/reserve (player name required from console), `zombie <type> [count]` spawns variants, `map <id>` switches maps, `night [n]` starts night `n` or toggles day/night, `shop <item>` simulates a purchase without a player, `modifier <none\|fog\|swarm\|climbers\|roll>` forces or rolls tonight's modifier, `reset` stops and clears match state, zombies, blocks and utilities |
| `/laststand help [topic]` | List the subcommands/topics you can use, or show one |

`/laststand maps` subcommands: `list`, `info <id>`, `select <id>`, `reload`, `validate <id>`, `regenerate` (restore/soft-reset the active map), and `edit <subcommand> <id>` for admin authoring: `set-core`, `add-spawn` (your position + facing), `remove-spawn <index>`, `add-region <region> [radius]`, `remove-region <region>`, and `preview [seconds]` (particle wireframe of bounds, spawns, regions; 1–60 s). Position-based edits use your current location; every edit validates the resulting definition before replacing `map.yml` and then reloads map definitions. Edits use a full YAML rewrite, so comments and formatting are not preserved. Map selection/reload/validate/regenerate/edit are admin actions; selecting a map or regenerating requires the lobby. Maps are loaded from `maps/<id>/map.yml`; `/laststand maps select` changes `active-map`. There are no map-preset overwrite commands — edit the map file or select another map.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `laststand.admin` | op | Use admin/dev subcommands (start, stop, skip, spawn, modifier, status, ammobox, clear, reset, regenerate, map, admin help topics) |
| `laststand.bypass` | op | Ignore building rules while in creative mode |

## Configuration

`config.yml` is generated in `plugins/LastStand/` on first run. The authoritative defaults and every nested key are in `src/main/resources/config.yml`; copy/merge that file when upgrading. Current global areas:

| Area | Keys |
|------|------|
| Map/runtime | `active-map`, `lobby.world`, `lobby.x`, `lobby.y`, `lobby.z`, `lobby.yaw`, `lobby.pitch` |
| Match | `match.nights`, `match.day-seconds`, `match.night-base-seconds`, `match.night-growth-seconds`, `match.night-max-seconds`, `match.night-spawn-delay-seconds`, `match.shop-health`, `match.shop-hit`, `match.max-alive`, `match.revive-seconds`, `match.bleed-seconds` |
| Stragglers/building/instructions | `stragglers.glow-seconds`, `stragglers.remove-seconds`, `building.pieces`, `instructions.first-join`, `instructions.dawn-tips` |
| Boss/shop/modifiers/advancements/hud | `boss.scale`, `shop.range`, `shop.night-bonus`, `modifiers.enabled`, `modifiers.from-night`, `advancements.enabled`, `advancements.vanilla`, `hud.boss-bar`, `hud.sidebar`, `hud.tab`, `hud.notices` |
| Zombies/resource pack/ammo | `zombies.disabled`, `zombies.spawn-animation-ticks`, `zombies.step-height`, `resource-pack.enabled`, `resource-pack.port`, `resource-pack.host`, `resource-pack.require-explicit-host`, `ammo.box.capacity`, `ammo.box.refill-seconds`, `ammo.box.range`, `ammo.box.price-per-unit`, `ammo.box.min-lot` |
| Utilities | `utilities.models`, `utilities.sentry.*`, `utilities.tripmine.*`, `utilities.floodlight.*` |
| Weapons | `weapons.model-effects`, `weapons.grenade-launcher.*`, `weapons.m203.*`, `weapons.flamethrower.*`, `weapons.m9.*`, `weapons.m1911.*`, `weapons.skorpion.*` |

Notable current settings: `match.max-alive` caps the living horde; `match.night-spawn-delay-seconds` delays the first spawns after night starts; `ammo.box` configures the shared team resupply; `weapons.<gun>` configures magazine/reserve/reload/damage/range/spread; `utilities.<type>` toggles each device and tunes its cap/combat values (`utilities.models` switches between BetterModel models and vanilla fallbacks); `shop.prices.<item-id>` overrides any shop price; `building.pieces` enables piece building; `advancements.vanilla` controls vanilla advancement locking; `hud.*` controls the boss bar/sidebar/tab/notices.

### Map files (`maps/<id>/map.yml`)

Each map is self-contained; the global config only selects it with `active-map` and defines the hub. A minimal current example (the bundled test map) looks like:

```yaml
id: testmap
world:
  name: laststand_testmap
bounds:
  min: [-5, 95, -55]
  max: [5, 115, 15]
objectives:
  core:
    at: [0, 100, 10]
    reach: 1.8
  ammo-box: { at: [0, 100, 5], yaw: 180 }
player-spawns:
  strategy: spread
  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
  locations:
    - at: [0, 100, 7]
      yaw: 180
      pitch: 0
    - at: [3, 100, 7]
      yaw: 180
      pitch: 0
spawn-groups:
  - id: main
    locations: [[0, 100, -45]]
    radius: 2
    weight: 1
    no-build: true
    from-night: 1
    to-night: 99
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
    surface: { headroom: 3, max-rise: 4, max-drop: 6, tolerance: 8 }
no-build:
  - min: [-4, 95, 5]
    max: [4, 115, 14]
build:
  materials:
    OAK_PLANKS: 10
    COBBLESTONE: 18
  max-height: 110
```

Field notes:

- `bounds` is the inclusive arena cuboid. Build limits and automatic no-build pads are constrained by it.
- `objectives.core.at`/`reach` define the shop core; `objectives.ammo-box.at`/`yaw` is optional (defaults near the core).
- `player-spawns`: one or more spawn points. Map form: `strategy` (`spread` — default — hands players to spawn points in turn so nobody shares a point until every point is used; `random` picks independently per player), `surface` (`headroom`, `max-rise`, `max-drop`) for the vertical search used at runtime and for the automatic no-build pads, and `locations` (`at: [x, y, z]`, optional `yaw`, optional `pitch` in -90..90). The legacy list form (`player-spawns: [{at, yaw, surface}]`) and `player-spawn: [x, y, z]` are still accepted; the first location is the primary spawn. Every spawn must be inside `bounds` and have a safe surface; each gets its own automatic no-build pad. Players keep their assigned spawn for respawns and the next day.
- `spawn-groups`: `id`, `locations` (or `at`), `radius` (automatic no-build pad radius), `weight`, `no-build` (enable the automatic pad), `from-night`/`to-night`, optional `zombie-types`/`modifiers`, optional `min-players`/`max-players`/`max-alive` spawn conditions, and `surface` (`headroom`, `max-rise`, `max-drop`, `tolerance`) for zombie spawn resolution. The automatic pad extends from `location.y - maxDrop` to the arena top and covers the group radius; the player spawn gets a small pad from its surface range. Negative surface limits are rejected.
- `objects` (optional) declares interactive map objects: each entry needs `id`, `type`, `location: [x, y, z]` and optional `settings` (arbitrary key/value map for the gameplay system that owns that type) and `no-build-pad` (default `1`, `0` disables). Locations must be inside `bounds` and ids unique; each object's pad is added to the automatic no-build zones. Map definitions store this data only — gameplay behavior lives in the systems that query `MapDefinition.objectsOfType(type)`.
- `environment` (optional) customizes atmosphere: `time-offset` (`0..23999` ticks added to the match sky clock, so the map shifts lighting without taking over the day/night cycle), `weather` (`CLEAR`, `RAIN` or `THUNDER`, fixed on world bind), `fog` (optional visual effect identifier), `ambient-sounds` (list of sound keys) and `ambient-range` (blocks for proximity-aware ambience, default 32). Visual/audio fields are descriptive data for a separate ambience system; the world lifecycle applies only weather and initial time.
- `no-build` is an explicit list of cuboids; it is additive with the automatic spawn pads.
- `base` (optional) customizes the defendable base around the core: `health` (shop health override applied at match start; omit to use the configured `match.shop-health`), `repair-radius` (blocks around the core where the direct base repair interaction may happen; shop-menu repairs keep using `shop.range`) and `no-build-pad` (radius of an automatic no-build pad around the core; must stay inside `bounds`). When absent the configured defaults apply and no extra pad is added.
- `build.materials` maps a block to its toughness/claw hits; `build.max-height` is the build ceiling.
- World source: `maps/<id>/world` or `maps/<id>/pristine.zip`. If neither exists, an empty void world is created and `/laststand regenerate` can only soft-reset. `/laststand regenerate` restores from pristine when available, or soft-resets and re-acquires arena chunk tickets.

The old flat keys (`world`, `arena.min/max`, `core`, `spawns`, `blocks`, `player-spawn`, global `no-build`, `map-presets`) are not the map model; use `maps/<id>/map.yml`.

## Development and testing

- Unit tests live in `src/test` and run with `.\gradlew.bat test` (JUnit 6). `.\gradlew.bat clean build` runs the full build and tests.
- Manual playtest evidence is kept under `test-results/` (for example `g4/g4b2/d3-retest/screenshots`); it is not generated by Gradle, and the Gradle test report lives under `build/`.


See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup and contribution conventions.

## License

Last Stand is licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
