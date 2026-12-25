# Zombie variants with BetterModel — Implementation Plan

> **For agentic workers:** Implement task-by-task. The design spec is
> `docs/superpowers/specs/2026-12-24-zombie-variants-bettermodel-design.md`.

**Goal:** Port shenanigans-core's neutral model runtime and BetterModel 3.8.0 adapter into LastStand,
merge BetterModel's generated pack with the static pack, attach models to managed zombies with cleanup,
and spike one zombie model/animations on Paper 26.3.

**Architecture:** Keep all `kr.toxicity.model.api.*` use inside `dev.laststand.model.bettermodel`.
Gameplay sees `ModelManager`/`ModelInstance`/`ModelProvider`. BetterModel is a required server plugin
with a compileOnly API. The merged resource pack is the static LastStand pack plus BetterModel's
generated pack; the model runtime is unavailable unless that merged pack is served.

**Tech Stack:** Java 25, Paper 26.3, Gradle, BetterModel 3.8.0, JUnit 5, Blockbench `.bbmodel`.

**Spec:** `docs/superpowers/specs/2026-12-24-zombie-variants-bettermodel-design.md`

## Global Constraints

- Paper 26.3 / Java 25; BetterModel 3.8.0; no client mods or EMF/ETF.
- Plugin GPL-3.0; BetterModel MIT; preserve notices/attribution.
- BetterModel imports isolated in `dev.laststand.model.bettermodel`; gameplay uses only neutral APIs.
- Resource pack stays required; model runtime must fail closed when the pack cannot be served.
- Every model instance is `AutoCloseable`; cleanup on death/clear/relocate is mandatory.

## Review Focus

1. Model runtime unavailable / pack build failure: spawn/attach must fail closed rather than create invisible models.
2. BetterModel missing/not enabled: plugin should not crash; model registry empty and runtime unavailable.
3. Zombie death/clear/relocate before model attach: no leaked tracker or ghost display entities.
4. Emergence visibility: model must not show while the zombie is buried/invisible, and must appear with the revealed zombie.
5. Hitbox/scale mismatch: hits/collisions follow the base zombie; model silhouette differences are noted and tuned.

---

### Task 1: Add BetterModel dependency and plugin wiring

**Files:**
- Modify: `build.gradle.kts`
- Modify: `src/main/resources/plugin.yml`
- Create: `src/main/java/dev/laststand/model/...` (runtime classes, Task 2)

**Interfaces:**
- Consumes: Nothing.
- Produces: BetterModel API on compile/test classpath; plugin load dependency on `BetterModel`.

- [ ] **Step 1: Add the dependency**
  - Add `compileOnly("io.github.toxicity188:bettermodel-bukkit-api:3.8.0")`.
  - Add `testRuntimeOnly("io.github.toxicity188:bettermodel-bukkit-api:3.8.0")`.
  - Keep it compileOnly/runtime-provided; never shade it.
- [ ] **Step 2: Add the plugin dependency**
  - Add `BetterModel` to `plugin.yml` dependencies as required (`depend: [BetterModel]`).
  - If runtime classloading shows the API is not visible, migrate the descriptor to `paper-plugin.yml`
    with a `BetterModel` server dependency (`load: BEFORE`, `required: true`, `join-classpath: true`)
    and port the existing command/permission metadata.
- [ ] **Step 3: Compile**
  - Run `./gradlew compileJava` (Windows: `.\gradlew.bat compileJava`).
  - Expected: compiles against the BetterModel API.

### Task 2: Port the neutral model runtime and BetterModel adapter

**Files:**
- Create: `src/main/java/dev/laststand/model/ModelId.java`
- Create: `src/main/java/dev/laststand/model/ModelDefinition.java`
- Create: `src/main/java/dev/laststand/model/ModelRegistry.java`
- Create: `src/main/java/dev/laststand/model/ModelProvider.java`
- Create: `src/main/java/dev/laststand/model/ModelInstance.java`
- Create: `src/main/java/dev/laststand/model/ModelScope.java`
- Create: `src/main/java/dev/laststand/model/ModelManager.java`
- Create: `src/main/java/dev/laststand/model/bettermodel/BetterModelProvider.java`
- Create: `src/main/java/dev/laststand/model/bettermodel/BetterModelInstance.java`
- Create: `src/main/java/dev/laststand/model/bettermodel/BetterModelBootstrap.java`
- Create: `src/main/java/dev/laststand/model/bettermodel/BetterModelAssetLoader.java`
- Create: `src/main/java/dev/laststand/model/ModelVisuals.java` (failure-tolerant helpers)
- Test: `src/test/java/dev/laststand/model/ModelIdTest.java`,
  `ModelRegistryTest.java`, `ModelScopeTest.java`, `BetterModelAssetLoaderTest.java`,
  `ModelManagerTest.java` (fake provider)

**Interfaces:**
- Consumes: BetterModel API, Bukkit `Entity`/`Location`, `JavaPlugin`.
- Produces: `ModelManager.spawn/attach/shutdown`, `ModelInstance` animation/move/scale/facing/close,
  `ModelScope` ownership, `ModelRegistry` namespaced IDs and animation names.
- Port the shenanigans implementations with package `dev.laststand.model`; change only package/imports
  and the singleton bootstrap used by `ModelVisuals`.
- `BetterModelBootstrap.safeReloadAndLoad` must return `LoadResult(packDirectory, registry)` and never
  throw; missing BetterModel yields an empty registry and no pack directory.
- `BetterModelAssetLoader` extracts bundled `models/<namespace>/<value>.bbmodel` files into
  `plugin.getDataFolder()/models/...` without overwriting; discovers/sorts assets and rejects duplicate
  IDs/flattened names.
- `ModelVisuals` mirrors shenanigans' helpers: `spawn`, `attach`, `add`, `loop`, `once`, `move`, `scale`,
  `face`, `close`, with rate-limited logging and null/false on failure.

- [ ] **Step 1: Write failing tests for pure runtime classes**
  - `ModelIdTest`: valid `laststand:zombie`; lowercases; rejects blank/invalid chars; flatten
    `laststand_zombie`.
  - `ModelRegistryTest`: duplicate ID and duplicate flattened name rejected; definitions immutable.
  - `ModelScopeTest`: close closes instances; add-after-close closes the new instance and throws;
    scoped close deregisters.
  - `BetterModelAssetLoaderTest`: temp tree with two `.bbmodel` files; discovery sorted; duplicate
    flat name rejected; bundled extraction does not overwrite.
  - `ModelManagerTest`: fake provider returns a fake instance; spawn/attach track; close deregisters;
    runtime unavailable rejects; shutdown closes all and is idempotent.
- [ ] **Step 2: Run tests to verify they fail**
  - Run `./gradlew test --tests 'dev.laststand.model.*'`.
  - Expected: compilation failures because the classes do not exist.
- [ ] **Step 3: Implement the runtime/adapter**
  - Copy/adapt the shenanigans implementations. Keep BetterModel imports only in
    `...model.bettermodel`.
  - Implement `BetterModelProvider` with `BukkitAdapter.adapt(Location/Entity)` and `renderer.create(...)`.
  - Implement `BetterModelInstance` with `Tracker` wrapper, `animate`/`animate(..., DEFAULT_WITH_PLAY_ONCE)`,
    `DummyTracker` move/scale/rotation, idempotent `close`.
  - Implement `BetterModelBootstrap` asset injection via `ModelAssetsEvent`, reload, registry from
    `renderer.animations().keySet()`, and `safeReloadAndLoad` fail-closed.
  - Implement `ModelVisuals` with the plugin's `ModelManager` (adapt the singleton to LastStand).
- [ ] **Step 4: Run tests and verify they pass**
  - Run `./gradlew test --tests 'dev.laststand.model.*'`.
  - Expected: all new tests pass; full `./gradlew test` still passes.
- [ ] **Step 5: Commit**
  - `git add ... && git commit -m "feat(model): add BetterModel runtime and adapter"`

### Task 3: Merge BetterModel's generated pack and wire model availability

**Files:**
- Modify: `src/main/java/dev/laststand/pack/PackBootstrap.java`
- Modify: `src/main/java/dev/laststand/pack/PackManager.java` (if needed for enable result)
- Modify: `src/main/java/dev/laststand/LastStandPlugin.java`
- Test: `src/test/java/dev/laststand/pack/PackBootstrapTest.java` (or a focused bootstrap test)

**Interfaces:**
- Consumes: `BetterModelBootstrap.LoadResult`, `PackSource`, `PackBuilder`, `PackArtifact`, `ModelManager`.
- Produces: `PackBootstrap.Result(PackArtifact artifact, ModelManager modelManager)`; plugin holds the
  manager and calls `setRuntimeAvailable(pack.enable())`; `onDisable` shuts it down.

- [ ] **Step 1: Write a failing bootstrap test**
  - Test that a fake/static BetterModel pack directory is merged into the artifact and that a failed
    BetterModel load yields a static-only artifact with `modelManager` runtime unavailable.
  - If full bootstrap needs a live plugin, test the pure merge helper instead and leave live wiring
    to the spike.
- [ ] **Step 2: Run test to verify it fails**
  - Expected: missing result/API or pack not merged.
- [ ] **Step 3: Implement**
  - Adapt shenanigans `ResourcePackBootstrap`: load BetterModel first; read static
    `laststand-resource-pack.zip`; add BetterModel pack source if present (directory or zip);
    build merged artifact; construct `ModelManager(registry, new BetterModelProvider(registry), artifact != null)`.
  - If static pack read/merge fails, return null artifact and an unavailable manager; never abort enable.
  - In `LastStandPlugin.onEnable`, keep the `ModelManager`, create `PackManager`, then after
    `pack.enable()` call `modelManager.setRuntimeAvailable(pack.enabled())`; on disable,
    `zombies.clear()` before/after model shutdown as appropriate, then `modelManager.shutdown()`.
  - Ensure `PackBootstrap.init` never throws; pack distribution failure logs and disables pack only.
- [ ] **Step 4: Run tests/build**
  - Run `./gradlew test` and `./gradlew build`.
  - Expected: build passes; pack tests pass; no BetterModel classes outside the adapter package.
- [ ] **Step 5: Commit**
  - `git add ... && git commit -m "feat(pack): merge BetterModel pack and model runtime"`

### Task 4: Add a minimal zombie model and texture

**Files:**
- Create: `src/main/resources/models/laststand/zombie.bbmodel`
- Create: generated texture asset/embed used by the model
- Modify: `BetterModelAssetLoader.BUNDLED` (or equivalent) to include the new model
- Test: asset loader test picks up `laststand:zombie`

**Interfaces:**
- Consumes: BetterModel `.bbmodel` format; model ID `laststand:zombie` -> BetterModel name
  `laststand_zombie`.
- Produces: a loadable zombie model with at least `idle` (and optionally `walk`/`attack`) animations.

- [ ] **Step 1: Author a simple blocky zombie model**
  - Use cubes for head, body, arms, legs; a simple 64x64 texture (green skin/gray shirt/blue pants)
    embedded as base64 or referenced from the model folder.
  - Include `idle` (loop) with subtle head/arm/leg motion; optionally `walk`.
  - Keep geometry low-bone/simple for horde performance.
- [ ] **Step 2: Register it**
  - Add the model to the bundled list and ensure discovery yields `laststand:zombie`.
- [ ] **Step 3: Verify asset discovery**
  - Run `./gradlew test --tests 'dev.laststand.model.BetterModelAssetLoaderTest'`.
  - Expected: model discovered, animation names recorded after a real BetterModel reload in the spike.
- [ ] **Step 4: Commit**
  - `git add ... && git commit -m "feat(models): add zombie model asset"`

### Task 5: Attach models to managed zombies with cleanup

**Files:**
- Modify: `src/main/java/dev/laststand/zombie/ZombieSpawner.java`
- Modify: `src/main/java/dev/laststand/zombie/ZombieType.java` (optional model map)
- Modify: `src/main/resources/config.yml` (optional `zombies.model`/`zombies.model-enabled`)
- Test: focused unit test for cleanup helper if feasible; live spike otherwise

**Interfaces:**
- Consumes: `ModelManager`/`ModelVisuals`, `ZombieType`, `ZombieSpawner` maps.
- Produces: per-zombie `ModelInstance` tracking; attach after emergence; close on death/clear/relocate/invalid prune.

- [ ] **Step 1: Add a single cleanup path**
  - Add `Map<UUID, ModelInstance> models` (or scope) and `detach(Zombie z)` that removes from
    `alive`/`types`/`emerging` as appropriate and closes the model.
  - Call it from `onDeath`, `clear`, invalid prune in `alive()`, and `forget`; keep existing behavior.
- [ ] **Step 2: Attach after emergence**
  - In `finish`, after the zombie is visible and its goal is added, resolve the model id for the type
    and call `ModelVisuals.attach(id, zombie)`. On failure, leave the vanilla zombie visible and log once.
  - Store the `ModelInstance`; play `idle` loop (and any configured animation).
  - Do not attach during `emerging` unless the visibility spike proves it is safe.
- [ ] **Step 3: Type mapping/config**
  - Start with one model for all managed zombies; add a `ZombieType` map later for variants.
  - Add config `zombies.model-enabled` (default true) and `zombies.model` (default `laststand:zombie`)
    only if it does not overcomplicate the first spike; otherwise hardcode the spike mapping.
- [ ] **Step 4: Cleanup and lifecycle**
  - Ensure `clear()` closes all models; death/clear/relocate paths do not leak; plugin disable shuts
    down `ModelManager`.
- [ ] **Step 5: Build/unit test**
  - Run `./gradlew test` and `./gradlew build`.
  - Expected: compile/test pass; no leaked model tracks in unit tests if added.
- [ ] **Step 6: Commit**
  - `git add ... && git commit -m "feat(zombies): attach BetterModel models with cleanup"`

### Task 6: Live Paper 26.3 spike and verification

**Files:**
- No source changes unless the spike exposes a bug.
- Test artifacts/logs under `test-results/` as appropriate.

**Interfaces:**
- Consumes: built plugin, BetterModel 3.8.0, resource pack, real Paper 26.3 client.
- Produces: evidence that models appear, hide the vanilla zombie, animate, emerge cleanly, clean up,
  and performance is acceptable.

- [ ] **Step 1: Read `C:\Projects\GLOBAL_TEST_SERVER.md` and use the owned mctest/Craftwire setup.**
- [ ] **Step 2: Build the plugin and package BetterModel 3.8.0 + plugin on the test server.**
- [ ] **Step 3: Spawn a zombie and verify**
  - Custom model visible, vanilla zombie hidden, idle animation plays, no missing textures/errors.
- [ ] **Step 4: Verify lifecycle**
  - Death, `/laststand stop`, clear, relocate, chunk unload/reload: no ghost models/duplicate trackers.
  - Emergence: model not visible while buried; appears when revealed.
- [ ] **Step 5: Performance/load**
  - Max zombies/4 clients if practical; check client FPS, server MSPT, entity/packet load; note
    display-entity/bone cost and tune model complexity if needed.
- [ ] **Step 6: Fix or record**
  - Fix blocking issues; otherwise record results and the remaining variant/art work.
- [ ] **Step 7: Commit/final report**
  - `git commit` any fixes; report exact evidence and remaining risks.

---

## Execution Notes

- Prefer the shenanigans implementations as the reference; do not rewrite the runtime from scratch.
- If BetterModel 3.8.0 API differs from the shenanigans code, adapt to the installed API and record why.
- Keep the first spike small: one model, one animation type, all managed zombies. Variant mappings come
  after the live spike proves attachment/hide/cleanup/performance.
- Do not claim live verification unless it was performed on the owned test server with a real client.