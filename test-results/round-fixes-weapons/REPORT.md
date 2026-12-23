# Round report: fixes (#4, #7-#13) + weapons (grenade launcher, flamethrower)

Environment: local Paper 26.3 test server (`.scratch/server`) driven through craftwire; bots used for player cases; plugin `LastStand 0.1.0` deployed from the branch tree. Date: 2026-12-23.

Result: 17 cases, all PASS.

| ID | change | result | evidence (command output excerpt) |
|---|---|---|---|
| T1 | #13 `map-presets` default | PASS | key absent: `Test map built`, `First map built`; `map-presets: false`: `Map presets overwrite the world and are off. Set map-presets: true to allow them.` |
| T2 | #4 DevCommand parsing | PASS | `/laststand wall x 3`, `spawn nope`, `modifier nope`, `wall` all answer `Bad arguments for /laststand <sub> - /laststand <join|leave|...>`; no exception logged |
| T3 | #4 subway overhang cleanup | PASS | after `subwaymap` then `testmap`: `0,95,-162=stone  0,99,-162=smooth_stone  0,100,-162=air  0,100,-161=barrier`; z=33: `99=deepslate_tiles` -> `smooth_stone` |
| T4 | #4 first map slab | PASS | `0,100,6=stone_bricks` (wall base intact), `0,100,9=oak_slab[type=bottom]` (step moved) |
| T5 | #8 bomber bookkeeping | PASS | bomber exploded next to a wall: `bombers=0 alive=0 types=0 worldZombies=0` (pre-fix `types` stayed 1) |
| T6 | #9 modifier gate | PASS | `modifiers.enabled=false` -> `Modifiers are disabled`; `true` -> `Tonight: Thick Fog...` |
| T7 | #9/#10 fog rule | PASS | at night with forced fog: `Survivor effects: minecraft:blindness:0`; after the match: `none` (dawn path not isolated; cleared via match end) |
| T8 | #7 rejoin grants | PASS | day 2 (night bonus 100): after first mid-match join `cash=100`; after leave + rejoin `cash=100` and the kit is present in the inventory |
| T9 | #11 armor purchase | PASS | worn diamond helmet kept: `head=DIAMOND_HELMET chest=IRON_CHESTPLATE legs=IRON_LEGGINGS boots=IRON_BOOTS cash=500` (from 1000); second buy: unchanged, `cash=500`; with 0 cash: unchanged, `cash=0` |
| T10 | #12 shop reopen | PASS | buy then close: `{"open":false}` |
| T11 | #10 reward wiring | PASS | after a grenade killed the horde: `cash` 30 -> 220 |
| T12 | weapons kit | PASS | `Grenade Launcher x1 [Ammo: 4] | Flamethrower x1 [Fuel: 100/100] | Fuel Canister x1` |
| T13 | grenade launcher | PASS | one grenade: 8 zombies at 20 hp -> all dead; ammo -1 per shot; 3 rapid uses -> ammo 3->2 and `snowballs=1` (cooldown/same-tick guard); `botHealth=20` unchanged; `placed=905` unchanged and `wall30=OAK_PLANKS` after the blast |
| T14 | flamethrower | PASS | burst: `hp 20,20,20 -> 11.2,11.2,11.2`, burn continues `-> 6.9,1,1`; `fuel 100 -> 70`; refuel on the live server: `fuel 30 -> 100 ; at capacity refuel -> 100 (canister left: 1)` |
| T15 | firing restrictions | PASS | outside a match: `Grenade lore=["Ammo: 4"] | Flamethrower lore=["Fuel: 100/100"] | snowballs=0` |
| T16 | cleanup on stop | PASS | after `stop`: `grenade inFlight=0 flame bursts=0 snowballEntities=0` |
| T17 | no arena damage | PASS | grenade blast next to a placed wall: `placed` 905 -> 905, `wall30=OAK_PLANKS`; flame cone: no fire blocks (`air/air`) |

Notes / open observations (no defects filed):
- Refuel requires the flamethrower to be held in a hand; a canister click with the rod only in the inventory is cancelled with no effect. Reviewed behavior, worth a UX pass if wanted.
- Rejoining mid-match re-supplies the kit (weapons included), so a rejoin refills ammo/fuel; no duplication path exists (drops and containers are blocked in-match).
- Dawn fog clear was not isolated (the match ended first); the effect did not linger.

Not covered here (needs a human client): visual feel of the arc/cone/particles, audio.
