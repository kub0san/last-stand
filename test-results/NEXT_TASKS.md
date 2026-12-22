# Remaining / next tasks (save before session end)

## Session state (Last Stand project: C:\Projects\last-stand)
- Working tree at `030805c` (big arena bounds [-50,95,-160]..[50,115,30], spawn 0,100,-140 r4, firstMap adjusted, large subwaymap committed? check `git log` for the new `subwayMap` rewrite).
- Working tree uncommitted at session end (check `git status`): possibly `test-results/defects.md` (D-3 row), `subwaymap` visual fixes, any new commit needed.
- Deployed mctest jar on `1fe89678d3323bf9e55fdca7eca6ddeb` is the OLD small map (`30FF7738...` era, hash check `LastStand-0.1.0.jar`); `test-results/tools/deploy-map.ps1` builds + copies jar/config + restarts + runs `/laststand subwaymap`.

## Not done (blocked/unrun)
- G5 (full 15-night run with 4 clients), G6, G7 not run.
- G5.1 needs 4 clients (3 hidden Craftwire + qcart or 1 more hidden).
- Memory-only inventory save (G4.6 caveat) — no disk-persistence change.
- Vote-skip (`/laststand ready`) verified only in code/build; not playtested live.
- mctest repo: PR #147 (fix/instance-console-drain, commit 3a69ecc) NOT merged; issue #148 filed; comments on #75/#112. Separate repo C:\Tools\mctest.
- D-3 fixed in 13ee572 (container containment); D-1/D-2 fixed in fbc2cdf.

## Map tasks in progress (last)
- `/laststand subwaymap` rewrite: very long (z to -160), rusty/broken/dim, NO train, 3 north mouths (1 center track + 2 side tunnels), 2 upper lanes + small flank, shop around core. Style reference: test-results/subwaymap/reference/subway-thumb.png (real image pulled from wiki CDN).
- After build: deploy-map.ps1 → restart → `/laststand subwaymap` → vision screenshot pass (subagents or me, I now have image input) → top fixes → bake into DevCommand.java → commit.
- firstmap / subwaymap share DevCommand.firstMap/mapCode; testmap untouched and must stay deterministic.

## Other important tasks (when resuming)
1. Finish + verify new subwaymap in-game (visual pass), commit, deploy.
2. Re-run affected G3/G4 smoke if game-flow code changed (ready-vote only touches Game/DevCommand; G4.13 containment).
3. Owner feel pass: qcart reconnect 1.21.11 → `/laststand subwaymap` (spectator/operator).
4. Run G5.1/G5.2/G6/G7; update LEDGER.md; write section-5 report in TESTING_PLAN.md format.
5. Decide on expanding bounds further if user wants "way way larger" (current 101x131x21).
6. gh repo create kub0san/last-stand (not run yet; no push without approval).

## Keys
- mctest instance id 1fe89678d3323bf9e55fdca7eca6ddeb, port 25567, Paper 26.3, offline, READY.
- Tools: C:\Tools\mctest\mctest.exe; test-results/tools/deploy-via.ps1, deploy-map.ps1; test-results/g4/tools/cw.ps1 (Craftwire bridge).
- Java: C:\Tools\Java\zulu25 (JAVA_HOME for gradle).
- Build: cd C:\Projects\last-stand; $env:JAVA_HOME='C:\Tools\Java\zulu25'; .\gradlew.bat clean test build --console=plain
- Commits local only; never push without approval.