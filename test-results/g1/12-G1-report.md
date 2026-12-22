# G1 Boot gate - results (LastStand)

Date: 2026-12-22
Instance: `1fe89678d3323bf9e55fdca7eca6ddeb` (temporary, Paper 26.3, heap 1024m, game port 25567)
Plugin: `LastStand-0.1.0.jar` (sha256 `B1E70738448593D88EE5DEAEE4DCEC922CD5CC121A5F3452866EDDBD24B82D1B`, identical to
`C:\Projects\last-stand\build\libs\LastStand-0.1.0.jar`)

## Environment (TESTING_PLAN §3)
- Paper `26.3-277-ver/26.3@1f0289c (2026-12-12T21:58:22Z)`, API `26.3.build.277-stable`, Java 25 (Zulu 25.0.5.1+2-LTS)
- `level-type=minecraft:flat`, `generate-structures=false`, `difficulty=normal`, `pause-when-empty-seconds=-1`
- Flat world verified in-game: `execute if block 0 -60 0 minecraft:air` passed and `0 -61 0` is grass_block.
  (First world creation logged a non-fatal vanilla `[Worker-Main-3/ERROR]: No key layers in MapLike[{}]`; the default
  flat preset was applied anyway. Not a LastStand issue.)
- Old `plugins/LastStand/config.yml` did not exist on this fresh instance; the plugin generated the default one
  (`07-g1.3-pristine-config.yml`) and it was restored after G1.3.

## Results

| Case | Result | Evidence | Notes |
|---|---|---|---|
| G1.1 Server starts, plugin enables, no exceptions | **PASS** | `04-g1.1-boot-latest.log`, `02-readiness-ready.json` | `[LastStand] Loading server plugin LastStand v0.1.0` + `[LastStand] Enabling LastStand v0.1.0`; no LastStand ERROR/SEVERE/exception lines. mctest readiness: process/booted/responsive pass, craftwire warn (hub disabled at creation). |
| G1.2 `testmap`, `status` | **PASS** | `05-g1.2-testmap-status.log`, `11-final-healthy-state.log` | `Test map built`; `phase=LOBBY night=0 shop=0`; `placed=0 zombies=0`. |
| G1.3a bad config: unknown block | **PASS** | `08-g1.3a-unknown-block.txt`, `08-g1.3a-unknown-block-latest.log` | `java.lang.IllegalStateException: config: unusable block NOT_A_BLOCK` (Arena.java:42), plugin disabled; server stayed up (`list` answered). |
| G1.3b bad config: no spawns | **PASS** | `09b-g1.3b-no-spawns.txt`, `09b-g1.3b-no-spawns-latest.log` | With `spawns: []`: `config: at least one spawn is required` (Arena.java:35), plugin disabled, server up. See nuance below. |
| G1.3c bad config: 2-number position | **PASS** | `10-g1.3c-two-number-position.txt`, `10-g1.3c-two-number-position-latest.log` | With `core: [0, 100]`: `config: a position needs [x, y, z]` (Arena.java:52), plugin disabled, server up. |
| G1.4 `stop` with no match, `reset` twice (and `clear` with nothing) | **PASS** | `06-g1.4-stop-reset.log` | No errors, no messages (nothing to do); server remained READY and answered `status` afterwards. |

Config restored after G1.3; final state: plugin enabled, `testmap`/`status` OK (`11-final-healthy-state.log`).

### G1.3b nuance (report, not a pass/fail change)
Deleting the whole `spawns:` key does NOT error: Bukkit merges the jar's embedded `config.yml` as defaults, so the
default spawn is used and the plugin enables (`09-g1.3b-no-spawns-latest.log` documents this). The case as intended
("no spawns") is exercised with an explicit `spawns: []`.

## Craftwire / bots on 26.3 (step 4, no G4 cases run)
- Hub: started `npx -y craftwire@0.11.2 serve` -> MCP at `http://127.0.0.1:7777/mcp`. `list_instances` works (empty).
- `server_info`: NOT possible - no Paper server is connected to the hub (the Craftwire Paper plugin is not installed in
  the instance and no `craftwire-paper-*.jar` exists anywhere under `C:\Projects`, `C:\Tools` or `%USERPROFILE%\.craftwire`).
- `bot_spawn kind=plugin`: `NO_INSTANCE: No Paper server (Craftwire plugin) is connected`.
- `bot_spawn kind=java` (bot runner started, 26.3 jars cached): **JOIN_FAILED** -
  `java.lang.NoSuchMethodError: 'java.util.Map net.minecraft.network.protocol.common.ClientboundUpdateTagsPacket.getTags()'`.
  So protocol bots are NOT viable on Paper 26.3-277 with this Craftwire build.
- Consequence: G4 player cases need a real client (`client_process`, Fabric agent 26.3 is available) or the owner
  playtest sheet; do not fake them. Hub and bot runner were left/stopped respectively; hub is still running on 7777.

## mctest fixes needed to get here
See `00-diagnosis-startup-stall.md` and `13-mctest-local-patches.diff`: stale binary rebuilt, plus two uncommitted local
patches (raw console drained to a separate file; restart path drains the process). The mctest source tree and installed
binary currently carry those patches.

## Leftovers
- `72a53f0bcf6cbdb0114b7ced30ac3798` persistent instance is still FAILED (user-owned; not touched by this task).
- The READY temporary instance `1fe89678d3323bf9e55fdca7eca6ddeb` is left running with LastStand deployed for the next task.
