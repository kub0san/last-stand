# AGENTS.md

## Commands (Windows; CI uses `./gradlew` on Ubuntu)
- Build + test (CI gate): `.\gradlew.bat build` (compiles, runs JUnit tests, writes `build/libs/LastStand-0.1.0.jar`).
- Tests only: `.\gradlew.bat test`
- Integration tests: `.\gradlew.bat integrationTest` (boots a real Paper server in a temp dir with downloaded Paper/PacketEvents/BetterModel jars; explicit only — never part of `build`/`check`; server logs land in `build/it-logs/`).
- Local Paper server: `.\gradlew.bat runServer` (Paper `26.3`, runs from `run/`).
- Use the Gradle wrapper (`gradlew`/`gradlew.bat`), not a system Gradle.

## Build / release facts
- Single-module Paper plugin (`rootProject.name=LastStand`, Java 25 toolchain, Gradle 9.9.4). Version is only in `build.gradle.kts`; `src/main/resources/plugin.yml` expands `${version}`.
- CI (`.github/workflows/ci.yml`) runs wrapper validation + `./gradlew build`, then asserts exactly one jar named `<rootProject.name>-<version>.jar` containing `plugin.yml`. Keep those in sync.
- Runtime deps are `compileOnly` (never shaded) and declared in `plugin.yml` `depend`: BetterModel (`BetterModel`) and PacketEvents 2.15.1 (`packetevents`). Also compileOnly: Paper API `26.3`.
- `runServer` (the `xyz.jpenilla.run-paper` task, pinned to Paper `26.3`) starts the local test server from `run/` and has **no** `copyPacketEvents` task/dependency. It installs neither PacketEvents nor BetterModel; put the full shaded PacketEvents server plugin and a compatible BetterModel jar in `run/plugins/` before the first run (see README).
- `resourcepack/` (excluding `README.md`) is zipped by `resourcePackZip` into generated resources and wired into `processResources`/`processTestResources`; the pack ships inside the plugin jar.

## Architecture (read before editing)
- Entry point: `dev.laststand.LastStandPlugin` (`src/main/java/dev/laststand/LastStandPlugin.java`) — manually wires services/listeners on enable and tears them down on disable. No DI framework.
- `dev.laststand.core` = pure Java, **no Bukkit/Paper** (package comment: "No Bukkit"). Put deterministic rules/parsing/math here and cover with unit tests.
- Bukkit/Paper integration lives in `game/` (match state/HUD/shop/listeners), `arena/`, `weapon/`, `zombie/`, `map/`, `pack/`, `packet/`, `store/`, `ammo/`, `model/`. `dev.laststand.command` handles `/laststand`.
- Map data is data-driven: runtime maps load from `plugins/LastStand/maps/<id>/map.yml` (`active-map` in global config selects). Old flat map keys / old setup commands are obsolete (see README).

## Tests
- JUnit 6 (`org.junit.jupiter`, BOM `6.1.3`) under `src/test/java/dev/laststand/`; mostly small pure unit tests mirroring `core/`. No Gradle Paper-server/integration harness.
- `test-results/` is for manual in-game round evidence (not Gradle-generated); add round evidence there when gameplay behavior changes rather than deleting old evidence.

## Conventions / gotchas
- `src/main/resources/config.yml` is the authoritative default key set. When behavior, commands, or config changes, update README command/config tables and `CHANGELOG.md` (see `CONTRIBUTING.md`). Keep changes scoped; note local `.\gradlew.bat build` result in PRs.
- Keep Java sources UTF-8 (`tasks.withType<JavaCompile>` sets it).
- Do not commit `build/`, `run/`, IDE metadata, or local scratch (`.planning/`, `.superpowers/`, `.scratch/`, `.snapshots/`, `.workbuddy-ai/`, JVM crash logs) — see `.gitignore`. `run/` is the local test-server working dir.
- CI also runs on a weekly schedule and Dependabot manages Gradle/GitHub Actions updates (`.github/dependabot.yml`).
