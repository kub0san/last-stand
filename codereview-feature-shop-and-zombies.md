# Code review: feature/shop-and-zombies vs origin/master

- Branch: feature/shop-and-zombies  |  Base: origin/master  |  Merge-base: 2a1c96f
- Changed files: 23  |  Commits: 2 (72c5adf, c06d55b)
- Sub-skills applied: senior-developer (loaded; web/frontend-focused, limited applicability to a Paper plugin), requesting-code-review (independent reviewer subagent dispatched on the diff). frontend-developer not relevant (no frontend paths). backend-architect, karpathy-guidelines and evidence-validator are not available in this environment; the evidence audit was done manually against the same rules.

## Findings

### 1. [bug] Leave + rejoin mid-match repeats the starting kit and the catch-up cash bonus — src/main/java/dev/laststand/game/Game.java:85-90
**Evidence:** `join()`:
```java
if (match.running()) {
    enter(p);
    p.give(kit());
    wallet.add(player.getUniqueId(), nightBonus * (match.night() - 1)); // catch up
```
while `leave()` (Game.java:102-116) removes the participant, calls `p.restore()` (gives the pre-match inventory back) and does not touch the wallet. `join()` only refuses when the UUID is still in `players` (line 80), which `leave()` has just removed.
**Issue:** During a running match, leave + join is repeatable: every cycle returns the saved inventory, re-grants the kit (bow, sword, 32 arrows, planks, bread, shop emerald) and adds `100 * (night-1)` cash again. Unlimited arrows/bread/planks/shop tokens and cash.
**Fix:** Track who has already been granted this match (e.g. `Set<UUID> granted` next to `wallet`) and grant the kit and catch-up bonus only on the first join; or clear that player's wallet entry on leave so the bonus cannot stack.

### 2. [bug] Removed-without-dying zombies keep `types` entries; self-removing zombies bypass spawner bookkeeping — src/main/java/dev/laststand/zombie/ZombieGoal.java:190-194
**Evidence:** `explode()` ends with `zombie.remove();`, and the only cleanup of the spawner maps is in `ZombieSpawner.onDeath` (ZombieSpawner.java:248-253: `alive.remove(...)`, `types.remove(...)`). `Entity#remove()` does not fire `EntityDeathEvent`, and the bomber is the explosion source, so it is not damaged by its own blast. The lazy prune in `alive()` (ZombieSpawner.java:106-113) removes invalid zombies from `alive` and `idle` but never from `types`; the straggler removal (`Game.second` → `z.remove()`, Game.java:206) takes the same path. Verified on a live server: after the bomber exploded, `worldBombers=0 aliveMap=1 typesMap=1` (read via reflection, repeated 10 times).
**Issue:** Every exploded bomber and every removed straggler keeps a `types` entry until the match ends: leaked references, and an inflated `zombies.alive().size()` (until the next `alive()` call) which feeds the max-alive throttle, the boss-bar count and `/laststand status`.
**Fix:** Remove the UUID from `types` in the `alive()` prune (and `idle` alongside it), or clean both maps at the removal sites with a shared `ZombieSpawner.forget(Zombie)` called from `explode()` and the straggler path.

### 3. [bug] Armor purchase overwrites already-worn helmet, leggings and boots — src/main/java/dev/laststand/game/Game.java:394-399
**Evidence:**
```java
} else if (item == ShopItem.ARMOR) {
    if (inv.getChestplate() != null && !inv.getChestplate().isEmpty()) return "You already have armor";
    inv.setHelmet(new ItemStack(Material.IRON_HELMET));
    inv.setChestplate(new ItemStack(Material.IRON_CHESTPLATE));
    inv.setLeggings(new ItemStack(Material.IRON_LEGGINGS));
    inv.setBoots(new ItemStack(Material.IRON_BOOTS));
```
**Issue:** Only the chestplate is checked. A player with a helmet/leggings/boots but no chestplate pays $500 and silently loses the worn pieces. Also, nothing goes back if the armor slots are occupied by better gear.
**Fix:** Check all four slots (or refuse when any is non-empty), or only fill the empty slots and refund/skip when nothing would be gained.

### 4. [bug] `modifiers.enabled: false` does not gate the forced modifier — src/main/java/dev/laststand/game/Game.java:303-308
**Evidence:** `forceModifier` sets `modifier = forced` without reading `modifiers.enabled`; `applyFog()` (Game.java:316-323) then applies the fog. Observed on a live server with `modifiers.enabled: false`: `/laststand modifier fog` followed by nightfall gave the player BLINDNESS. The automatic roll at dawn does honour the switch (Game.java:263-265).
**Issue:** The night-modifiers guide's acceptance check says `modifiers.enabled: false` turns everything off. As implemented, the admin force still applies modifiers.
**Fix:** Either have `forceModifier` refuse (or warn) when `modifiers.enabled` is false, or document the force command as an explicit override. Decide which behaviour is wanted.

### 5. [architecture] Game has no pure seam for shop/fog/reward rules, so regressions there can only be caught in game — src/main/java/dev/laststand/game/Game.java (whole file)
**Evidence:** Wallet, Modifier and SpecialMix were extracted as pure classes with unit tests, but the shop purchase validation (Game.java:387-415), the fog effect rules (Game.java:310-331) and the reward rules (Game.java:499-505) are private methods on the Paper-bound Game class. The armor purchase bug (finding 3) had no possible unit test and was only found by running the server.
**Issue:** Every future change to these rules needs a live Paper server to verify; the existing JUnit suite cannot cover them.
**Fix:** Move the decisions out of Game into small pure classes, e.g. `PurchaseResult purchase(Wallet, ShopItem, PlayerView)` and `FogRules.effectFor(modifier, phase, state)`, returning what to do, with Game only applying it to Bukkit objects. Then unit-test them like Wallet and SpecialMix.

### 6. [bug] Shop reopens itself after the player closes it post-purchase — src/main/java/dev/laststand/game/Game.java:383
**Evidence:** `Bukkit.getScheduler().runTask(plugin, () -> { if (shopRefusal(player) == null) openShop(player); });` only re-checks the refusal, not whether the menu is still open.
**Issue:** Pressing E right after a purchase pops the shop back open on the next tick.
**Fix:** Keep the `ShopMenu` instance and reopen only if `player.getOpenInventory().getTopInventory().getHolder()` is still that menu.

### 7. [bug] `map-presets` code default contradicts the documented default — src/main/java/dev/laststand/LastStandPlugin.java:43
**Evidence:** `getConfig().getBoolean("map-presets", false)` while `src/main/resources/config.yml:28` and the README document `true`.
**Issue:** Existing installs' configs lack the key, so after upgrading `testmap`/`firstmap`/`subwaymap` silently refuse with no hint that a config key is missing.
**Fix:** Default to `true` in code, or merge the key into old configs on load (`addDefault` + `copyDefaults`).

## Verdict
PASS (evidence audit: every finding carries file:line plus code or in-game evidence; finding 2 was verified on a live server before filing). The change is otherwise solid: wave math keeps sizes non-negative, the shop GUI cancels every interaction path, explosion block filtering only touches player-placed blocks, and the new pure classes are covered by JUnit. The main risks are the duplication/bookkeeping bugs (1, 2) and the two low-severity shop/config inconsistencies (6, 7). An independent reviewer pass was merged into these findings; it confirmed 1–3 and added 6–7 and the straggler path in 2.

## Functional Validation
No Jira key found in branch or commits — skipped.
