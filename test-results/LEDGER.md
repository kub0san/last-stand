# Last Stand - Test Ledger

| ID | gate | result | evidence path | defect | retest |
|---|---|---|---|---|---|
| G0.1 | G0 | PASS (build) | `test-results/g0-build.txt` (`./gradlew.bat clean test build` BUILD SUCCESSFUL, JDK25) | - | - |
| G0.2 | G0 | PASS (unit tests) | `test-results/g0-build.txt` (CoreTest 6/0/0, MatchTest 7/0/0; jar plugin.yml version=0.1.0) | - | - |
| G1.1 | G1 | PASS | `test-results/g1/04-g1.1-boot-latest.log`, `02-readiness-ready.json` | - | - |
| G1.2 | G1 | PASS | `test-results/g1/05-g1.2-testmap-status.log` (phase=LOBBY night=0 shop=0, placed=0 zombies=0) | - | - |
| G1.3a | G1 | PASS | `test-results/g1/08-g1.3a-unknown-block.txt` (`config: unusable block NOT_A_BLOCK`, server up) | - | - |
| G1.3b | G1 | PASS | `test-results/g1/09b-g1.3b-no-spawns.txt` (`spawns: []` → `config: at least one spawn is required`, server up) | - | - |
| G1.3c | G1 | PASS | `test-results/g1/10-g1.3c-two-number-position.txt` (`config: a position needs [x, y, z]`, server up) | - | - |
| G1.4 | G1 | PASS | `test-results/g1/06-g1.4-stop-reset.log` (stop/reset/reset/clear with no match, no errors) | - | - |
| G2.1 | G2 | PASS | `test-results/g2/01-g2.1-walkers.log` (3 walkers within 2 blocks by t+18.6s, max d=1.5) | - | - |
| G2.2 | G2 | FAIL | `test-results/g2/02a-g2.2-wall3-daytime-burn.log`, `02b-g2.2-wall3-night.log` (night: claw/break/reach core PASS, placed drops only on break; daytime: walkers burn to death ~19s) | D-2 (S2) | after D-2 fix |
| G2.3 | G2 | PASS | `test-results/g2/03-g2.3-climbers.log` (placed 164 unchanged; 2/3 crossed, 1/3 stuck on wall top → G6 tuning) | - | - |
| G2.4 | G2 | FAIL | `test-results/g2/04a-g2.4-planks-1walker-baseline.log`, `04a2`, `04b-g2.4-stonebricks-1walker.log` (solo walker stalls at z=-10.8, never claws; planks ratio unmeasurable) | D-1 (S2) | after D-1 fix |
| G2.5 | G2 | FAIL | `test-results/g2/05-g2.5-wall8-1walker.log` (solo walker stalls, placed 328 for 187s) | D-1 (S2) | after D-1 fix |
