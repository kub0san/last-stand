# Last Stand, step 3: shared ammo system and ammo box

Hand this file and `last-stand-ammo-system.patch` to the orchestrator.

## 0. Status (read first)

| | |
|---|---|
| Base commit | `b0abbaf` on `master` (merge of PR #34) |
| Written | Everything in the patch. You are not expected to design or write new features. |
| Checked | `core/` compiles on Java 25. `AmmoTest` and `BindRulesTest` methods pass (run with a small stand-in for JUnit). The patch applies cleanly to the base commit. |
| **Not checked** | Nothing that imports Bukkit/Paper has been compiled or run (no access to the Paper repository). Gradle and the other tests have not been run. No in-game test. |

## 1. Apply

```powershell
git switch -c feat/ammo-system
git apply --check last-stand-ammo-system.patch
git apply last-stand-ammo-system.patch
.\gradlew.bat clean build
```

If `master` has moved, use `git apply --3way`. Resolve conflicts by keeping both sides' behaviour.

Fix compile errors without changing behaviour. Likeliest places: `ammo/AmmoBox.java` (display, `Interaction` and `TextDisplay` setters, sound constants), imports in `Flamethrower`/`GrenadeLauncher`/`Game`, and `GrenadeListener`/`FlameListener`.

## 2. Design decisions (do not change without asking the owner)

- **One supply** for the whole team and every gun. No ammo items, no per-gun ammo types.
- Each gun has a **magazine** and a **carried reserve**, stored on the item's PDC.
- **F reloads** reserve into the magazine. An empty magazine reloads by itself.
- The **box refills the reserve only**, of the held gun, over up to 2 s. Right-click it, or press F while looking at it within 3.5 blocks. It works by day and at night.
- Refilling cancels on: slot change, walking away, going down, leaving.
- A round costs supply units: grenade 10, flame fuel 0.25.
- The box starts each match full (500). It is **restocked only in the shop**, by day, at $1 per unit, up to max(500, 25% of capacity) per purchase, or as much as the player can pay for.
- **No free ammo at dawn.** Bow arrows still arrive at dawn and are still sold; the bow and vanilla crossbow are not part of this system.
- Leaving and rejoining mid-match restores the ammo you left with.
- The numbers are first guesses. Report how they play; do not retune silently.

## 3. What the patch does

**New**

| File | Role |
|---|---|
| `core/AmmoSpec`, `core/Rounds` | gun numbers; magazine + reserve arithmetic |
| `core/AmmoSupply` | shared stock, in hundredths so 0.25-unit rounds stay exact |
| `core/AmmoText`, `core/AmmoBoxLayout` | sign wording; crate and cartridge geometry |
| `weapon/Gun` | what a weapon must provide |
| `weapon/Arsenal` | gun registry, PDC read/write, reload, rejoin snapshot |
| `ammo/AmmoBox`, `ammo/AmmoBoxListener` | displays, sign, hitbox, refill channel |
| `AmmoTest` | unit tests |

**Changed**

| File | Change |
|---|---|
| `GrenadeLauncher`, `Flamethrower` | implement `Gun`; constructors take `Arsenal`; canister and dawn-refill code removed |
| `GrenadeListener`, `FlameListener` | entity-click handlers now `ignoreCancelled = true`, so clicking the box does not fire |
| `Game` | new `ammo(arsenal, box)` setter; F binding; reset on start/stop; rejoin ammo; shop restock; no fuel in kit or at dawn |
| `BindRules` (+ test) | new `REFILL` action |
| `ShopItem`, `ShopMenu` | new `AMMO` entry; menu grows from 9 to **18** slots (all 9 were already used) |
| `MapDefinition`, subway `map.yml` | optional `objectives.ammo-box: { at, yaw }` |
| `LastStandPlugin`, `DevCommand` | wiring; `/laststand ammobox` |
| `config.yml`, help, tips, README, CHANGELOG | updated |
| Assets and tools | fuel canister model, item definition and generator code deleted; `FlameRules.refuel` and its test removed |

**Adding a gun later:** write a class that implements `Gun`, call `arsenal.register(this)` in its constructor, create items with `arsenal.write(this, item, Rounds.full(spec))`, and add it to `Game.kit()`. Before firing, check `arsenal.reloading(id)`, then spend from `arsenal.rounds(item)`. F, the box and rejoin then work without further changes.

## 4. Server setup

- An existing `plugins/LastStand/config.yml` does not gain the new keys. The code defaults match section 2; merge the `ammo` and `weapons` blocks so they can be edited.
- An existing `plugins/LastStand/maps/<id>/map.yml` has no `ammo-box`, so the box appears **3 blocks east of the core** (+X).
- Check the position in game on every map. It needs a clear floor about 2 x 2, inside a no-build zone and off the zombies' direct path. To move it: stand on the spot, look the way a player walking up to the box would look (the front will face back towards them), run `/laststand ammobox`, paste the printed line under `objectives:`, then `/laststand map reload` and `/laststand map select <id>`.
- The box is only display entities, so players and zombies walk through it. Do not add barrier blocks without asking: they would change zombie pathing.

## 5. Acceptance checks

Record PASS, FAIL or BLOCKED with evidence. Code reading is not evidence.

| # | Do | Expect |
|---|---|---|
| A1 | Boot | One crate, full, sign `500 / 500`, `0 used` |
| A2 | Restart the server, then `/laststand map select` again | Still exactly one crate, no leftover displays |
| A3 | `join`, `start` | Kit has both guns, no canister. Launcher 4 \| 12, flamethrower 100 \| 300 |
| A4 | Fire 4 grenades | Reload starts on its own; ends at 4 \| 8. Lamps follow the magazine |
| A5 | Press F mid-magazine, then switch slot during a reload | Reloads; the switch cancels with no ammo moved |
| A6 | Empty the launcher reserve, right-click the box | Reserve 0 to 12, box 500 to 380, cartridges sink smoothly, sign says `120 used`, **no grenade fires** |
| A7 | Refill the flamethrower from empty reserve | Box drops by 75; no flame burst from the click |
| A8 | Look at the box, press F with a non-full reserve; look away, press F | Refill; then reload |
| A9 | Walk away, or go down, mid-refill | Stops; only transferred rounds are deducted |
| A10 | Drain the box with 2+ players refilling at once | Never below 0, no ammo created; sign red, then `Restock in the shop` |
| A11 | Shop restock: full box, partial cash, no cash, at night | Refused; buys what you can afford; refused; shop closed |
| A12 | `leave` then `join` mid-match | Same magazine and reserve as before |
| A13 | Dawn | Arrows only; ammo and box unchanged |
| A14 | `stop` and start again | Box full, guns full |
| A15 | Client without the resource pack | Guns and box still work |
| A16 | Play nights 1 to 3 with 4+ players | Report units used per night and whether anyone ran dry |

Also check that the flamethrower view does not dip on each fuel update, and that the sign is readable from the shop door and not hidden inside a ceiling.
