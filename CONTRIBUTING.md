# Contributing to Last Stand

## Build setup

- **JDK 25** is required to build (the Gradle build sets a Java 25 toolchain). Locally the JDKs live under `C:\Tools\Java`; CI uses Temurin 25.
- Build and test with the Gradle wrapper from the repository root:

```powershell
.\gradlew.bat build
.\gradlew.bat test
```

`build` compiles the plugin, runs the JUnit 6 tests and writes `build/libs/LastStand-0.1.0.jar`. Keep Java sources UTF-8 (the build sets the compile encoding).

## Running the plugin

Use the `run-paper` Gradle task for a local Paper `26.3` server:

```powershell
.\gradlew.bat runServer
```

The server runs from `run/`, which is gitignored. Copy or edit the generated config there when testing arena changes.

## Tests

- Unit tests use JUnit 6 (`src/test/java`) and run via `.\gradlew.bat test`.
- Integration tests (`src/integrationTest/java`) boot a real Paper server via `.\gradlew.bat integrationTest` — explicit only, never part of `build`. They download Paper/PacketEvents/BetterModel with checksum verification and log to `build/it-logs/`.
- `test-results/` holds tracked evidence from manual in-game rounds: the master test plan, the ledger, defects and per-round logs. When a change affects gameplay, add a round entry rather than deleting old evidence.
- CI runs `./gradlew build` on Ubuntu.

## Pull requests

- Keep changes scoped; update the README command/config tables and the changelog when behavior changes.
- Run `.\gradlew.bat build` locally and note the result in the PR.
- Do not commit `build/`, `run/` or IDE metadata; see `.gitignore`.

## Dependency updates

Dependabot is configured in `.github/dependabot.yml` (Gradle and GitHub Actions ecosystems, weekly on Mondays, minor/patch updates grouped). Prefer letting Dependabot open the update PRs.
