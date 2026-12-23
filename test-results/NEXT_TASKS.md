# Remaining / next tasks (saved 2026-12-23, end of session)

## Done this session
- Gates G0-G6 PASS; G5 coverage run WON; G7 load sampled (4 clients). Section-5 report: `test-results/REPORT.md` (FINAL). Ledger: `test-results/LEDGER.md`.
- Defects D-1, D-2, D-3, D-4 fixed and retested.
- `/laststand ready` day ready-vote added (owner-requested).
- Big subway map: arena `[-50,95,-160]..[50,115,30]`, `/laststand subwaymap` (long, rusty, broken, dim, 3 tunnel mouths, no train) + `/laststand firstmap`; visually verified via screenshot subagents (`test-results/subwaymap/final/`).
- GitHub repo created (public) with pvp-core-style structure: https://github.com/kub0san/last-stand
  - PR #3 merged (all step-2 work), Dependabot PR #1 merged (run-paper 3.2.0, gradle wrapper 9.9.4).
  - CI workflow green on master.

## Open items for the owner
1. **Dependabot PR #2 open**: junit-bom 5.13.4 -> 6.1.3 (major). CI passed; merge or close at your discretion.
2. **Owner playtests** (blocked automatically):
   - Real 15-night run with friends (G5.1 true numbers: night timing, difficulty curve).
   - G7 night 15 with 6 players (hub caps clients at 4; java bots incompatible with 26.3).
   - Feel pass: `/laststand ready` vote-skip, shop balance (`shop-hit=5`, `shop-health=1000`, 60 s days), revive 8 HP vs dawn 20 HP, bleed-out rules.
   - Map feel: is the 140-block spawn-to-core walk too long? (G2.1 timing criterion exceeded: 76 s vs 60 s.)
3. **Design questions** (see REPORT.md): wave scaling counts all joined players (incl. downed/out); dry-run semantics; persistence of saved inventories to disk (crash safety - pre-approved fix path if you want it).
4. **mctest repo** (separate): PR kub0san/mctest#147 (console drain fix) is open, not merged; issue #148 filed.

## Useful commands / state
- Build: `cd C:\Projects\last-stand; $env:JAVA_HOME='C:\Tools\Java\zulu25'; .\gradlew.bat clean test build --console=plain`
- Deploy map build: `test-results\tools\deploy-map.ps1` (build, copy jar+config, restart mctest, run `/laststand subwaymap`).
- Match runner: `test-results\tools\match-run.ps1 -Clients ... -Tag ... [-Assist]`; night-15 load: `test-results\tools\g7-night15.ps1`.
- mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb` (port 25567, Paper 26.3, READY, subway map built, jar C509E6A9-era... rebuild/deploy as needed).
- Clients: AgentView..AgentView4 via the Craftwire hub (max 4).
