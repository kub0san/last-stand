# PacketEvents integration and presentation notes

Last Stand treats PacketEvents as a hard, required dependency (`plugin.yml` `depend: [BetterModel, packetevents]`).
The server installs PacketEvents 2.15.1 and owns its lifecycle; LastStand never calls `load()`, `init()`
or `terminate()` and never shades the library.

## Current packet surface

| Area | Implementation | Why packets |
| --- | --- | --- |
| Weapon input (flamethrower, Skorpion) | `packet/listener/InputPacketListener` | Observes `USE_ITEM` / `PLAYER_BLOCK_PLACEMENT` to refresh hold-to-fire state. Bukkit has no reliable raw input event. |
| Advancement suppression | `packet/listener/AdvancementPacketListener` | Hides the toast flag on packets without synthetic entries for participants; synthetic-only packets pass untouched, mixed packets pass through with a FINE diagnostic. |
| Advancement toasts | `packet/outbound/AdvancementPacketSender` | Sends a synthetic root `laststand:<id>` definition plus progress as an incremental update, with an icon built for the recipient's client version, so the client shows a real toast. |
| Cleanup | `packet/listener/AdvancementCleanupListener` + sender | Removes synthetic definitions after the toast and on join, so reconnects do not accumulate client state. |

`packet/PacketManager` owns registration and lifecycle: it fails startup when PacketEvents is missing,
its API is unavailable, or it does not recognise the server version. Registration state is tracked per
listener; failed removals stay flagged and are retried on a later cleanup, and both listeners are
still attempted when one removal fails. Cleanup failures are logged with the listener identity and
full exception. Registration rollback covers `RuntimeException` and `LinkageError` and attempts both
listeners independently. `onDisable` makes a bounded second unregister attempt; if a removal still
fails, the listener remains flagged and logged, with no further automatic retry (see below).

### Shutdown retry semantics

- `unregister()` is idempotent per listener and retries any listener still flagged as registered.
- `LastStandPlugin.onDisable()` calls it twice: a bounded second attempt for a genuinely failed removal.
- If both attempts fail, the listener remains flagged and the failure is logged. There is no further
  automatic retry (no asynchronous cleanup); a later explicit `unregister()` on the same manager would retry.

## Threading rules

- Listeners run on PacketEvents network threads. They never touch Bukkit entities, inventories, worlds
  or mutable game collections.
- The input callback receives only a `UUID`; `Flamethrower`/`HitscanGun` keep their last-use maps in
  `ConcurrentHashMap`s, and `Game.inMatch` reads a `ConcurrentHashMap.newKeySet()`.
- Advancement packets are inspected and, only when a packet has no synthetic entry, have their toast
  flag cleared and are re-encoded by PacketEvents; the filter reads packet data and the participant
  predicate only.
- Synthetic advancement sends happen on the server thread (from `Advancements.record`); cleanup and
  delayed removal are Bukkit scheduler tasks, and removal is only scheduled after a successful
  submission (PacketEvents accepted the packet; delivery/rendering is not confirmed).
  Sender state is immutable, so it is safe to share.
- `PacketManager` lifecycle is deterministic: registration tracks each listener, rollback unregisters
  both listeners independently on failure, and a failed removal stays flagged with a warning log.
  `onDisable` makes a bounded second unregister attempt; if that also fails, there is no further
  automatic retry (documented under “Shutdown retry semantics”).

## Advancement packet invariants

- Synthetic advancements are roots: the PacketEvents `Advancement` parent is `null`, and the
  `AdvancementHolder` carries the `laststand:<id>` identifier (the `Advancement` object has no id field).
- Awards are incremental: `reset=false`, `showAdvancements=true`. They never clear the client's
  existing advancement state or definitions.
- The listener only clears the toast flag when a packet has no synthetic entries. Synthetic packets
  pass through untouched; mixed packets pass through too (with a FINE diagnostic) rather than being
  silently filtered, because rewriting them would discard unrelated entries. If mixed packets become
  common, split them deliberately.
- Awards are sent only after a successful submission; if the send fails, no cleanup is scheduled
  because no definition was delivered.
- Removal/cleanup packets use `reset=false` and `showAdvancements=false` and only carry ids. Cleanup
  covers the current catalog; if ids are ever retired, version the namespace or track sent ids.
- Advancement icons are built per recipient with `PlayerManager.getClientVersion(player)`, falling
  back to the server version when the recipient version is unknown (see below).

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

## Item icon version compatibility

Inspected PacketEvents 2.15.1:

- `ItemStack.Builder` defaults its version to the server's client version
  (`ServerVersion.toClientVersion()`); the previous code overrode that with
  `ClientVersion.getLatest()`, which is `V_26_4`, for every recipient.
- `ItemStackSerialization.writeModern` writes the item type and component map using the packet's
  server version; the builder's version feeds the default component map assembled for that version.
- The server is Paper 26.3. PacketEvents 2.15.1 supports 26.3/26.4, so recipients can be 26.3 or
  26.4; building every icon with 26.4 was not appropriate for 26.3 clients.

The sender now resolves the recipient version with `PlayerManager.getClientVersion(player)` and
falls back to the server version (26.3) when it is `UNKNOWN`/null. `resolveIconVersion` is pure and
unit-tested; `getLatest()` remains only a last-resort fallback when even the server version is
unavailable (not reachable for supported servers).

Supported matrix: Paper 26.3 server, PacketEvents 2.15.1, clients 26.3/26.4. Per-recipient
construction covers both. Remaining limitation: unit tests verify version selection, not serialization
or rendering; a live Paper 26.3 and 26.4 client test is still required for icon rendering and
advancement-screen behavior.

## Version sensitivity

Advancement packets are version-sensitive. `AdvancementPacketSender` is isolated behind
`presentation(...)`/`definition(...)` so the 2.15.1 wrapper constructors and component/item mappings
can be adjusted for a new PacketEvents or Minecraft version without touching gameplay code. The
synthetic definitions use the dedicated `laststand` namespace, so the vanilla advancement lockout
(`minecraft` namespace only) does not revoke them.
