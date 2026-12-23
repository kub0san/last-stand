# Changelog

This file tracks notable changes to **Last Stand**. The project follows [Keep a Changelog](https://keepachangelog.com/) formatting and [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added

- Repository documentation: README, CONTRIBUTING, SECURITY, CHANGELOG, GPL-3.0 license, CI workflow, Dependabot config, issue templates and a pull request template.

### Changed

- Straggler removal is per zombie by idle time: glow at 45 s, remove at 90 s, with a 480 s backstop after the last spawn. Real climbs and other progress keep a zombie alive.
- Saved inventories and placed blocks persist to `state.yml`, written atomically, so a crash no longer loses items or leaves unbreakable blocks. Leftover state is restored on join or reconnect.
- `subwaymap` spawn is 70 blocks from the core.

### Fixed

- README: `blocks` values are the claw hits needed to break a block, not counts.

## [0.1.0] - Unreleased

Initial version.

### Added

- Day/night match loop with configurable night count and day length, plus a ready vote to skip the day.
- Zombie waves with Walkers and Climbers, scaling by night and player count, and increasing health per night.
- Shop core with its own health pool that zombies attack.
- Down, revive and bleed-out states for players.
- Build rules: arena bounds, height limit, no-build zones and a material whitelist.
- Map presets: `testmap`, `firstmap` and `subwaymap`.
- `/laststand` (alias `/lstand`) commands for joining, leaving, readying, starting, stopping, skipping, spawning zombies, placing walls, showing status, clearing zombies and resetting.
- `laststand.admin` and `laststand.bypass` permissions and a configurable `config.yml`.
