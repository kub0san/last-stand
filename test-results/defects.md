# Last Stand - defects

Format: `D-n | severity | case | steps | expected | actual | log | suspected file`
S1 = crash, data loss or match cannot finish. S2 = rule broken. S3 = feel or cosmetic.

D-1 | S2 | G2.4, G2.5 | 1) `laststand stop`, `laststand reset`, `laststand testmap`.
2) `laststand wall -10 3` (or `-10 8`, or `-10 3 STONE_BRICKS`).
3) `laststand spawn walker 1`.
4) Poll `laststand status` every 2 s for 80-190 s. | The walker reaches the wall, claws it, breaks a block and gets through (placed count drops). | The solo walker stalls at z=-10.8 (0.8 blocks from the wall face at z=-10) and never claws: placed stays constant (123 planks / 123 stone bricks / 328 for the 8-high wall) for 83-187 s in four runs. With 3 walkers the same wall IS breached, so the stall is a reach/position issue for a lone zombie. | test-results/g2/04a-g2.4-planks-1walker-baseline.log, 04a2-g2.4-planks-1walker-repro.log, 04b-g2.4-stonebricks-1walker.log, 05-g2.5-wall8-1walker.log | src/main/java/dev/laststand/zombie/ZombieGoal.java (claw/obstacle reach offsets max 0.7 vs the zombie stopping 0.8 away; or the pathfinder stopping short of the wall).

D-2 | S2 | G2.2 (daytime) | 1) `laststand stop`, `laststand reset`, `laststand testmap`.
2) `time set day`.
3) `laststand spawn walker 3`.
4) Observe `laststand status` / log for ~30 s. | Spawned walkers do not burn in daylight: ZombieSpawner calls `z.setShouldBurnInDay(false)`. | All 3 walkers died with "Walker burned to death" ~19 s after spawning (in the daytime G2.2 run and again in the dedicated check). At night they do not burn. | test-results/g2/02a-g2.2-wall3-daytime-burn.log, test-results/g2/06-day-burn-check.log | src/main/java/dev/laststand/zombie/ZombieSpawner.java (setShouldBurnInDay not effective on Paper 26.3).
