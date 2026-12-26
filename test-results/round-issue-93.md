# Round: issue #93 BetterModel 3.9.0 upgrade verification

Date: 2026-12-27
Build: LastStand-0.1.0.jar (commit 839a7cb)
Server: Paper 26.3, BetterModel 3.9.0
Client: qcart (offline, Craftwire)

## Results
- BetterModel 3.9.0 enabled cleanly; no `[bettermodel]`/`[models]` warnings from LastStand.
- Old `plugins/LastStand/models` folder present with `zombie_walker.bbmodel` (old hash) and `muzzle_flash.bbmodel` (old hash); on load, `.bak` backups created (`zombie_walker.bbmodel.bak`, `muzzle_flash.bbmodel.bak`) and updated models extracted. Proves `.bak`/update path.
- All 15 zombie types spawned via `/laststand zombies spawn <TYPE> 1` successfully (WALKER, CLIMBER, RUNNER, BOMBER, BOSS/Brute, CRAWLER, ARMORED, SPITTER, BOOMER, TOXIC, LONGARM, RIOT, FLAMER, ELECTRIC, GUARDIAN).
- Screenshot saved: test-results/01-all-zombies.png
- Build: `.\gradlew.bat build` green, all tests pass.

## Notes
- RCON used for commands; client joined via Craftwire.
- `/bettermodel reload` closing live trackers is out of scope per IMPLEMENTATION.md.