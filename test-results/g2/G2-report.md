# G2 Zombie smoke (headless, LOBBY) - results

Date: 2026-12-22
Instance: `1fe89678d3323bf9e55fdca7eca6ddeb` (Paper 26.3-277, LastStand-0.1.0, flat world, `difficulty=normal`,
`pause-when-empty-seconds=-1`, READY)
Evidence: this folder (`01-...` to `07-...`). Status sampling: `tools/sample.ps1` (sends `laststand status` every 2 s
and copies the new latest.log lines with a `[t+..s]` stamp). Between every case: `laststand stop`, `laststand reset`,
`laststand testmap`.

## Environment control
- World time was frozen for the zombie cases: `gamerule advance_time false` (26.3 renamed `doDaylightCycle` to
  `advance_time`) and `time set night` (`00-environment-time-control.log`). Reason: at daytime, spawned walkers burn to
  death despite `setShouldBurnInDay(false)` (defect D-2, `02a`/`06`).
- Console-only; no Craftwire Paper plugin and java bots are not viable on 26.3, so there are no in-game clients.

## Results

| Case | Result | Evidence | Measured |
|---|---|---|---|
| G2.1 `spawn walker 3` | **PASS** | `01-g2.1-walkers.log` | Spawn at t+2.1 s around (0,-26). All 3 within 2 blocks of the core by the t+18.6 s sample (max horizontal 1.5; between samples t+16.5 and t+18.6), well under 60 s. Final: (0.5,-1.2) d=1.30, (1.2,-0.9) d=1.50, (-0.2,-0.7) d=0.73, all y=100. |
| G2.2 `wall -10 3`, `spawn walker 3` | **PASS** (at night) | `02b-g2.2-wall3-night.log` | `Placed 123 blocks`. Zombies reached the wall at z=-10.3/-11.0/-10.6 by ~t+10 s and stayed. placed stayed **123 until t+24.9 s** (first drop, 123->122), second drop t+35.2 s (->121). No claw-time drop. All 3 were at the core (x=0.5, z=-0.3/-1.4/-0.9) by ~t+54 s. No exceptions, no deaths. At daytime the same case fails because the walkers burn (D-2, `02a-g2.2-wall3-daytime-burn.log`). |
| G2.3 `wall -10 4`, `spawn climber 3` | **PASS** (with observation) | `03-g2.3-climbers.log` | `Placed 164 blocks`, placed stayed **164** for the whole run (no breaking). 2/3 climbers were on the wall top (y=104) by t+8.3 s, on the far side by t+10.4-12.4 s and at the core by t+14.5 s. 1/3 climber stayed on top of the wall at (0.3, 104.0, -9.5) from t+10.4 s to the end (t+93 s) - climber tuning, deferred to G6 per the plan. |
| G2.4 `wall -10 3 STONE_BRICKS`, `spawn walker 1` | **FAIL** | `04b-g2.4-stonebricks-1walker.log`, baseline `04a`/`04a2` | The solo walker stalled at z=-10.8 and never clawed: placed stayed 123 for 145 s. A planks baseline with 1 walker also never breached (124 s and 83 s, two runs), so the material ratio cannot be measured. Root cause: defect D-1. |
| G2.5 `wall -10 8`, `spawn walker 1` | **FAIL** | `05-g2.5-wall8-1walker.log` | `Placed 328 blocks`. The solo walker stalled at z=-10.8 and placed stayed 328 for 187 s (timeout). Root cause: defect D-1. |

## Observations (not defects in this gate)
- G2.3: a climber can end up standing on top of the wall without coming down; the plan defers climber tuning to G6.
- G2.2/G2.3 show the claw/break path working with 3 zombies; the solo-walker stall (D-1) is the only blocker for G2.4/G2.5.

## Final state
`07-final-state.log`: instance READY, `laststand testmap` applied, `phase=LOBBY`, `placed=0 zombies=0`. The frozen
daylight (`advance_time false`) was restored to `true` after the cases. The instance is left running for the next task.
