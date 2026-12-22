# D-3 retest report - G4.13 kit containment (chest, item frame)

Date: 2026-12-23
Mandate: G4.13 retest ONLY after the D-3 fix. No plugin code, design, balance, `LEDGER.md` or commits were touched.
Verdict: **PASS** - the original chest case (twice), the item-frame case and the supporting sanity checks all pass. No new defect was filed (no D-4 entry).

## Environment

| Item | Value |
|---|---|
| Plugin jar | `plugins/LastStand-0.1.0.jar`, SHA256 `30FF7738E3402E7B651D5043595DCC40D3B6D80A8C71B70907486A5271964887` (matches the deployed jar requested for this retest) |
| Fix commit | `13ee572 fix(game): block kit transfer to containers and item frames (D-3)` - `GameListener.onInventoryClick/onInventoryDrag/onItemFrame` |
| Server | mctest instance `1fe89678d3323bf9e55fdca7eca6ddeb`, Paper 26.3-277, port 25567, READY, flat test world |
| Clients | `AgentView` and `AgentView2` (Craftwire hidden clients, survival, non-op); a real human `qcart` was connected as an observer and was not touched |
| Driver | `test-results/g4/g4b2/tools/run-case.ps1`; scenarios in `test-results/g4/g4b2/d3-retest/scenarios/`, logs in `.../d3-retest/logs/` |
| Client JS | reused `test-results/g4/g4b2/js/open-chest.js` and `.../interact-frame.js` (the exact scripts of the original D-3 reproduction) |

Method: every state claim is server-side (`data get block`, `data get entity`, `laststand status`, server log); `gui_read` / `gui_action` / `client_eval` outputs are the client-side actions and their visible result. Note: `mctest server console` does not echo command output to stdout, so status/data output is captured from `latest.log` (the driver drains it).

Kit layout after `laststand start`: slot 0 `stone_sword`, slot 1 `bow`, slot 2 `arrow` x32, slot 3 `oak_planks` x32, slot 4 `bread` x8 (`logs/d3-01-setup-probe.log`). With a chest open, hotbar slot 0 is GUI slot 54.

## Results

| # | Sub-check | Result | Evidence |
|---|---|---|---|
| 1a | Chest, attempt 1 (`move_item` 54 -> 0): move blocked, chest stays empty | **PASS** | `logs/d3-02-chest-attempt1.log` |
| 1b | Chest, attempt 1 rerun (fresh match, `move_item` + GUI close): sword returns to inventory | **PASS** | `logs/d3-02b-chest-attempt1-close.log` |
| 1c | Chest, attempt 2 (fresh match, quick-move / drag / number-key swap): all blocked | **PASS** | `logs/d3-03-chest-attempt2.log` |
| 1d | After `laststand stop`: no sword in the chest; player inventory restored | **PASS** | all three chest logs |
| 2 | Item frame: kit bow cannot be placed; frame empty during and after the match | **PASS** | `logs/d3-04-item-frame.log` |
| 3a | Sanity: kit drop still blocked in a match | **PASS** | `logs/d3-05-sanity.log` |
| 3b | Sanity: chest interaction still works in LOBBY | **PASS** | `logs/d3-05-sanity.log` |
| 3c | Sanity: item-frame interaction still works in LOBBY (positive control) | **PASS** | `logs/d3-05-sanity.log` |

## Details

### 1. Chest containment (original D-3 failing case) - PASS twice

Each attempt used a fresh match: `laststand stop; laststand reset; laststand testmap`, both clients `/laststand join`, `laststand start`, `setblock 4 100 -6 chest`, `tp AgentView 4.5 100 -4.5`, open the chest from the client (`useItemOn`, output `chest use: Success[...]`), then the GUI action.

**Attempt 1 - `move_item {from:54,to:0}`** (`d3-02`):
- Expected: the sword cannot enter chest slot 0.
- Actual: `gui_action` returned `"carried":{"id":"minecraft:stone_sword",...}`, chest slot 0 empty; the second click (on the top inventory) was cancelled, so the sword sat on the cursor.
- `data get block 4 100 -6 Items` -> `4, 100, -6 has the following block data: []` (before and after).
- Inventory while the GUI was open: `[{Slot: 1b, bow}, {Slot: 2b, arrow 32}, {Slot: 3b, oak_planks 32}, {Slot: 4b, bread 8}]` (sword on cursor).
- After `laststand stop`: chest `[]`; inventory `[]` (pre-match inventory was cleared before joining, so the restored inventory is empty). No world item entity remained (`data get entity @e[type=item,limit=1] Item` -> `No entity was found` when probed afterwards) - the cursor sword is discarded with the kit, not duplicated.

**Attempt 1 rerun - same action, then `gui_action close`** (`d3-02b`, fresh match):
- After close: `AgentView has the following entity data: [{Slot: 0b, id: "minecraft:stone_sword", count: 1}, {Slot: 1b, bow}, ...]` - the sword returns to hotbar slot 0, no item entity.
- After `laststand stop`: chest `[]`; inventory `[]`.

**Attempt 2 - quick-move, drag, number-key swap** (`d3-03`, fresh match):
- `shift_click {slot:54}` (MOVE_TO_OTHER_INVENTORY): sword still in slot 54, chest `[]`.
- `drag {slots:[54,0],button:left}` (one raw slot in the top inventory): nothing moved, sword still in slot 54, chest `[]`.
- `click {slot:0,click:number,key:1}` (hotbar swap with chest slot 0): nothing moved, sword still in slot 54, chest `[]`.
- After close and `laststand stop`: chest `[]`, inventory `[]`.

### 2. Item frame containment - PASS

Fresh match (`d3-04`): `setblock 2 100 -6 oak_planks`, `summon item_frame 2 101 -6 {Facing:1b}`, `tp AgentView 2.5 100 -5`, select hotbar 2 (bow, `SelectedItemSlot` -> 1), client interact (`interact frame#7910 dist=1.44`).
- Before: `data get entity @e[type=item_frame,limit=1] Item` -> `Found no elements matching Item`.
- After the interact: still `Found no elements matching Item`; inventory still `[{Slot: 1b, id: "minecraft:bow", count: 1}, ...]`.
- After `laststand stop`: frame still has no `Item`.

### 3. Sanity - PASS

(`d3-05`, LOBBY except the drop part)
- **Chest in LOBBY**: torch x4 moved from hotbar slot 0 into chest slot 0 (`[{Slot: 0b, id: "minecraft:torch", count: 4}]`), then moved back out (chest `[]`, inventory `[{Slot: 0b, id: "minecraft:torch", count: 4}]`). Normal container play is not broken.
- **Item frame in LOBBY** (positive control for the frame path): the same `interact-frame.js` placed the bow: `Item Frame has the following entity data: {id: "minecraft:bow", count: 1}`. So the empty frame in the match is the fix, not a broken interaction.
- **Kit drop in match**: drop key pressed; `data get entity @e[type=item,limit=1] Item` -> `No entity was found`; inventory identical before/after (`stone_sword`, `bow`, `arrow` x32, `oak_planks` x32, `bread` x8).

## Notes / caveats

- The item-frame summon prints the vanilla quirk `Block-attached entity at invalid position: null` in both the match and LOBBY runs; the frame still exists and the LOBBY run places the bow, so it does not affect the result. No LastStand exception appeared in `latest.log` during the retest.
- A `move_item` into a blocked container leaves the stack on the cursor until the GUI is closed (vanilla behaviour); closing returns it to the inventory and nothing leaks.
- `qcart` was left alone (no items, no teleport).

## Final state

Server READY in LOBBY with `testmap` applied (`phase=LOBBY night=0 shop=0`, `placed=0 zombies=0`), `AgentView` and `AgentView2` connected in survival with empty inventories. No files outside `test-results/g4/g4b2/d3-retest/` were changed.

## Artifacts

- `test-results/g4/g4b2/d3-retest/D3-retest-report.md` (this file)
- `test-results/g4/g4b2/d3-retest/scenarios/d3-01-setup-probe.txt`, `d3-02-chest-attempt1.txt`, `d3-02b-chest-attempt1-close.txt`, `d3-03-chest-attempt2.txt`, `d3-04-item-frame.txt`, `d3-05-sanity.txt`
- `test-results/g4/g4b2/d3-retest/logs/` - matching `.log` per scenario
