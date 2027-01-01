# Last Stand — Game Design Document

**Status:** Foundational design / implementation reference  
**Project:** [kub0san/last-stand](https://github.com/kub0san/last-stand)  
**Related issue:** [#68 — Full game lobby and match lifecycle](https://github.com/kub0san/last-stand/issues/68)  
**Design direction:** Cooperative, round-based zombie defense inspired by Final Stand 2, with a deliberately smaller initial feature set.

---

## 1. Vision

Last Stand is a cooperative zombie-defense game. Players prepare a base, acquire supplies, construct defenses, and survive increasingly difficult zombie assaults. The base is the primary objective. Players are defenders, not the objective themselves: an eliminated player must not automatically end the match while the base remains standing.

The game should feel like a self-contained experience rather than a minigame attached to a survival world. Players enter a dedicated lobby, join a match, play through a sequence of preparation and defense rounds, receive a results summary, and return to the lobby.

Final Stand 2 is a major design inspiration, but Last Stand should take a more focused approach. The intention is to reproduce the broad gameplay rhythm and useful interaction patterns without immediately reproducing every system, item, upgrade, or progression mechanic.

### Design pillars

1. **The base is the objective.** The team succeeds by protecting it, not by keeping every individual alive.
2. **Preparation matters.** The daytime phase is a meaningful opportunity to shop, build, repair, and coordinate.
3. **Pressure escalates.** Later rounds introduce larger and more demanding assaults, special zombies, bosses, and occasional modifiers.
4. **Systems should be understandable.** Players should be able to understand what they can buy, upgrade, build, and expect from the next assault.
5. **Presentation is part of the game.** Custom models, textures, animations, sound, and clear HUD feedback should make Last Stand feel distinct from ordinary Minecraft gameplay.
6. **Keep the first version focused.** Build a strong core loop before introducing extensive progression, complicated item trees, or many secondary mechanics.

## 2. Core gameplay loop

The primary loop is:

**Lobby → Match Start → Preparation → Defense → Sunrise → Preparation → ... → Results → Lobby**

A match contains up to 15 numbered rounds by default. Each round consists of one preparation period followed by one night of zombie assaults. Clearing all assaults in a night advances the match to the next round. Clearing the final round wins the match. Destruction of the base ends the match in defeat at any point.

A round is not the same thing as an individual zombie wave. A round is the full preparation-and-defense cycle; a night contains multiple sequential assault groups.

### Match state model

The implementation should model these states explicitly:

| State | Purpose |
|---|---|
| LOBBY | Players wait, select perks, and prepare to join a match. |
| PREPARATION | The team has a fixed period to shop, build, repair, and prepare. |
| DEFENSE | The Wave Director runs the night's assault groups. |
| RESULTS | The completed match summary is shown before participants are returned to the lobby. |

The defense state may have internal substates such as dusk transition, assault active, assault break, and dawn transition. These should not be confused with separate match sessions.

The initial server design supports one active match session at a time. Players who are not participants remain in the lobby. Multiple simultaneous matches and matchmaking across arenas are outside the initial scope.

### Match start

At match start:

1. Confirm the participants and their selected perk loadouts.
2. Persist each participant's pre-match player-state snapshot before clearing or replacing anything.
3. Initialize the session identifier, round counter, base health, player wallets, statistics, and shared resources.
4. Prepare/reset the selected arena and its match-owned state.
5. Teleport participants to their configured arena spawn points.
6. Give the match kit and apply the snapshotted perks.
7. Begin the first preparation period.

The existing admin start command may remain the initial way to launch a match. A polished player-facing queue, ready-up screen, countdown, and automatic matchmaking policy can be designed separately rather than being guessed during the lifecycle work.

## 3. Lobby and player lifecycle

### Dedicated lobby

Last Stand must have a dedicated, persistent lobby world. It must not use the server's survival overworld as a fallback. The lobby is independent of map worlds and must not be unloaded, reset, or modified by arena map lifecycle operations.

The lobby world and spawn should be configured explicitly. A missing or invalid lobby world/spawn should produce a clear startup error or an explicit setup path; the plugin must never silently fall back to the primary server world.

All non-participants should be routed to the lobby on normal server entry/respawn according to the server's game-server policy. Participants are teleported to the arena when their match begins. After a match ends, all participants return to the lobby.

### Participant separation

Being online or standing in the lobby must not make a player a match participant. Lobby presence, match queue membership, and active session participation should be separate concepts.

Players joining after a match has started wait in the lobby for the next match. They must not be inserted into a running session, receive a catch-up kit, or receive free round rewards.

### Disconnect and reconnect

A disconnect must not end the match or be treated as base destruction. Preserve the participant's session identity and match state so that reconnecting does not create a fresh participant or grant a new kit/rewards.

Reconnection must preserve whether the player was standing, downed, or out. An out player reconnects as an out/spectating participant. A standing participant must not receive a free revive or resource refill merely by reconnecting. Exact reconnection placement and temporary disconnect grace handling should be implemented as explicit session rules.

### Player-state restoration

Pre-match inventory and relevant player state must be persisted before the match takes ownership of the player. Restoration must be safe across normal completion, manual stop, disconnect, and server crash/restart.

On normal match completion, the canonical destination is always the configured Last Stand lobby. Do not restore a saved pre-match location if it points to the survival overworld or another unrelated world. Restore the player's saved inventory and appropriate non-match state, then teleport them to the lobby spawn.

If restoration fails, retain the durable recovery record and retry safely. Do not silently discard the backup, duplicate items, or leave the player stranded in the arena. The existing recovery mechanism should be preserved and extended where necessary rather than replaced without cause.

## 4. Base objective and player survival

### Base health

The base is the team's shared objective and has one health pool per match session. The existing shop core can continue to represent the objective's damageable core, but player-facing language should consistently describe it as the base/base core.

Zombies ultimately seek to damage the base. Nearby players may attract or temporarily distract zombies, but player targeting must not replace the base as their strategic destination. Once a player is no longer a valid local target, zombies resume their attack on the base.

Base health reaching zero immediately ends the match in defeat and transitions to RESULTS. The base can be repaired during preparation through eligible shop purchases. Future base upgrades may affect shared base properties, but those upgrades must be distinct from individual player equipment.

### Downed and out states

Player survival has three gameplay states:

| State | Behavior |
|---|---|
| STANDING | Can move, defend, build, shop when permitted, and revive teammates. |
| DOWNED | Cannot fight normally; can be revived by a teammate before the bleed-out timer expires. |
| OUT | Spectator for the remainder of the match; cannot participate in combat or revive others. |

A teammate revives a downed player by remaining close and sneaking for the configured revive duration. The revive should have clear progress feedback for both players, plus appropriate visual and audio effects. The current proximity-and-sneak interaction is a suitable foundation.

Bleed-out changes DOWNED to OUT. Being OUT does not end the match. Even if every participant is OUT, the match continues while the base has health. Zombies continue advancing and attacking the base without requiring a standing player.

Only base destruction causes defeat. The final assault being cleared causes victory. Admin stop or infrastructure failure are administrative/technical endings, not normal gameplay outcomes.

## 5. Round and Wave Director

The current per-second continuous spawn drip should be replaced by a dedicated wave/assault progression system.

### Assault structure

Each night consists of multiple assault groups:

1. The night begins after the sunset transition.
2. The first assault group is spawned/activated.
3. The current group remains active until all of its zombies have been eliminated or otherwise validly resolved.
4. A short configurable break gives players a readable transition.
5. The next assault group begins.
6. After the final group is cleared, the night ends and sunrise begins.

Only one assault group is considered active at a time. The next group must not begin merely because its initial spawn request was issued; all queued spawns and all living members of the current group must be accounted for. The configured maximum-alive limit may require a group to be released in batches, but the group remains the current assault until all of its members are resolved.

The HUD should communicate the current round, assault number/progress, remaining enemies when practical, and whether the team is between assaults. Exact counts may be hidden or approximate if showing them would create unnecessary implementation or performance cost.

### Difficulty progression

The default run contains 15 rounds. Assault count, group size, zombie composition, health scaling, and special encounters increase with round number and should also account for the number of participants.

The balance model should be deterministic and data-driven enough to test. It should not rely on unbounded random composition that can make two runs of the same settings wildly different. Random selection can be used within defined composition ranges.

Special zombies should unlock at defined progression points. Boss encounters are expected on rounds 5, 10, and 15, preserving the current project's existing boss-round identity unless later playtesting changes it.

### Night length

Preparation has a fixed default duration of five minutes. Night duration should grow naturally as later rounds contain more and harder assault groups and longer transitions.

A fixed night timer must not force sunrise while a legitimate assault remains active. Night duration may have an estimated target or warning threshold for HUD/balance purposes, but it is not the normal condition for completing a night. Stuck entities and spawn failures must be handled by explicit recovery/culling logic so they cannot hold a session forever.

The final group's completion triggers the sunrise transition. The transition should be gradual, using the existing time-fade foundation.

### Group accounting and reliability

The Wave Director must account for:

- Zombies spawned and assigned to the active assault.
- Zombies still queued because of the alive-entity cap.
- Zombies currently emerging/spawning.
- Zombies killed, removed by valid cleanup, or otherwise resolved.
- Spawn failures and invalid spawn locations.
- Stuck-zombie recovery so one unreachable entity cannot block round progression forever.

A group is complete only when no pending spawn and no unresolved living member remains. Administrative spawning should not accidentally count as a member of the active assault unless explicitly requested.

## 6. Preparation and day/night presentation

### Preparation phase

The default preparation duration is **300 seconds (5 minutes)**. During preparation, players may:

- Open the base shop while within its interaction range.
- Purchase eligible items and shared base improvements.
- Sell eligible owned items.
- Upgrade supported items.
- Build and repair defenses.
- Revive or regroup as the game rules allow.
- Review the upcoming round/modifier warning.

The existing all-player ready vote may remain as an optional way to end preparation early when everyone eligible agrees. It should not be required to progress.

### Visual transition

The day-to-night transition should gradually move through sunset rather than abruptly changing the world clock. Sunrise should similarly transition back to day. The current transition implementation is a good foundation; tune duration and effects later through playtesting.

The night should feel shorter in early rounds and substantially longer in later rounds through the number and difficulty of assaults. Do not artificially shorten a night by ending it while enemies remain.

## 7. Base shop and economy

The base is also the main shop location. The shop should be a prominent in-world interaction, not an inventory item that players must carry.

### Proximity interaction

When a standing participant enters the configured shop radius during preparation, display a contextual HUD prompt such as **F — OPEN SHOP**. Prefer a resource-pack font glyph in the actionbar for a distinctive visual treatment. A normal actionbar text prompt is an acceptable fallback.

Pressing the offhand key (F by default) while the prompt is active opens the shop. The prompt disappears when the player leaves the interaction range, becomes ineligible, or the preparation phase ends. The actionbar is a prompt, not a clickable control.

Right-clicking a dedicated in-world shop terminal may be supported as a secondary interaction. The emerald/shop-token item should be removed from the normal match kit once the new interaction is active.

The offhand key is already a contextual action in Last Stand. Shop interaction must be integrated into that existing bind system without breaking weapon reload or shared-ammo-box refill behavior. Define and test a clear priority for overlapping contexts.

### Categories

The initial categories are:

| Category | Responsibility |
|---|---|
| Base | Base health, base improvements, and construction-related purchases. |
| Guns | Reserved category for the game's existing and future ranged equipment catalogue. |
| Utilities | General-purpose support items and utility purchases. |
| Medicine | Healing and player-recovery purchases. |

Category identifiers should be stable and separate from their visible display names so names can be changed without changing item IDs or persisted data.

### Purchase and item-detail interactions

The main shop is a categorized GUI. Left-clicking an item purchases it. Right-clicking opens that item's detail/management view.

The detail view should show the item's description, current ownership/state, purchase price, sale value when eligible, current upgrade level, available next upgrade, and its cost. It should expose only operations supported by that item.

Supported item operations may include:

- Purchase or repurchase.
- Sell, when the item is eligible for resale.
- Upgrade, when the item has defined upgrade levels.

Do not assume every item supports selling or upgrading. Consumables may be sellable only under explicit rules and may not have upgrades. Installed/shared base improvements should not be casually sellable after purchase.

The UI should provide clear affordability and availability feedback, prevent accidental purchases, and update displayed cash and item state after successful transactions. Menus must be safe against shift-clicks, number-key swaps, drags, stale menu state, disconnects, and match/phase changes.

### Item ownership and upgrades

Separate individual ownership from shared base state:

- **Personal items** belong to one participant and are managed through that player's inventory/item state.
- **Shared base improvements** belong to the match session and affect the entire team/base.
- **Consumables** are consumed according to their defined use and cannot be duplicated by menu reopening or reconnecting.

Each item should declare whether it is purchasable, sellable, and upgradeable. Upgrade tracks are item-specific and have explicit levels, prices, effects, and maximum levels. Avoid creating a generic upgrade system that assumes every item upgrades in the same way.

Sale values must be explicitly configured and lower than the equivalent purchase value unless a deliberate design exception exists. Selling must not allow profit loops, duplicate items, or conversion of free starting-kit items into cash. Track item provenance where necessary so only eligible purchases can be resold.

### Economy

The initial economy uses **individual match-only cash**. Players earn cash through defined match actions such as zombie kills and round survival rewards. Cash resets when a new match begins and does not persist between matches.

Buying a personal item spends the buyer's cash. Buying a shared base improvement also spends the purchaser's cash but updates shared session state. Do not introduce a shared team wallet unless a later design decision explicitly calls for it.

Persistent currency, account-level purchases, trading, and a long-term progression economy are out of scope for the initial game.

## 8. Night modifiers

Night modifiers are occasional rule changes that alter an eligible defense night.

Initial selection rules:

- A normal eligible round has a **25% chance** to receive a modifier.
- Rounds **5, 10, and 15** always receive a modifier.
- Modifiers are not selected before the configured starting round.
- The same modifier should not occur on consecutive rounds.
- If modifiers are disabled globally, no random or guaranteed modifier is applied.
- A modifier is selected before the night and announced during preparation, giving players time to react.

The initial modifier catalogue can build on the existing Thick Fog, Swarm, and Climber Night concepts. Each modifier should change a limited number of clearly communicated rules. Avoid stacking several modifiers or adding complex modifier combinations until the base system is proven.

The Wave Director and modifier system must agree on which values a modifier can affect. For example, a modifier may change group composition or enemy properties, but it must not corrupt the group's spawn accounting or completion condition.

## 9. Building system

The current build-piece prototype should be evolved rather than discarded. It already supports a dedicated tool, ghost previews, wall/ramp/floor placement, material consumption, and arena placement rules.

The intended visual identity is a Fortnite-inspired construction tool, represented by a custom hammer model rather than the current stick. This is an interaction and presentation reference, not a requirement to reproduce Fortnite's exact mechanics.

Initial building pieces remain deliberately limited to:

- Wall.
- Floor.
- Ramp.

Expected interaction flow:

1. Equip the build hammer.
2. Select the desired piece.
3. Preview its placement before committing.
4. Rotate or adjust the placement where supported.
5. Confirm placement or cancel.
6. Consume the required material only after all placement checks pass.

Placement must continue respecting arena bounds, build height, no-build regions, material rules, collision checks, and match phase restrictions. More pieces, traps, automated defenses, and advanced construction features are deferred.

## 10. Zombies, models, and animation

Zombies are a major part of Last Stand's identity. Each zombie variant is intended to have its own model and texture, with appropriate animations and a dedicated death presentation.

The visual system should support, as appropriate for each variant:

- Variant-specific model and texture.
- Idle animation.
- Locomotion animation.
- Attack or ability animation.
- Spawn/emergence presentation.
- Death animation.

The existing BetterModel integration and zombie emergence foundation should be extended. Establish the complete pipeline with one representative variant, verify cleanup and entity lifecycle behavior, and then expand it to the remaining variants.

Death animation handling must be coordinated with the underlying entity lifecycle. A zombie should not visually disappear before its death sequence is complete, and delayed removal must not allow a dead entity to keep an assault alive or interact with players/base. The gameplay entity state and visual model state should have a clear owner and cleanup path.

New melee weapon types and further weapon usage animations are future content/polish. They are not prerequisites for the lobby, base-objective, wave, or shop architecture.

## 11. Perks and loadouts

The initial perk system has three categories with three perks in each category:

| Category | Number of choices |
|---|---:|
| Offense | 3 |
| Defense | 3 |
| Economy | 3 |

Each player selects **one perk from each category**, for a total of three selected perks. The visible category name may be changed later, but Economy is the preferred replacement for Money.

Perk rules:

- Perks are selected and changed in the lobby only.
- The selected loadout is saved to the player's profile.
- At match start, the loadout is snapshotted into the session.
- The snapshot cannot be changed during the match.
- Reconnecting to the same session preserves the original snapshot.
- Players joining after match start wait in the lobby and cannot affect the current session.

The first implementation should provide the selection/profile framework and locking behavior. Exact perk names, effects, stacking rules, and balance values should be designed separately before implementing individual perks. Do not introduce perk unlock trees, randomized perk rolls, or permanent stat progression yet.

## 12. Results and match completion

A match ends normally in one of two ways:

- **Victory:** The team clears every assault in the final configured round.
- **Defeat:** The base core reaches zero health.

The RESULTS state should present a clear victory/defeat message and a concise summary. At minimum, record and report:

- Final round reached.
- Victory or defeat.
- Final/base health state.
- Total zombie kills and individual player kills.
- Team and individual revives.
- Useful contribution information supported by reliable session statistics.

A chat summary is required, matching the current intended direction. A title/subtitle or results GUI may supplement it. Keep the results period short and configurable; the current ten-second ending window is a reasonable starting point for testing.

After results:

1. Stop wave spawning and remove/clean up match-owned entities and effects.
2. Close shop and other match inventories.
3. Save profile/session statistics that are meant to persist.
4. Restore each participant's saved player state using the recovery-safe path.
5. Teleport every participant to the configured lobby spawn, regardless of their original location.
6. Clear the session and return to LOBBY.

A player must never be left in the survival overworld or arena as a side effect of normal match completion.

## 13. Data, configuration, and architecture boundaries

The design should extend the current data-driven approach instead of hardcoding every map and balance decision into the game loop.

Suggested ownership boundaries (conceptual responsibilities, not mandatory class names):

| Area | Responsibility |
|---|---|
| Lobby / hub service | Load and validate the dedicated lobby world, spawn, and lobby routing. |
| Session lifecycle | Own participants, session identity, state transitions, start/stop/results. |
| Match objective | Own base health, repair, and defeat detection. |
| Wave Director | Own round composition, assault queues, active-group accounting, and night completion. |
| Shop catalogue/service | Own categories, item definitions, transactions, sell rules, and upgrade tracks. |
| Perk profiles | Own lobby selections and immutable per-session snapshots. |
| Presentation | Own HUD prompts, results presentation, model/animation lifecycle, and sounds. |

Avoid turning this into an unnecessarily generic framework. Keep responsibilities clear, but let implementation review determine the appropriate concrete class structure.

Configuration should distinguish:

- Global game rules and tuning.
- Hub world and hub spawn.
- Per-map geometry, objectives, build zones, and spawn groups.
- Data-driven shop catalogue and item upgrade definitions where useful.
- Perk definitions and effects once those are designed.

Player profiles may retain selected perks and lifetime statistics. Match wallets, base health, assault state, and temporary item state are session data and reset with a new match unless a future feature explicitly says otherwise.

## 14. Implementation roadmap

Implement in dependency order. Do not attempt to build all systems in one change.

### Stage 1 — Full game lifecycle (Issue #68)

Scope:

- Dedicated persistent lobby world and validated spawn.
- Route non-participants to the lobby.
- Explicit lobby/match participant separation.
- Session start and end transitions.
- RESULTS state and basic results summary.
- Return all participants to the lobby after results.
- Safe, durable inventory/player-state restoration through stop, disconnect, and restart paths.
- No fallback to the survival overworld.

Acceptance criteria:

- A fresh player enters the configured lobby, not the survival world.
- Starting a match teleports only selected participants to the arena.
- Non-participants remain in the lobby while a match runs.
- Ending or stopping a match returns all participants to the lobby.
- Original inventory is restored exactly once; a crash/restart does not lose or duplicate it.
- A failed restore retains a recoverable backup and does not silently discard it.
- The lobby world is never treated as an arena map or unloaded by map lifecycle operations.

### Stage 2 — Base-first objective and player states

Scope:

- Base destruction becomes the only normal defeat condition.
- DOWNED and OUT states are separated from match completion.
- The match continues with every player OUT.
- Zombies continue toward the base without a standing target.
- Reconnect behavior preserves session state.

Acceptance criteria:

- A solo player becoming OUT does not end the match.
- A team with every player OUT continues until the base is destroyed or the game is otherwise completed.
- Revive works only for an eligible standing teammate and respects its configured duration.
- Base health reaching zero ends the match once, without duplicate results/restoration.

### Stage 3 — Sequential assault progression

Scope:

- Introduce Wave Director/group accounting.
- Replace continuous drip spawning with assault groups.
- Add inter-assault breaks and clear HUD progression.
- Scale assault composition by round and participant count.
- Preserve boss rounds 5, 10, and 15.
- Add 25% modifier chance and guaranteed modifier rounds.

Acceptance criteria:

- The next assault never begins before the current assault is fully resolved.
- Alive caps and spawn batching do not lose or duplicate group members.
- A stuck or failed spawn cannot permanently deadlock a night.
- The final assault's completion triggers sunrise; a timer does not skip living enemies.
- Modifier selection is deterministic under a seeded test and follows the configured chance/guarantee rules.

### Stage 4 — Base shop redesign

Scope:

- Remove the emerald as the required shop access item.
- Add proximity prompt and offhand-key access.
- Add the four initial categories.
- Add item detail screens and item-specific purchase/sell/upgrade capabilities.
- Separate personal purchases from shared base state.
- Preserve match-only individual cash.

Acceptance criteria:

- Prompt appears only to eligible participants in range during preparation.
- The prompt disappears immediately when the player becomes ineligible or leaves range.
- F opens the shop in the intended context without breaking reload/refill contexts.
- Transactions validate phase, ownership, affordability, inventory capacity, and item eligibility server-side.
- Menu interactions cannot duplicate, move, or bypass purchased items.
- Selling and upgrading cannot create currency/item duplication loops.

### Stage 5 — Perk selection and loadouts

Scope:

- Lobby selection interface for three categories.
- One selected perk per category.
- Profile persistence for selections.
- Match-start snapshot and in-match lock.
- Reconnect preserves the original snapshot.

Acceptance criteria:

- A player can change selections in the lobby.
- A player cannot change selections after joining a match.
- Session effects use the snapshotted selection, not live profile changes.
- A new match loads the player's latest saved lobby selection.

### Stage 6 — Visual identity and polish

Scope:

- Custom hammer model and build-tool feedback.
- Per-variant zombie models and textures.
- Idle, movement, attack, spawn, and death animations as supported.
- Shop HUD glyph and interaction feedback.
- Revive VFX/audio refinement and results presentation polish.

Acceptance criteria:

- Visual models clean up on death, session end, map reset, and plugin disable.
- Death presentation does not leave entities counted as alive.
- Missing/failed model assets degrade safely without breaking gameplay.
- Resource-pack delivery remains automatic through the existing pack integration.

## 15. Explicit non-goals for the initial version

The following are intentionally deferred:

- Multiple concurrent match sessions or a full matchmaking service.
- Persistent currency or a cross-match economy.
- Perk unlock trees, randomized perk rolls, and permanent perk progression.
- A large catalogue of melee weapons or additional weapon families.
- A complex building catalogue with traps and automated defenses.
- Numerous modifier combinations or modifiers that stack.
- Extensive cosmetics, achievements/reward tracks, trading, or player-to-player item exchange.
- Reproducing every Final Stand 2 item, mechanic, or progression system.

These may be revisited after the core game loop has been implemented and playtested.

## 16. Testing strategy

Every stage should include unit tests for pure rules and integration/manual tests on a real Paper test server. Important scenarios include:

1. Fresh join, lobby routing, respawn routing, and invalid/missing hub configuration.
2. Match start, inventory snapshot, teleport, and kit application.
3. Victory, defeat, manual stop, disconnect, reconnect, and server restart.
4. Inventory restoration after normal completion and crash recovery without loss or duplication.
5. One player downed/out while another remains active.
6. Every player OUT while base health remains above zero.
7. Base destroyed while players are standing, downed, or out.
8. Assault completion, inter-assault delay, spawn batching, alive cap, stuck zombie cleanup, and final sunrise.
9. Modifier 25% roll, guaranteed rounds, disabled modifiers, and no consecutive repeats.
10. Shop interaction in/out of range, phase restrictions, overlapping F contexts, stale menus, and invalid transactions.
11. Perk selection, profile persistence, match locking, and reconnect snapshot behavior.
12. Model/animation cleanup across entity death, world reset, session stop, and plugin disable.

Do not consider a stage complete based only on a clean build. The lifecycle and round progression changes in particular need live multiplayer testing, including solo play and a session where all participants become OUT.

---

## 17. Current implementation notes

This document describes the intended direction; the repository currently differs in several important places. These differences are migration work, not reasons to discard the existing foundation.

- Stage 1 is implemented: match phases are LOBBY, DAY, NIGHT and RESULTS (with victory/defeat outcome), a validated dedicated `lobby.*` world routes non-participants on join/respawn, late joins are refused, and normal/stop/leave/recovery restoration returns participants to the lobby with a chat results summary.
- The current match rule still treats zero standing participants as a defeat condition. This conflicts with base-first survival and is Stage 2 work.
- The current zombie system uses a per-second spawn drip from a night composition. This must be replaced by sequential assault accounting.
- The current modifier roll selects a modifier on eligible non-boss nights rather than using a 25% chance, and it skips every fifth round rather than guaranteeing a modifier there.
- The shop has a categorized catalogue with item-detail screens. The Utilities category includes match-scoped deployables (Sentry Gun, Tripmine, Floodlight): they are placed on the ground, capped per type, and removed at sunrise or match end. Utility deployment is separate from the building system; placing a device does not consume or register a build block.
- The current build-piece implementation already has previews and wall/ramp/floor placement; it should be evolved, not rewritten without evidence.
- BetterModel integration, zombie emergence, profile persistence, map definitions, and durable inventory recovery are valuable foundations to preserve.
- `/laststand setup [--reset]` is the one-command bootstrap: it builds the fortified survivor compound in the dedicated lobby world (`LobbyBuilder`), installs the bundled maps, generates their worlds with builds (the default `warehouse` map is generated by `WarehouseGenerator` + `WarehouseBase` from a pure `Blueprint`) and selects `active-map`. Zombies in spawn groups bound to a map `path` follow that fixed waypoint route before attacking the base; the warehouse's `south`, `west` and `east` paths converge into one shared main corridor in front of the defended base.
- Lobby configuration now uses `lobby.*`; a server without a lobby or map world boots into setup mode with only `/laststand setup` available (the plugin stays enabled) instead of disabling, and there is still no fallback to the survival overworld.
- Participant restoration now teleports to the configured lobby on normal completion, stop, leave and crash recovery; the durable backup is removed only after the restore succeeds.

The implementation agent should inspect the current code and tests before making changes, preserve working behavior, and update this document when an approved design decision changes.
