# G2 rerun (fixed jar) - results

Date: 2026-12-22
Jar: `LastStand-0.1.0.jar` sha256 `70D1351ADF71882697B45ADF3520A8E427061D061EB9D18159C52E06293A21B3` (commit `fbc2cdf`), deployed
and verified READY in `00-deploy.log`. Instance `1fe89678d3323bf9e55fdca7eca6ddeb`, Paper 26.3-277, flat world.
Between cases: `laststand stop`, `laststand reset`, `laststand testmap`. Sampling: `sample.ps1` (status every 2 s).

## Defect status
- **D-1 (solo walker stalls out of claw reach): FIXED.** With 1 walker the zombie now claws at z=-10.8 and breaks
  blocks: planks (G2.4 baseline), stone bricks (G2.4) and the 8-high wall (G2.5) all breached.
- **D-2 (daytime burning): FIXED.** `advance_time false` + `time set day`, `spawn walker 3`, 31 s: zombies=3 the whole
  time, no "burned to death" (`01-d2-day-burn-check.log`). G2.2 also ran in daytime with 0 deaths.

## Results

| Case | Result | Evidence | Measured |
|---|---|---|---|
| D-2 daytime burn check | **PASS** | `01-d2-day-burn-check.log` | Day frozen (`time set day`, `advance_time false`), 3 walkers survived 31 s (no burn deaths), reached the core. |
| G2.1 `spawn walker 3` | **PASS** | `02-g2.1-walkers.log` | All 3 within 2 blocks of the core by the t+16.6 s sample (max 1.44) - under 60 s. Final d=1.30/1.53/0.63. |
| G2.2 `wall -10 3`, `spawn walker 3`, DAYTIME | **PASS** | `03-g2.2-wall3-daytime.log` | `Placed 123 blocks`. At the wall z=-10.3..-11.3 from ~t+8-10 s. placed stayed 123 until the first break at **t+16.6 s** (123->122), second at t+22.8 s (->121). All 3 within 2 of the core by **t+45.6 s**. 0 deaths at daytime. |
| G2.3 `wall -10 4`, `spawn climber 3` | **PASS** | `04-g2.3-climbers.log` | `Placed 164 blocks`, placed stayed 164 (unchanged). All 3 climbers were over the wall (y>103) by t+8.3 s, on the far side by t+10.4 s and at the core by t+14.5 s. No climber stuck this run (the earlier stuck-on-top observation was not reproduced). |
| G2.4 `wall -10 3 STONE_BRICKS`, `spawn walker 1` | **PASS** | `06-g2.4-stonebricks-1walker.log`, baseline `05-g2.4-planks-1walker.log` | Planks baseline: breaks at t+22.8 s and t+33.2 s -> **10.4 s per block**. Stone bricks: breaks at t+35.3 s and t+62.3 s -> **27.0 s per block**. Measured ratio **~2.6x** (guide expects ~2.4x = 24/10 hits). Core reached at ~t+70 s. No retune. |
| G2.5 `wall -10 8`, `spawn walker 1` | **PASS** | `07-g2.5-wall8-1walker.log` | `Placed 328 blocks`. First break at **t+23.0 s** (328->327), second at t+33.5 s, core reached by ~t+60.7 s - well inside the 300 s timeout. |

## Notes
- Daylight was frozen only for the D-2 check and G2.2; `advance_time` was restored to `true` afterwards.
- No plugin exceptions in any run; all zombie deaths count 0 in the rerun.
