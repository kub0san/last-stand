# PacketEvents integration and presentation notes

Last Stand treats PacketEvents as a hard, required dependency (`plugin.yml` `depend: [BetterModel, packetevents]`).
The server installs PacketEvents 2.15.1 and owns its lifecycle; LastStand never calls `load()`, `init()`
or `terminate()` and never shades the library.

## Current packet surface

| Area | Implementation | Why packets |
| --- | --- | --- |
| Weapon input (flamethrower, Skorpion) | `packet/listener/InputPacketListener` | Observes `USE_ITEM` / `PLAYER_BLOCK_PLACEMENT` to refresh hold-to-fire state. Bukkit has no reliable raw input event. |
| Advancement suppression | `packet/listener/AdvancementPacketListener` | Hides the toast flag on packets without synthetic entries for participants; synthetic and mixed packets pass through unchanged. |
| Advancement toasts | `packet/outbound/AdvancementPacketSender` | Sends a synthetic root `laststand:<id>` definition plus progress as an incremental update so the client shows a real toast. |
| Cleanup | `packet/listener/AdvancementCleanupListener` + sender | Removes synthetic definitions after the toast and on join, so reconnects do not accumulate client state. |

`packet/PacketManager` owns registration and lifecycle: it fails startup when PacketEvents is missing,
its API is unavailable, or it does not recognise the server version, and it unregisters both listeners
if the second registration fails.

## Threading rules

- Listeners run on PacketEvents network threads. They never touch Bukkit entities, inventories, worlds
  or mutable game collections.
- The input callback receives only a `UUID`; `Flamethrower`/`HitscanGun` keep their last-use maps in
  `ConcurrentHashMap`s, and `Game.inMatch` reads a `ConcurrentHashMap.newKeySet()`.
- Advancement packets are rewritten in place and re-encoded by PacketEvents; the filter reads packet
  data and the participant predicate only.
- Synthetic advancement sends happen on the server thread (from `Advancements.record`); cleanup and
  delayed removal are Bukkit scheduler tasks. Sender state is immutable, so it is safe to share.
- `PacketManager` registration cleanup is deterministic: a failure while registering the second listener
  unregisters whatever was registered.

## Advancement packet invariants

- Synthetic advancements are roots: the PacketEvents `Advancement` parent is `null`, and the
  `AdvancementHolder` carries the `laststand:<id>` identifier (the `Advancement` object has no id field).
- Awards are incremental: `reset=false`, `showAdvancements=true`. They never clear the client's
  existing advancement state or definitions.
- The listener only clears the toast flag when a packet has no synthetic entries. Synthetic packets
  pass through untouched, and mixed packets pass through too rather than being silently filtered;
  if mixed packets ever occur, split them deliberately.
- Removal/cleanup packets use `reset=false` and `showAdvancements=false` and only carry ids.

## What stays Bukkit/Adventure/BetterModel

Inventory interactions and GUIs, player lifecycle, game state, world/block management, map restoration,
BossBars, scoreboards, action bars, tab list, resource-pack distribution and model rendering all keep
using their existing higher-level APIs. They already handle the underlying packets, and reimplementing
them would add synchronization and version-compatibility cost for no benefit.

## Should PacketEvents become a centralized per-player presentation layer?

Investigated, and the answer is **not yet**. A single "send this presentation to this player" abstraction
sounds tidy, but the current needs are not uniform:

- Adventure/Bukkit presentation (HUD, BossBars, action bars, tab list, scoreboards, resource pack) is
  already per-player and maintained by those APIs. Routing it through packet wrappers would duplicate
  state and timing logic.
- BetterModel owns entity/model rendering; a second packet-rendering path would compete with it for
  client entity state.
- The only genuine protocol-level need today is synthetic advancement packets, which is narrow,
  version-sensitive and already isolated in `AdvancementPacketSender`.

A centralized presentation layer becomes justified when a concrete feature needs client-specific packet
work that Bukkit/Adventure cannot express — for example custom visual effects tied to weapon/zombie
animation state, per-player view-dependent packets, or protocol work for future Minecraft versions.
Until then the right guardrails are:

1. Keep packet construction in `packet/outbound`, never inside gameplay or HUD classes.
2. Pass immutable data (UUIDs, advancement definitions, text components) across threads; schedule
   Bukkit operations on the server thread.
3. Add a new packet feature only with a stated protocol limitation and a test for its filtering/sending
   rules.
4. Do not abstract a single sender; let `AdvancementPacketSender` remain the only synthetic advancement
   path until a second, unrelated packet feature appears.

## Version sensitivity

Advancement packets are version-sensitive. `AdvancementPacketSender` is isolated behind
`presentation(...)`/`definition(...)` so the 2.15.1 wrapper constructors and component/item mappings
can be adjusted for a new PacketEvents or Minecraft version without touching gameplay code. The
synthetic definitions use the dedicated `laststand` namespace, so the vanilla advancement lockout
(`minecraft` namespace only) does not revoke them.
