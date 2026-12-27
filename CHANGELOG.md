# Changelog

This file tracks notable changes to **Last Stand**. The project follows [Keep a Changelog](https://keepachangelog.com/) formatting and [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Fixed

- Pristine map regeneration no longer double-rolls back or strands the runtime (#102): a completed `PristineRestore.rollback()` resets its stage, so the external rollback `MapLifecycle` attempts after an internal one is a safe no-op instead of erroring and leaving arena/chunk/state runtime unbound with a misleading "backup kept" message.
- Regeneration rollback no longer overrides the manual-resolution guard, and backup cleanup no longer reverts a successful restore (#103): `rollback()` refuses when both live and backup are valid with no transaction in flight (typed `RestoreRefusedException`), `MapLifecycle` responds to a refusal by rebinding the intact old world instead of rolling back, and `commitRestore()` treats backup deletion as best-effort (log + keep) rather than failing a regeneration that already succeeded.
- Map regeneration no longer writes blocks to the unloaded old world (#98): `MapLifecycle.clearRuntimeMemory()` discards both placed-block and creative-bypass-restore records via the new `Arena.discardPlaced()` (no world access), so `Game.stop()`/`removePlaced()` after an admin bypass edit can no longer throw against an unloaded world mid-regeneration.
- Pristine regeneration no longer deletes pristine terrain via crash-leftover coordinates (#99): the leftover record is dropped (`StateStore.forgetLeftoverBlocks()`) instead of being aired block-by-block on the freshly restored world; crash leftovers are still cleared normally on boot and map activation.
- Night no longer double-advances (#106): the previous night's WaveDirector stayed active after the final assault completed (the end-of-night path never marked it complete), so on the next night's first tick it ran before the `NIGHT_STARTED` event and called `Match.endNight()` a second time — skipping a night number, running `startDay()` twice, and starting a night while the match was back in DAY. `Game.startDay()` and `Game.stop()` now discard the finished director, making the sunrise path the single authoritative transition; `WaveDirectorTest` pins the lifecycle contract.
- Wave progress is now scoped to wave-owned zombies (#108): zombie deaths only decrement the current assault's alive count when the zombie was spawned by the WaveDirector. Admin/test spawns (`/laststand zombies spawn`, `/laststand debug zombie`) no longer skew or prematurely complete assault groups.
- `/laststand zombies clear` no longer stalls a running night (#107): bulk removal now reports each wave-owned removal to the WaveDirector, so a cleared assault can complete and the night can advance (or end) instead of hanging forever.
- Straggler culling no longer throws `ConcurrentModificationException` (#109): `cullStragglers()` iterates a snapshot of the live zombie collection instead of the live view that `forget()` mutates.
- `/laststand zombies spawn` now reports how many zombies were actually spawned (#113): it counts real `ZombieSpawner.spawn()` results and says "no eligible spawn group or safe surface" instead of a false success when zero were created.

### Added

- Cause-based zombie death animations (#57): every zombie model now ships `death` (generic topple for gunshots and other causes), `death_burn` (flail and collapse) and `death_explode` (thrown ragdoll that shrinks away). Flamethrower hits/burn ticks, launcher blasts and tripmines tag their lethal damage, while Bukkit fire/explosion damage causes are detected as a fallback; corpse models still close after 24 ticks and are now also closed (with their timers cancelled) on match stop/plugin disable so no model is left behind.
- Multiple player spawn points per map (#46): `player-spawns` now accepts a map form with `strategy: spread|random`, `surface` and a `locations` list where every entry has `at`, optional `yaw` and `pitch` (the legacy list and `player-spawn` forms still work). Players are distributed across the points at match start (spread uses every point before repeating), keep their assigned point for void/kill respawns and the next-day revive, and every point is validated for bounds and a safe surface, gets its own no-build pad, and is checked by `/laststand maps validate`; the test world floor and map diagnostics cover all spawns.
- Deterministic debug/test hooks under `/laststand debug` (alias `/laststand test`): `item <weapon> [ammo] [player]`, `zombie <type> [count]`, `map <id>`, `night [n]` (start night `n` or toggle day/night), `shop <item>` (simulates a purchase without a player), `modifier <none|fog|swarm|climbers|roll>` (forces or rolls tonight's modifier) and `reset` (stops the match and clears zombies, placed blocks and utilities), alongside `status` and `ammobox`. Backed by pure/guarded hooks (`Match.forceNight`, `Game.debug*`, `ArgumentTypes.choices`) with unit tests.
- Final Stand 2-style Bandage replaces Bread in the Medicine shop: 2 Bandages for $40 (sell $20), 10% max HP heal over a 1.5 s channel, usable on yourself or a standing teammate within 3.5 blocks (sneak forces self-heal). Custom 3D held/GUI item (`laststand:bandage`, `Material.PAPER`) and a BetterModel `bandage_wrap` torso animation; one bandage is consumed only when the heal completes, and slot changes, drops, quits or match end cancel the channel.
- Deployable utility system and three Utilities shop items: **Sentry Gun** ($650, automatic turret with a finite 80-round/night ammo pool), **Tripmine** ($250, one-use proximity blast after a 1 s arming delay) and **Floodlight** ($400, night vision for nearby allies plus glowing/slowed zombies in its 12 m radius). Each is placed on top of a block with a right-click, has a team-wide active cap, credits the deployer for kills, and is removed at sunrise, on results/stop and on plugin disable. Every value and toggle is under `utilities`; `utilities.models` switches between bundled BetterModel devices and vanilla fallbacks. Added original `sentry_gun`, `tripmine` and `floodlight` models and pure placement/blast rules with tests.
- Dedicated lobby lifecycle (Stage 1 / issue #68): validated `lobby.world` and spawn (`lobby.x/y/z/yaw/pitch`), routing of non-participants to the lobby on join and respawn, an explicit `RESULTS` phase with a chat summary (round reached, base health, kills and revives), and configurable `match.results-seconds` before participants return to the lobby.
- Game design reference: `GAME_DESIGN.md` documents the intended full-game direction (dedicated lobby, session/results lifecycle, base-first objective, assault waves, shop redesign, perks) and the staged implementation roadmap. Issue #68 tracks Stage 1 (full game lifecycle).
- M203 kit launcher: a single-shot 40mm launcher (1-round magazine, 12 reserve, auto-reload after every shot, 2.8 s reload) with a bigger, harder-hitting blast than the Grenade Launcher (65 vs 45 damage, 5.5 vs 4.0 radius). Every value is configurable under `weapons.m203`.
- Shared explosive VFX redesign: both launchers use one `ExplosionFx` timeline (flash, fireball, expanding shockwave ring, fire columns, embers and lingering smoke), a new `explosion_blast` BetterModel, and original `laststand:explosion`, `laststand:gun_m203` and `laststand:reload_m203` sounds.
- Weapon VFX framework: every weapon has a `WeaponStyle` (palette, blazing tracer, muzzle flash, impact burst, custom fire/reload/ambient sounds with vanilla fallbacks). Hitscan guns use BetterModel `tracer_*` beams with particle fallback; the M9, M1911, Skorpion, Grenade Launcher and Flamethrower now share one `WeaponVfx` service, pack sounds (`sounds.json`) and particle styling.
- Early-game hitscan guns: M9 pistol in the starting kit (replaces the stone sword), M1911 ($300) and Skorpion SMG ($450) sold in the shop. Damage, range falloff, spread/flare, magazines, reserve, supply cost and reload times are configurable under `weapons`.
- Shared ammo system: magazine and reserve per gun, one team ammo box restocked in the shop. Fuel canisters and free dawn ammo are removed.
- Zombies emerge from the ground with block particles and a dig sound instead of popping in; `zombies.spawn-animation-ticks` sets the length (`0` disables).
- Grenade Launcher and Flamethrower kit weapons: a ballistic snowball-tossed charge with an area blast, and a short-range flame cone with burn over time. Ammo/fuel are carried on the item with dawn refills and every number is configurable under `weapons`. Both damage only managed zombies and never blocks, players or the arena.
- Perk selection and loadouts: `/laststand perk` opens a lobby GUI to pick one perk per category (Offense, Defense, Economy). Selections save to `profiles.yml` and are snapshotted into each participant at match start, so they lock for the match and reload on the next one. Nine perks have effects: Marksman/Demolitionist/Quickdraw (damage, explosives, reload), Reinforced/Medic/Adrenaline (+4 max health, faster revives, post-revive damage reduction), and Payday/Scavenger/Quartermaster (+$100 per night survived, +15% kill rewards, -20% ammo restock cost).
- Repository documentation: README, CONTRIBUTING, SECURITY, CHANGELOG, GPL-3.0 license, CI workflow, Dependabot config, issue templates and a pull request template.
- Per-player cash (`Wallet`): kill rewards per zombie type and a night-survival bonus, reset each match; late joiners get the night bonuses they missed.
- Shop: an emerald shop item opens a 9-slot shop by day near the core, selling blocks, food, arrows, weapons, armor and shop repair. Prices and rewards are configurable.
- Runner zombies (night 3+), Bomber zombies (night 7+, 2 s fuse, break only player-placed blocks) and the Brute boss (nights 5, 10 and 15; 5x claw and shop damage; HP on the boss bar).
- Night modifiers from night 3: Thick Fog, Swarm and Climber Night, announced at dawn and never twice in a row; `/laststand modifier` forces one.
- Ten special zombie types that replace some walkers from night 2 on (12% rising to 55%): Crawler, Armored, Spitter, Boomer, Toxic, Long Arm, Riot, Flamer, Electric and Guardian, each with its own look and power. `zombies.disabled` turns types off; dawn announces debuts.
- Riot shields block arrows and bolts from the front; Boomer blasts break only player-placed blocks; Spitter and Toxic leave poison clouds on death.
- `map-presets` config switch to disable the map preset commands.
- PacketEvents 2.15.1 is now a required dependency (`depend` instead of `softdepend`), with a dedicated packet subsystem: `PacketManager` owns listener registration/lifecycle, input and advancement listeners are separate, and startup fails clearly if PacketEvents is missing or does not support the server version. There is no Bukkit-only fallback.
- Real advancement toasts: unlocking an achievement sends a synthetic `laststand:` advancement definition and progress, so clients show a genuine Minecraft toast. Vanilla advancement suppression no longer hides these; synthetic definitions live in one persistent `laststand:root` tab and are refreshed on rejoin or cleared when advancements are disabled.

### Changed

- Replaced the Medicine shop entry `bread` (4 Bread, $20) with `bandage` (2 Bandages, $40, sell $20) and its 3D model/texture assets; prices are still config-overridable via `shop.prices.bandage`.
- BetterModel dependency bumped from 3.8.0 to 3.9.0 (the 26.3 build); the bundled plugin jar in `run/plugins` is replaced. The 3.9.0 API is compile-checked by the Gradle build.
- Match lifecycle: only players who joined before match start participate; late joiners wait in the lobby without a kit or catch-up cash. Saved inventories are restored by slot and teleported to the configured lobby on normal completion, stop, leave and crash recovery, keeping the durable backup until restoration succeeds. The lobby world is protected from arena map activation, unloading and regeneration, and regeneration evacuates to the configured lobby spawn. Legacy `hub.*` config keys are replaced by `lobby.*` with no fallback to the survival overworld.
- Thick Fog visual: replaced the particle/weather approximation with a depth-aware `laststand:fog` post-effect shader, activated per player with the native 26.3 `/posteffect add/remove` commands only after the resource pack loads. Downed players retain it; OUT/spectators, sunrise, match end/stop, departure and bleed-out clear it. The old rain/cloud/smoke fog particles and the match storm toggle were removed.
- Command system redesigned: `/laststand` commands are metadata-driven nodes in `dev.laststand.command` (grouped under `match`, `zombies`, `maps`, `arena`, `debug` and `help`) with centralized permissions, argument validation, tab completion and registry-generated help; the old flat `DevCommand`/`Subcommand` tree is gone. Old root-level paths (`start`, `stop`, `skip`, `spawn`, `modifier`, `status`, `ammobox`, `clear`, `reset`, `regenerate`, `map`) moved to their groups; invalid arguments are rejected with usage instead of clamped or ignored.
- Weapon feel: all six guns now draw their colors, tracer/impact models, blast or flame effects and sounds from `WeaponStyles`; the Grenade Launcher and M203 share one redesigned explosion look and sound, and the flamethrower loop is a single 1 s retriggered cue.
- Nights now end at sunrise on a countdown instead of when a wave dies; each night is longer than the last (`match.night-base-seconds`, `night-growth-seconds`, `night-max-seconds`, defaults 60/24/400), and the last sunrise wins the match.
- Zombies spawn continuously all night (a per-second drip that grows with night, team size and time toward sunrise, capped by `match.max-alive`) instead of one fixed wave; the type mix still follows the night's walker/climber/runner/bomber ratios with specials, and the Brute appears at the midpoint of every fifth night.
- The day/night switch fades the world clock (sunset and sunrise) instead of jumping; at sunrise the remaining zombies burn in the daylight and are cleared a few seconds later.
- Straggler removal is per zombie by idle time: glow at 45 s, remove at 90 s. Real climbs and other progress keep a zombie alive. The wave backstop is gone.
- Saved inventories and placed blocks persist to `state.yml`, written atomically, so a crash no longer loses items or leaves unbreakable blocks. Leftover state is restored on join or reconnect.
- `subwaymap` spawn is 70 blocks from the core.
- Starting kit is gear only; dawn gives arrows instead of a refill kit, and everything else is bought.
- Every fifth night brings a Brute instead of the old flat 30% wave size bonus.
- A stuck Brute is sent back to a spawn instead of being removed as a straggler.

### Fixed

- Map reset/regeneration now restores administrator edits made with build bypass: bypass-placed blocks return to the block they replaced, bypass-broken natural terrain is put back, and only non-bypass placed blocks are cleared to air. Previously bypass edits were untracked, so a soft reset left them in the world.
- Synthetic advancement packets no longer reset the client's advancement state: awards are incremental (`reset=false`, `showAdvancements=true`) and resolve through a single `laststand:root` parent so the tab persists instead of being a root-less, per-toast entry. The suppression listener now leaves synthetic packets untouched instead of rebuilding them, and mixed packets pass through rather than discarding unrelated entries.
- PacketManager registration rollback now also covers `LinkageError`, attempts to unregister both listeners independently, and normal unregistration is best-effort for both.
- PacketEvents lifecycle now tracks input/advancement registration separately, retries and logs failed removals with listener identity and the full exception, and preserves failed-removal state for a later cleanup attempt. Mixed advancement packets are logged at FINE and passed through; advancement icons are built per recipient client version (server fallback) instead of the latest release; cleanup is scheduled only after a successful send.
- `onDisable` makes a bounded second unregister attempt for a genuinely failed listener removal; docs now state that retries require another `unregister()` caller and that no automatic retry occurs after the second attempt.
- Shop: buying the armor set no longer overwrites worn pieces (only empty slots are filled), and the menu no longer reopens after the player closes it post-purchase.
- Shop: leaving and rejoining mid-match no longer repeats the catch-up cash, while a rejoin still receives the kit (a player who left was restored to their lobby inventory).
- Modifiers: `/laststand modifier` is refused when `modifiers.enabled` is false.
- Zombies: an exploded Bomber is dropped from the spawner bookkeeping (max-alive throttle, boss bar and status counts).
- Zombies: regenerated all bundled models with textures and valid animator bindings; removed the obsolete `showTo`, resource-pack-status and zombie-equipment packet workarounds now that BetterModel handles visibility and joining players.
- Config: `map-presets` now defaults to `true` in code, matching the documented default; installs without the key can run the map presets again.
- Dev: bad `/laststand` arguments print the usage line; map presets reset the subway overhang past the arena edge; a full inventory no longer loses the block refund on break; the first map slab step no longer overwrites the shop wall.
- README: `blocks` values are the claw hits needed to break a block, not counts.
- Player state: a failed inventory backup no longer clears the live inventory (join/start abort instead), a restore keeps the backup until the world, teleport and removal write succeed, and state writes roll back in memory if the file write fails.
- Combat: non-participant players can no longer damage active participants, while mobs such as zombies can still damage them; teammates still cannot hurt each other. Hanging map decorations can no longer be damaged or broken during a match.
- Map lifecycle: soft regeneration re-acquires the arena chunk tickets after the reset; the state-file flush stays bound to the same world/placed objects.
- Maps: automatic spawn no-build pads now cover the full vertical surface-search range (including below the configured block) for spawn groups and the player spawn, and player-spawn surface limits from map.yml are honored for spawn resolution.
- Recovery: a failed backup deletion now marks the recovery pending and blocks/kicks the player on join; same-boot retries delete the stale backup without reapplying it, while a new boot reapplies it before retrying. Multi-player match start now writes all backups in one atomic batch, rolling back every entry if any write fails, so a late failure cannot leave orphaned backups.
- Hanging entities: only participant-caused breaks are cancelled during a match via `HangingBreakByEntityEvent`; explosions remain protected by the existing handler, and other removers follow the documented map-integrity policy.
- Maps: spawn groups reject negative surface rise/drop values instead of silently disagreeing with the resolver.
- Sunrise: zombies are switched to daylight burning at sunrise and burn out naturally; the old hard clear 9 s after sunrise is now a 40 s backstop only for zombies that could not burn.
- Weapons: Grenade Launcher/M203 auto-reload is configurable (`auto-reload`, default true); a failed reload reports out-of-ammo instead of failing silently, and the progress text is cancelled when the reload actually ends (switch, down, disconnect).
- Weapons: the flamethrower burn now shows body-level flame particles (in addition to the head indicator) and a stronger impact flare, so burning zombies read clearly while taking burn damage.
- Match cap: the Brute now waits for a free slot under `match.max-alive` rather than spawning above the cap.

## [0.1.0] - Unreleased

Initial version.

### Added

- Day/night match loop with configurable night count and day length, plus a ready vote to skip the day.
- Zombie waves with Walkers and Climbers, scaling by night and player count, and increasing health per night.
- Shop core with its own health pool that zombies attack.
- Down, revive and bleed-out states for players.
- Build rules: arena bounds, height limit, no-build zones and a material whitelist.
- Map presets: `testmap`, `firstmap` and `subwaymap`.
- `/laststand` (alias `/lstand`) commands for joining, leaving, readying, starting, stopping, skipping, spawning zombies, placing walls, showing status, clearing zombies and resetting.
- `laststand.admin` and `laststand.bypass` permissions and a configurable `config.yml`.
