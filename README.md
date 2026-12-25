# Last Stand

A Paper zombie-defense minigame plugin. Players build defenses during the day, survive zombie waves at night, and protect the shop core.

[![CI](https://github.com/kub0san/last-stand/actions/workflows/ci.yml/badge.svg)](https://github.com/kub0san/last-stand/actions/workflows/ci.yml)
[![License: GPLv3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
![Java](https://img.shields.io/badge/Java-25-orange.svg)
![Paper](https://img.shields.io/badge/Paper-26.3-lightgrey.svg)

## Overview

Last Stand runs a single match on one configured arena. A match alternates between a build phase and a zombie night: during the day players place defenses and prepare, at night zombies keep spawning and path toward the shop core until sunrise. The match ends when the configured nights are survived, the shop is destroyed, or no player is left standing.

The plugin is unreleased (version `0.1.0`). Everything is configured through `config.yml`; there is no database, and placed blocks and saved inventories persist to `plugins/LastStand/state.yml` so they survive a crash.

## Features

- **Day/night match loop** — build by day, fight by night; nights end at sunrise on a countdown that grows longer each night, and the day/night switch fades the sky instead of jumping.
- **Ready vote** — during the day, players can ready up to skip the remaining day.
- **Zombie types** — Walkers (melee), Climbers (scale walls), Runners (fast, night 3+), Bombers (2 s fuse, night 7+) and the Brute boss (nights 5, 10 and 15), plus ten specials that replace walkers from night 2 on: Crawler, Armored, Spitter, Boomer, Toxic, Long Arm, Riot, Flamer, Electric and Guardian (see `config.yml` `zombies.disabled`).
- **Continuous horde** — zombies drip in every second all night, faster toward sunrise and with more players, capped by `match.max-alive`; the type mix scales with night number and zombie health increases each night; every fifth night brings a Brute at the midpoint.
- **Shop core** — has its own health pool; zombies damage it when they reach it.
- **Cash and shop** — personal cash for kills and nights survived; a shop emerald buys blocks, food, arrows, weapons, armor and shop repairs by day near the core.
- **Night modifiers** — from night 3 some nights add a twist: Thick Fog, Swarm or Climber Night.
- **Weapons** — the kit supplies a Grenade Launcher (4-round, ballistic arc, area blast), an M203 (single-shot, bigger harder-hitting blast, 1 + 12 rounds) and a Flamethrower (short-range cone with burn over time); all only hurt the horde, never blocks or players, and the launchers share one explosion VFX design. Guns reload from a carried reserve, which players refill from one shared ammo box; tune it under `weapons` and `ammo` in `config.yml`.
- **Advancement toasts** — unlocking an achievement shows a genuine Minecraft advancement toast through a synthetic `laststand:` advancement definition, while vanilla advancements stay locked. Definitions are client-only and removed after the toast / on rejoin.
- **Bind key (F)** — during a match the offhand is locked and F becomes a context action: with a gun held it reloads (or refills when you are looking at the ammo box), and with the Shop emerald held it opens the shop. The action bar says what F would do.
- **Down / revive / bleed-out** — players who fall are downed, can be revived by teammates, and bleed out if nobody does.
- **Build rules** — placement is limited to the arena bounds, a height limit, no-build zones and a material whitelist.
- **Map presets** — `testmap` (flat default arena), `firstmap` (arena with shop hall, lanes and cover) and `subwaymap` (underground subway station).
- **Admin/dev commands** — start (optionally as a dry run), stop, skip day, spawn zombies, place a wall, inspect status, clear zombies and reset placed blocks.

## Requirements

- **Required: [PacketEvents 2.15.1](https://www.spigotmc.org/resources/packetevents-api.80279/)** (plugin id `packetevents`). Last Stand declares it a hard dependency (`depend` in `plugin.yml`), so the server refuses to load Last Stand without it. PacketEvents is not shaded: the server installs and owns its lifecycle.
- **Paper 26.3** (`api-version: '26.3'` in `plugin.yml`).
- **Java 25** (the Gradle build uses a Java 25 toolchain).

## Installation

1. Build the jar (see [Building from source](#building-from-source)).
2. Place `LastStand-0.1.0.jar` in your server's `plugins/` folder.
3. Start the server once to generate `plugins/LastStand/config.yml`. With the shipped `world: auto` the plugin creates and owns a void world named `laststand` on boot; run `/laststand setup [testmap\|firstmap\|subwaymap]` to build a map and lock the world down. To keep using an existing world instead, set `world` to its name and adjust the arena coordinates.
4. Restart or reload the server.

## Building from source

Build and test with the Gradle wrapper from the repository root:

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

The jar is written to `build/libs/LastStand-0.1.0.jar`. `runServer` starts a local Paper `26.3` test server via the `run-paper` plugin and copies PacketEvents into `run/plugins` automatically (Last Stand now requires it):

```powershell
.\gradlew.bat runServer
```

## Commands

All commands are under `/laststand` (alias `/lstand`). `join`, `leave`, `ready` and `help` are available to players; every other subcommand requires `laststand.admin`. Tab completion suggests the subcommands you can use and their arguments (zombie types, modifiers, materials, numbers).

| Command | Description |
|---------|-------------|
| `/laststand join` | Join the match |
| `/laststand leave` | Leave the match |
| `/laststand ready` | Toggle ready to skip the rest of the day |
| `/laststand start [dry]` | Start a match; `dry` runs without players (console-friendly) |
| `/laststand stop` | Stop the current match |
| `/laststand skip` | Skip the current day |
| `/laststand modifier <none\|fog\|swarm\|climbers>` | Force tonight's night modifier (day only; refused when `modifiers.enabled` is false) |
| `/laststand status` | Show phase, night, shop health, placed blocks and live zombies |
| `/laststand spawn <type> [count]` | Spawn zombies (`WALKER`, `CLIMBER`, `RUNNER`, `BOMBER`, `BOSS` or any special, 1–50 at a time) |
| `/laststand wall <z> <height> [material]` | Place a wall across the arena at `z` |
| `/laststand clear` | Remove all live zombies |
| `/laststand reset` | Remove zombies and all player-placed blocks (lobby only) |
| `/laststand testmap` | Build the flat test arena (lobby only) |
| `/laststand firstmap` | Build the first map preset (lobby only) |
| `/laststand subwaymap` | Build the subway map preset (lobby only) |
| `/laststand setup [testmap\|firstmap\|subwaymap]` | Lock the world down and build a map preset (default `subwaymap`; lobby only) |
| `/laststand help [topic]` | List the subcommands you can use, or show one topic |

The map presets overwrite blocks inside the configured arena. Run them in the lobby before starting a match, and only when `map-presets: true` (they are refused otherwise). They only ever write in the arena world.

## Permissions

| Permission | Default | Description |
|------------|---------|-------------|
| `laststand.admin` | op | Use admin/dev subcommands (start, stop, skip, map presets, spawn, wall, status, clear, reset) |
| `laststand.bypass` | op | Ignore building rules while in creative mode |

## Configuration

`config.yml` is generated in `plugins/LastStand/` on first run:

| Key | Default | Purpose |
|-----|---------|---------|
| `world` | `auto` | `auto` = the plugin-owned void world `laststand` (created if missing); or an existing world name, which keeps the old behaviour |
| `world-settings.lock-gamerules` | `true` | Apply the reviewed gamerule lockdown (no natural regen/fall damage/mob spawns/fire/weather cycle, no raids, keep inventory, ...) to the plugin-owned world only |
| `arena.min` / `arena.max` | see file | Arena bounds (`[x, y, z]`) |
| `core` | `[0, 100, 0]` | Shop core position that zombies walk to |
| `no-build` | see file | List of cuboids where blocks cannot be placed |
| `spawns` | see file | Zombie spawn points (`at` + `radius`) |
| `blocks` | see file | Allowed building materials and the claw hits needed to break each |
| `player-spawn` | `[0, 100, 8]` | Player spawn/spectate position |
| `match.nights` | `15` | Nights to survive |
| `match.day-seconds` | `60` | Length of each build phase |
| `match.night-base-seconds` | `60` | Night 1 length |
| `match.night-growth-seconds` | `24` | Seconds added to each following night |
| `match.night-max-seconds` | `400` | Night length cap (~6.6 min) |
| `match.shop-health` | `1000` | Shop core health |
| `match.shop-hit` | `5` | Damage a zombie deals to the shop |
| `match.max-alive` | `30` | Maximum simultaneous zombies |
| `match.revive-seconds` | `5` | Time needed to revive a downed player |
| `match.bleed-seconds` | `30` | Bleed-out time before a downed player is out |
| `stragglers` | see file | Seconds idle before a straggler glows (`45`) and is removed (`90`) |
| `map-presets` | `true` | Allow `testmap`/`firstmap`/`subwaymap` to overwrite the arena |
| `boss.scale` | `1.4` | Brute size; lower it (`1.0`) on maps with low ceilings |
| `shop.range` | `12` | Maximum distance from the core to use the shop |
| `shop.night-bonus` | `100` | Cash for surviving a night |
| `shop.prices.*` | optional | Per-item price overrides (`planks`, `cobble`, `bricks`, `arrows`, `bread`, `sword`, `crossbow`, `armor`, `repair`) |
| `rewards.*` | optional | Kill reward overrides per zombie type (`walker`, `climber`, `runner`, `bomber`, `boss`) |
| `modifiers.enabled` | `true` | Enable night modifiers |
| `modifiers.from-night` | `3` | First night a modifier can appear |
| `zombies.disabled` | `[]` | Special types that never spawn (`crawler`, `armored`, `spitter`, `boomer`, `toxic`, `longarm`, `riot`, `flamer`, `electric`, `guardian`) |
| `zombies.spawn-animation-ticks` | `20` | Ticks a zombie spends emerging from the ground; `0` spawns it instantly |
| `resource-pack.enabled` | `true` | Serve the bundled resource pack and push it to joining players |
| `resource-pack.port` | `34367` | Port of the self-hosted pack HTTP responder |
| `resource-pack.host` | `""` | Address clients can reach; empty auto-detects; set `127.0.0.1` explicitly for local testing |

## Development and testing

- Unit tests live in `src/test` and run with `.\gradlew.bat test` (JUnit 5).
- `test-results/` contains tracked evidence from manual in-game test rounds (`MASTER_TEST_PLAN.md`, `LEDGER.md`, `defects.md` and per-round logs). It is not generated by Gradle, and the Gradle `test` report lives under `build/`.
- `IMPLEMENTATION_GUIDE.md`, `IMPLEMENTATION_GUIDE_STEP2.md` and `TESTING_PLAN.md` document the implementation and the manual test plan.

See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup and contribution conventions.

## License

Last Stand is licensed under the GNU General Public License v3.0 — see [LICENSE](LICENSE).
