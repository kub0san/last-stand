# Zombie variants with BetterModel

Date: 2026-12-24

## Intent

Add custom-looking zombie models and animations to LastStand using BetterModel, with vanilla clients
(resource pack only), while keeping the plugin's existing zombie AI, hitbox, abilities, and spawn logic.

## Goals

- Port the neutral model runtime and BetterModel adapter from `kub0san/shenanigans-core` into LastStand.
- Merge BetterModel's generated pack with the existing static resource pack and serve one required pack.
- Attach a model to a managed zombie, hide the vanilla zombie, play animations, and clean up reliably.
- Spike one model/animations on Paper 26.3 with a real client, then add 2–3 variants if performance holds.

## Non-goals

- No client mods, EMF/ETF, OptiFine, or custom entity IDs.
- No Citizens NPC approach for animated zombies; Citizens is only for future NPC work.
- No direct port of the old `.jem`/OptiFine CEM assets; BetterModel consumes Blockbench `.bbmodel`.
- Not replacing the plugin's custom zombie AI/abilities.

## Constraints

- Paper 26.3, Java 25, BetterModel 3.8.0.
- Plugin is GPL-3.0; BetterModel is MIT. Keep notices/attribution.
- The resource pack is required; pack size/download and client/server performance matter.
- BetterModel renders via display entities: geometry bones cost entities/packets.
- Need cleanup on death/clear/relocate, emergence sync, equipment/name-tag handling, and hitbox alignment.

## Approaches considered

- **BetterModel display-entity models on a zombie base** — chosen: vanilla AI/hitbox, custom visuals,
  no client mods.
- **Citizens NPCs** — rejected for animated zombies; NPC tooling is not a good fit for custom combat AI.
- **True custom entity + client mod** — rejected for vanilla clients.
- **Vanilla entity types/textures/equipment** — simple fallback/limited variety, not the goal.

## Decisions

- Port `core/model` and `core/model/bettermodel` from shenanigans-core to `dev.laststand.model`;
  keep every `kr.toxicity.model.api.*` import inside `...model.bettermodel`.
- Add BetterModel 3.8.0 as a required server plugin with compileOnly API, matching shenanigans-core.
- Merge the BetterModel-generated pack with the static pack; mark the runtime unavailable unless the
  merged pack is served.
- For full-body zombies, rely on BetterModel's default hide option (`EntityHideOption.DEFAULT`
  in 3.8.0, which hides equipment/fire/visibility/glowing) and verify the vanilla zombie is hidden;
  3.8.0 has no `HIDE` constant. Test `follow-mob-invisibility` against the plugin's
  emergence/visibility logic.
- Attach after emergence or at spawn with visibility follow (spike both); close the tracker on death,
  clear, and relocate; track per zombie with a map/scope.
- Start with 2–3 models/animations; use low-bone models for common horde types and detailed models for
  specials/bosses.

## Risks

- The shenanigans runtime is not live-verified there (issue #103); treat it as a strong starting point.
- BetterModel pack merging/metadata and generated-pack layout.
- Model silhouette vs zombie hitbox/equipment/name tags.
- Display-entity entity/packet cost at high zombie counts.

## Tests

- Build and existing unit tests; registry/cleanup tests where practical.
- Live Paper 26.3 test with a real client: attach/hide, animations, emergence, death/clear, no ghost
  models, max zombies/clients, MSPT/client FPS, pack download.
- Re-run the existing G2/G3/G6 gates.

## Left to builder

- Author `.bbmodel` assets/animations and choose the initial type-to-model mapping.
- Run the live spike and tune attachment/hide/cleanup/performance.
- Decide map/scope ownership in `ZombieSpawner` and rollout/feature-flag behavior.