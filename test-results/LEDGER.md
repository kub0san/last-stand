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
