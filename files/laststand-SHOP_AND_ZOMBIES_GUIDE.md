# Last Stand: cash, shop, new zombies

Patch: `laststand-shop-and-zombies.patch`, made against `master` at `2a1c96f`.
Checked: it applies cleanly; `core/` passes a plain-Java smoke run. NOT checked: it has not been compiled against
Paper or run in game, and JUnit has not run.

## Apply
1. Branch `feature/shop-and-zombies`. `git apply --3way laststand-shop-and-zombies.patch`. If `master` moved, resolve
   conflicts and keep the newer fixes.
2. `./gradlew clean test build`. Fix compile errors without changing behaviour.
3. Existing server configs are not overwritten. Add `map-presets`, `boss` and `shop` to each
   `plugins/LastStand/config.yml`; use `map-presets: false` and `boss.scale: 1.0` on the tower.

## What it does
- Cash is personal and reset each match: kill rewards (walker 10, runner 12, climber 15, bomber 25, Brute 200) and
  100 per night survived. Late joiners get the night bonuses they missed.
- Shop: emerald item, right-click, day only, standing players, within `shop.range` of the core.
- Starting gear only; dawn gives 8 arrows. Blocks and food are bought.
- Runner from night 3, Bomber from night 7 (2 s fuse, breaks placed blocks only), Brute on nights 5, 10, 15
  (replaces the 30% bonus). A stuck Brute returns to the first spawn instead of being removed.
- Prices: `ShopItem` defaults, overridable with `shop.prices.<planks|cobble|bricks|arrows|bread|sword|crossbow|armor|repair>`.
  Rewards: `rewards.<walker|climber|runner|bomber|boss>`.

## Acceptance checks (PASS/FAIL/BLOCKED with evidence)
1. Buy every item; balance drops by the price. No charge on: too little cash, full inventory, armor already worn,
   shop at full health.
2. Refused at night, when downed, spectating, out of range, or not joined. An open shop closes at nightfall and on down.
3. Shift-click, number keys, drag and double-click cannot take or add shop items.
4. The emerald cannot be dropped or stored in a chest or item frame. Inventory restore on stop, leave and crash still works.
5. Kills by melee and arrow pay the killer only. Bomber self-detonation and admin kills pay nobody.
6. Bomber: killed during the fuse, no explosion; otherwise placed blocks break, map blocks, paintings and item frames
   do not, nearby players can be downed, other zombies are unhurt.
7. Brute: appears once on nights 5, 10, 15 on BOTH maps and can reach the core. On the tower check doorways and the
   spiral stairs; if it cannot climb, lower `boss.scale` or report it.
8. Brute deals 5x shop damage and breaks blocks 5x faster; its HP shows on the boss bar.
9. `map-presets: false` refuses all three preset commands.
10. Rerun TESTING_PLAN.md gates G2 and G3.

## Also update
README (commands unchanged; new zombies, shop, config keys) and CHANGELOG.

## Do not do
No balance retuning, new dependencies, NMS or resource pack. Report balance observations to the owner.
