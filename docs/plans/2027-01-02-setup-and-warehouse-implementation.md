# `/laststand setup` + Warehouse Map Implementation Plan

> **For agent:** Execute task-by-task in order. Every task ends with a green test run and a commit.

**Goal:** One command (`/laststand setup`) bootstraps the whole game mode — lobby world + built lobby, bundled Warehouse map with generated builds, config — and zombies follow a fixed waypoint path in the Warehouse.

**Architecture:** Pure logic goes in `dev.laststand.core` (`PathRoute`, `SetupPlanner`), map schema/generators in `dev.laststand.map` (`MapPath`, `WarehouseGenerator`, `MapStarter`), provisioning/orchestration in new `dev.laststand.setup` (`LobbyBuilder`, `LobbyProvisioner`, `SetupService`, `SetupReport`), zombie integration in `dev.laststand.zombie`, command/boot wiring in `dev.laststand.command` and `LastStandPlugin`.

**Tech Stack:** Java 25, Paper API 26.3, Gradle 9.9.4, JUnit 6 (`org.junit.jupiter`). Worktree: `C:/Projects/last-stand/.worktrees/setup-warehouse`, branch `feature/setup-warehouse`.

**Design doc:** `docs/plans/2027-01-02-setup-and-warehouse-design.md`

**Commands (run from the worktree root, Git Bash):**
- Single test: `./gradlew.bat test --tests "dev.laststand.core.PathRouteTest" --console=plain`
- Full build gate: `./gradlew.bat build --console=plain`
- IT compile check: `./gradlew.bat compileIntegrationTestJava --console=plain`

**Note on conventions:** Java sources are UTF-8. Never edit files under `build/` or `run/`. Every commit message uses conventional prefixes (`feat:`, `test:`, `docs:`, `refactor:`).

---

## Task 1: Pure waypoint route logic (`PathRoute`)

**Files:**
- Create: `src/main/java/dev/laststand/core/PathRoute.java`
- Create: `src/test/java/dev/laststand/core/PathRouteTest.java`

**Step 1: Write the failing test**

```java
package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class PathRouteTest {
    private static final BlockPos A = new BlockPos(0, 100, 10);
    private static final BlockPos B = new BlockPos(0, 100, 0);
    private static final BlockPos C = new BlockPos(0, 102, -10);

    @Test
    void startsAtTheFirstWaypoint() {
        PathRoute route = new PathRoute(List.of(A, B, C), 2.0);
        assertEquals(A, route.current());
        assertEquals(0, route.index());
        assertFalse(route.finished());
        assertEquals(3, route.size());
    }

    @Test
    void staysOnTheWaypointUntilTheZombieIsCloseEnough() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        assertFalse(route.update(0.5, 100, 15));   // 5 blocks away
        assertEquals(A, route.current());
        assertFalse(route.update(0.5, 100, 13.0)); // 2.5 blocks from waypoint center, outside 2.0
        assertEquals(A, route.current());
    }

    @Test
    void advancesWhenTheZombieReachesTheWaypoint() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        assertTrue(route.update(0.5, 100, 8.5)); // 1.5 blocks from A
        assertEquals(B, route.current());
        assertEquals(1, route.index());
        assertFalse(route.finished());
    }

    @Test
    void advancesThroughSeveralCloseWaypointsInOneUpdate() {
        PathRoute route = new PathRoute(List.of(A, new BlockPos(0, 100, 9), B), 2.0);
        assertTrue(route.update(0.5, 100, 10.5));
        assertEquals(B, route.current());
        assertEquals(2, route.index());
    }

    @Test
    void finishesAfterTheLastWaypointAndStaysFinished() {
        PathRoute route = new PathRoute(List.of(A, B), 2.0);
        route.update(0.5, 100, 10.5);
        assertTrue(route.update(0.5, 100, 0.5));
        assertTrue(route.finished());
        assertEquals(2, route.index());
        assertEquals(B, route.current());
        assertFalse(route.update(0.5, 100, 0.5));
    }

    @Test
    void radiusUsesThreeDimensions() {
        PathRoute route = new PathRoute(List.of(C), 2.0);
        assertFalse(route.update(0.5, 104.5, -9.5)); // 2.5 blocks above C: outside
        assertTrue(route.update(0.5, 103, -9.5));    // 1 block above: inside
        assertTrue(route.finished());
    }

    @Test
    void rejectsEmptyRoutesAndNonPositiveRadius() {
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(), 2.0));
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(A), 0));
        assertThrows(IllegalArgumentException.class, () -> new PathRoute(List.of(A), Double.NaN));
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew.bat test --tests "dev.laststand.core.PathRouteTest" --console=plain`
Expected: FAIL — compilation error, `PathRoute` does not exist.

**Step 3: Write minimal implementation**

```java
package dev.laststand.core;

import java.util.List;

/**
 * Ordered waypoint route followed by zombies whose spawn group is bound to a map path.
 * Pure logic: holds the current waypoint index and advances when the zombie comes within the
 * advance radius. Once finished the zombie resumes its normal core behaviour.
 */
public final class PathRoute {
    private final List<BlockPos> waypoints;
    private final double advanceRadius;
    private int index;

    public PathRoute(List<BlockPos> waypoints, double advanceRadius) {
        if (waypoints == null || waypoints.isEmpty()) {
            throw new IllegalArgumentException("path needs at least one waypoint");
        }
        if (!(advanceRadius > 0) || !Double.isFinite(advanceRadius)) {
            throw new IllegalArgumentException("advance radius must be positive");
        }
        this.waypoints = List.copyOf(waypoints);
        this.advanceRadius = advanceRadius;
    }

    /** The waypoint the zombie is currently heading for (the last one once finished). */
    public BlockPos current() {
        return waypoints.get(Math.min(index, waypoints.size() - 1));
    }

    /** True once every waypoint has been reached. */
    public boolean finished() { return index >= waypoints.size(); }

    /** Index of the current waypoint; equals {@link #size()} when finished. */
    public int index() { return Math.min(index, waypoints.size()); }

    public int size() { return waypoints.size(); }

    public double advanceRadius() { return advanceRadius; }

    /**
     * Advances past every waypoint the given position is within the advance radius of.
     *
     * @return true when the current waypoint changed
     */
    public boolean update(double x, double y, double z) {
        boolean moved = false;
        while (!finished()) {
            BlockPos wp = current();
            double dx = wp.x() + 0.5 - x;
            double dy = wp.y() - y;
            double dz = wp.z() + 0.5 - z;
            if (dx * dx + dy * dy + dz * dz > advanceRadius * advanceRadius) break;
            index++;
            moved = true;
        }
        return moved;
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew.bat test --tests "dev.laststand.core.PathRouteTest" --console=plain`
Expected: PASS (7 tests).

**Step 5: Commit**

```bash
git add src/main/java/dev/laststand/core/PathRoute.java src/test/java/dev/laststand/core/PathRouteTest.java
git commit -m "feat: add pure PathRoute waypoint logic"
```

---

## Task 2: Map schema — `paths:`, spawn-group `path:`, `structure:`

**Files:**
- Create: `src/main/java/dev/laststand/map/MapPath.java`
- Create: `src/main/java/dev/laststand/map/MapStructures.java`
- Modify: `src/main/java/dev/laststand/map/SpawnGroup.java`
- Modify: `src/main/java/dev/laststand/map/MapDefinition.java`
- Test: `src/test/java/dev/laststand/map/MapPathTest.java`

**Step 1: Write the failing test**

> Implementation note: plain JUnit has no Bukkit server registry, so `MapDefinition.load` cannot run end-to-end
> (`Material.isSolid()` needs `Registry`). The test parses YAML through the package-private `readPaths`,
> `readSpawnGroups`, `readStructure` and `validatePathBindings` helpers instead of `MapDefinition.load`.

```java
package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MapPathTest {
    private static final String BASE = """
            schema: 1
            id: pathmap
            world:
              name: laststand_pathmap
            bounds:
              - min: [0, 90, 0]
                max: [20, 120, 40]
            objectives:
              core:
                at: [10, 100, 2]
            player-spawns:
              locations:
                - at: [10, 100, 5]
            build:
              materials:
                STONE: 10
              max-height: 110
            """;

    @TempDir
    Path dir;

    private MapDefinition load(String extra) throws Exception {
        Path mapDir = dir.resolve("pathmap");
        Files.createDirectories(mapDir);
        Path file = mapDir.resolve("map.yml");
        Files.writeString(file, BASE + extra, StandardCharsets.UTF_8);
        return MapDefinition.load(file.toFile());
    }

    @Test
    void parsesPathsAndBindsSpawnGroups() throws Exception {
        MapDefinition def = load("""
                paths:
                  - id: main
                    advance-radius: 2.5
                    waypoints:
                      - [10, 100, 30]
                      - [10, 100, 10]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                    radius: 2
                    path: main
                """);
        assertEquals(1, def.paths().size());
        MapPath path = def.path("MAIN");
        assertNotNull(path);
        assertEquals("main", path.id());
        assertEquals(2.5, path.advanceRadius());
        assertEquals(List.of(new BlockPos(10, 100, 30), new BlockPos(10, 100, 10)), path.waypoints());
        assertEquals("main", def.spawnGroups().get(0).path());
    }

    @Test
    void defaultsAdvanceRadiusWhenOmitted() throws Exception {
        MapDefinition def = load("""
                paths:
                  - id: main
                    waypoints:
                      - [10, 100, 30]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """);
        assertEquals(2.0, def.path("main").advanceRadius());
    }

    @Test
    void spawnGroupWithoutPathKeepsEmptyBinding() throws Exception {
        MapDefinition def = load("""
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """);
        assertEquals("", def.spawnGroups().get(0).path());
        assertNull(def.path("main"));
    }

    @Test
    void rejectsUnknownPathReference() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> load("""
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                    path: missing
                """));
        assertTrue(e.getMessage().contains("unknown path 'missing'"), e.getMessage());
    }

    @Test
    void rejectsDuplicatePathIds() {
        assertThrows(IllegalArgumentException.class, () -> load("""
                paths:
                  - id: main
                    waypoints: [[10, 100, 30]]
                  - id: MAIN
                    waypoints: [[10, 100, 20]]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """));
    }

    @Test
    void rejectsWaypointOutsideBounds() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> load("""
                paths:
                  - id: main
                    waypoints: [[10, 100, 50]]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """));
        assertTrue(e.getMessage().contains("outside bounds"), e.getMessage());
    }

    @Test
    void rejectsPathWithoutWaypoints() {
        assertThrows(IllegalArgumentException.class, () -> load("""
                paths:
                  - id: main
                    waypoints: []
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """));
    }

    @Test
    void rejectsNonPositiveAdvanceRadius() {
        assertThrows(IllegalArgumentException.class, () -> load("""
                paths:
                  - id: main
                    advance-radius: 0
                    waypoints: [[10, 100, 30]]
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """));
    }

    @Test
    void acceptsKnownStructureAndRejectsUnknown() throws Exception {
        MapDefinition def = load("""
                structure: warehouse
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """);
        assertEquals("warehouse", def.structure());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> load("""
                structure: castle
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """));
        assertTrue(e.getMessage().contains("unknown structure 'castle'"), e.getMessage());
    }

    @Test
    void absentStructureIsNull() throws Exception {
        MapDefinition def = load("""
                spawn-groups:
                  - id: gate
                    locations: [[10, 100, 32]]
                """);
        assertNull(def.structure());
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew.bat test --tests "dev.laststand.map.MapPathTest" --console=plain`
Expected: FAIL — compilation errors (`MapPath`, `MapStructures`, `def.paths()`, `SpawnGroup.path()` missing).

**Step 3: Create `MapPath.java`**

```java
package dev.laststand.map;

import dev.laststand.core.BlockPos;
import java.util.List;

/** One named zombie route from a spawn group toward the base. */
public record MapPath(String id, List<BlockPos> waypoints, double advanceRadius) {
    public MapPath {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("path id is required");
        if (waypoints == null || waypoints.isEmpty()) {
            throw new IllegalArgumentException("path " + id + " needs at least one waypoint");
        }
        if (!(advanceRadius > 0) || !Double.isFinite(advanceRadius)) {
            throw new IllegalArgumentException("path " + id + " advance radius must be positive");
        }
        waypoints = List.copyOf(waypoints);
    }
}
```

**Step 4: Create `MapStructures.java`**

```java
package dev.laststand.map;

import java.util.List;

/** Names of the built-in map structures a generated world can be populated with. */
public final class MapStructures {
    /** Large roofed warehouse hall: south gate, central aisle, shelving rows, raised base platform. */
    public static final String WAREHOUSE = "warehouse";
    public static final List<String> ALL = List.of(WAREHOUSE);

    private MapStructures() {}

    public static boolean known(String name) {
        return canonical(name) != null;
    }

    /** Canonical structure id for a name (case-insensitive), or null when unknown. */
    public static String canonical(String name) {
        if (name == null) return null;
        for (String id : ALL) if (id.equalsIgnoreCase(name.trim())) return id;
        return null;
    }
}
```

**Step 5: Modify `SpawnGroup.java` — add the `path` component**

Change the record header to append `String path` after `int maxAlive`, and update constructors:

```java
public record SpawnGroup(
        String id,
        List<BlockPos> locations,
        int radius,
        int weight,
        boolean noBuildPad,
        int fromNight,
        int toNight,
        Set<String> zombieTypes,
        Set<String> modifiers,
        int headroom,
        int maxRise,
        int maxDrop,
        int tolerance,
        int minPlayers,
        int maxPlayers,
        int maxAlive,
        String path
) {
    public SpawnGroup {
        locations = List.copyOf(locations);
        zombieTypes = zombieTypes == null ? Set.of() : Set.copyOf(zombieTypes);
        modifiers = modifiers == null ? Set.of() : Set.copyOf(modifiers);
        path = path == null ? "" : path.trim();
        minPlayers = minPlayers < 0 ? 0 : minPlayers;
        maxPlayers = maxPlayers < 0 ? Integer.MAX_VALUE : maxPlayers;
        maxAlive = maxAlive < 0 ? Integer.MAX_VALUE : maxAlive;
        // ... keep every existing validation check unchanged ...
    }

    /** Convenience constructor without a path binding. */
    public SpawnGroup(String id, List<BlockPos> locations, int radius, int weight, boolean noBuildPad,
                      int fromNight, int toNight, Set<String> zombieTypes, Set<String> modifiers,
                      int headroom, int maxRise, int maxDrop, int tolerance,
                      int minPlayers, int maxPlayers, int maxAlive) {
        this(id, locations, radius, weight, noBuildPad, fromNight, toNight, zombieTypes, modifiers,
                headroom, maxRise, maxDrop, tolerance, minPlayers, maxPlayers, maxAlive, "");
    }

    /** Convenience constructor with no player-count, cap or path restrictions. */
    public SpawnGroup(String id, List<BlockPos> locations, int radius, int weight, boolean noBuildPad,
                      int fromNight, int toNight, Set<String> zombieTypes, Set<String> modifiers,
                      int headroom, int maxRise, int maxDrop, int tolerance) {
        this(id, locations, radius, weight, noBuildPad, fromNight, toNight, zombieTypes, modifiers,
                headroom, maxRise, maxDrop, tolerance, 0, Integer.MAX_VALUE, Integer.MAX_VALUE, "");
    }
```
Keep the existing `eligible(...)` and `active(...)` methods unchanged.

**Step 6: Modify `MapDefinition.java`**

6a. Add fields after `private final List<Objective> objectives;`:

```java
    private final List<MapPath> paths;
    private final String structure;
```

6b. Turn the existing 24-arg constructor into a delegating overload and add the new canonical constructor. Replace the existing constructor body (the one starting `public MapDefinition(String id, ... List<PieceRules.Piece> buildPieces, List<Objective> objectives) {`) with:

```java
    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface,
                         List<PlayerSpawn> playerSpawns, PlayerSpawnStrategy playerSpawnStrategy,
                         List<MapRegion> regions, MapBase base, List<MapObject> objects,
                         MapEnvironment environment, List<PieceRules.Piece> buildPieces,
                         List<Objective> objectives) {
        this(id, displayName, worldName, bounds, core, coreReach, playerSpawn, playerYaw, spawnGroups, noBuild,
                buildMaterials, maxHeight, sourceFile, ammoBox, ammoBoxYaw, playerSurface, playerSpawns,
                playerSpawnStrategy, regions, base, objects, environment, buildPieces, objectives,
                List.of(), null);
    }

    public MapDefinition(String id, String displayName, String worldName, Cuboid bounds, BlockPos core,
                         double coreReach, BlockPos playerSpawn, float playerYaw,
                         List<SpawnGroup> spawnGroups, List<Cuboid> noBuild,
                         Map<Material, Integer> buildMaterials, int maxHeight, File sourceFile,
                         BlockPos ammoBox, float ammoBoxYaw, SpawnSurface playerSurface,
                         List<PlayerSpawn> playerSpawns, PlayerSpawnStrategy playerSpawnStrategy,
                         List<MapRegion> regions, MapBase base, List<MapObject> objects,
                         MapEnvironment environment, List<PieceRules.Piece> buildPieces,
                         List<Objective> objectives, List<MapPath> paths, String structure) {
        if (playerSpawns == null || playerSpawns.isEmpty()) {
            throw new IllegalArgumentException("at least one player spawn is required");
        }
        this.playerSpawns = List.copyOf(playerSpawns);
        this.playerSpawnStrategy = Objects.requireNonNull(playerSpawnStrategy, "playerSpawnStrategy");
        this.playerSurface = Objects.requireNonNull(playerSurface, "playerSurface");
        this.ammoBox = ammoBox;
        this.ammoBoxYaw = ammoBoxYaw;
        this.id = id;
        this.displayName = displayName;
        this.worldName = worldName;
        this.bounds = bounds;
        this.core = core;
        this.coreReach = coreReach;
        this.playerSpawn = playerSpawn;
        this.playerYaw = playerYaw;
        this.spawnGroups = List.copyOf(spawnGroups);
        this.noBuild = List.copyOf(noBuild);
        this.buildMaterials = Map.copyOf(buildMaterials);
        this.maxHeight = maxHeight;
        this.sourceFile = sourceFile;
        this.regions = List.copyOf(regions == null ? List.of() : regions);
        this.base = base == null ? MapBase.defaults() : base;
        this.objects = List.copyOf(objects == null ? List.of() : objects);
        this.environment = environment == null ? MapEnvironment.defaults() : environment;
        this.buildPieces = buildPieces == null ? null : List.copyOf(buildPieces);
        this.objectives = objectives == null || objectives.isEmpty()
                ? List.of(new Objective("core", core, coreReach))
                : List.copyOf(objectives);
        this.paths = List.copyOf(paths == null ? List.of() : paths);
        this.structure = structure == null || structure.isBlank() ? null : structure.trim();
    }
```

6c. In `load()`, read paths and structure. Insert `List<MapPath> paths = readPaths(cfg, id, bounds);` right before `List<SpawnGroup> groups = readSpawnGroups(cfg, id, bounds);`. After the existing duplicate-group-id loop add:

```java
        for (SpawnGroup g : groups) {
            if (!g.path().isEmpty() && findPath(paths, g.path()) == null) {
                throw new IllegalArgumentException("map " + id + ": spawn group '" + g.id()
                        + "' references unknown path '" + g.path() + "'");
            }
        }
```

Before the `return new MapDefinition(...)` add `String structure = readStructure(cfg, id);` and append `, paths, structure` to the constructor call.

6d. Add static helpers next to `readRegions`:

```java
    static List<MapPath> readPaths(YamlConfiguration cfg, String id, Cuboid bounds) {
        List<?> raw = cfg.getList("paths");
        if (raw == null || raw.isEmpty()) return List.of();
        List<MapPath> out = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof Map<?, ?> m)) {
                throw new IllegalArgumentException("map " + id + ": paths[" + i + "] must be a map");
            }
            Object idRaw = m.get("id");
            if (!(idRaw instanceof String rawId) || rawId.isBlank()) {
                throw new IllegalArgumentException("map " + id + ": paths[" + i + "] needs an id");
            }
            String pid = rawId.trim();
            if (!seen.add(pid.toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("map " + id + ": duplicate path id '" + pid + "'");
            }
            Object wps = m.get("waypoints");
            if (!(wps instanceof List<?> list) || list.isEmpty()) {
                throw new IllegalArgumentException("map " + id + ": path '" + pid + "' needs waypoints");
            }
            List<BlockPos> points = new ArrayList<>();
            for (int k = 0; k < list.size(); k++) {
                BlockPos p = pos(list.get(k), "paths[" + i + "].waypoints[" + k + "]", id);
                requireInBounds(bounds, p, "paths[" + i + "].waypoints[" + k + "]", id);
                points.add(p);
            }
            double radius = num(m.get("advance-radius"), 2.0).doubleValue();
            try {
                out.add(new MapPath(pid, points, radius));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("map " + id + ": " + e.getMessage());
            }
        }
        return out;
    }

    private static MapPath findPath(List<MapPath> paths, String id) {
        if (id == null) return null;
        for (MapPath p : paths) if (p.id().equalsIgnoreCase(id.trim())) return p;
        return null;
    }

    static String readStructure(YamlConfiguration cfg, String id) {
        String raw = cfg.getString("structure");
        if (raw == null || raw.isBlank()) return null;
        String canonical = MapStructures.canonical(raw);
        if (canonical == null) {
            throw new IllegalArgumentException("map " + id + ": unknown structure '" + raw.trim()
                    + "' (known: " + String.join(", ", MapStructures.ALL) + ")");
        }
        return canonical;
    }
```

6e. In `readSpawnGroup(...)` add `String path = str(m, "path", "");` and pass it as the last argument of `new SpawnGroup(..., path)`.

6f. Add accessors near the other getters:

```java
    /** Named zombie routes declared under {@code paths:}; empty when the map has none. */
    public List<MapPath> paths() { return paths; }

    /** Route by id (case-insensitive), or null when the map declares no such path. */
    public MapPath path(String id) { return findPath(paths, id); }

    /** Built-in structure written into a freshly generated world, or null for the generic starter. */
    public String structure() { return structure; }
```

**Step 7: Run tests to verify they pass**

Run: `./gradlew.bat test --tests "dev.laststand.map.MapPathTest" --console=plain`
Expected: PASS (10 tests).

Then run the whole map test package to ensure no regressions: `./gradlew.bat test --tests "dev.laststand.map.*" --console=plain` — PASS.

**Step 8: Commit**

```bash
git add src/main/java/dev/laststand/map/MapPath.java src/main/java/dev/laststand/map/MapStructures.java \
  src/main/java/dev/laststand/map/SpawnGroup.java src/main/java/dev/laststand/map/MapDefinition.java \
  src/test/java/dev/laststand/map/MapPathTest.java
git commit -m "feat: add paths, spawn-group path binding and structure to the map schema"
```

---

## Task 3: Zombies follow the waypoint route

No new unit test (AI behaviour needs a live server); the existing suite must stay green and the code must compile.

**Files:**
- Modify: `src/main/java/dev/laststand/zombie/ZombieGoal.java`
- Modify: `src/main/java/dev/laststand/zombie/ZombieSpawner.java`

**Step 1: `ZombieGoal` changes**

1a. Add imports `dev.laststand.core.BlockPos` and `dev.laststand.core.PathRoute`.

1b. Add a field next to the other finals: `private final PathRoute route;` (nullable).

1c. Replace the constructor with:

```java
    ZombieGoal(GoalKey<Zombie> key, Zombie zombie, ZombieType type, Arena arena,
               ZombieHooks hooks, IdleTracker idle, ZombieVisuals visuals, PathRoute route) {
        this.hooks = hooks;
        this.idle = idle;
        this.key = key;
        this.zombie = zombie;
        this.type = type;
        this.visuals = visuals;
        this.abilities = new Abilities(zombie, type, visuals);
        this.arena = arena;
        this.route = route;
    }
```

1d. In `tick()`, replace these lines:

```java
        Location goal = target != null ? target.getLocation() : arena.core();
        Location here = zombie.getLocation();
        markMovement(here, now);
```

with:

```java
        Location here = zombie.getLocation();
        Location goal;
        if (target != null) {
            goal = target.getLocation();
        } else {
            Location waypoint = nextRouteGoal(here);
            goal = waypoint != null ? waypoint : arena.core();
        }
        markMovement(here, now);
```

1e. Replace the core-attack condition:

```java
        if (target == null && distance <= CORE_REACH) {
```

with:

```java
        boolean atBase = route == null || route.finished();
        if (target == null && atBase && distance <= CORE_REACH) {
```

1f. Add this helper after `markMovement(...)`:

```java
    /** Advances the route when this zombie reached the current waypoint; null once the route is done. */
    private Location nextRouteGoal(Location here) {
        if (route == null || route.finished()) return null;
        route.update(here.getX(), here.getY(), here.getZ());
        if (route.finished()) return null;
        BlockPos wp = route.current();
        return new Location(arena.world(), wp.x() + 0.5, wp.y(), wp.z() + 0.5);
    }
```

Everything else in `tick()` (target selection, abilities, climb, pathfinder moveTo, stuck/claw) stays unchanged — it all works off `goal`/`dir`.

**Step 2: `ZombieSpawner` changes**

2a. Add imports `dev.laststand.core.PathRoute` and `dev.laststand.map.MapPath`.

2b. In `spawn(...)`, right after the `if (!group.eligible(...)) { ... return false; }` block, add:

```java
        PathRoute route = routeFor(group);
```

2c. Add this helper next to `finish(...)`:

```java
    /** Fresh route state per zombie when its spawn group is bound to a map path. */
    private PathRoute routeFor(dev.laststand.map.SpawnGroup group) {
        String pathId = group.path();
        if (pathId == null || pathId.isBlank()) return null;
        MapPath path = arena.definition().path(pathId);
        if (path == null) {
            Bukkit.getLogger().warning("Spawn group " + group.id() + " references unknown path '" + pathId + "'");
            return null;
        }
        return new PathRoute(path.waypoints(), path.advanceRadius());
    }
```

2d. Change `finish` signature to `private void finish(Zombie zombie, ZombieType type, double surfaceY, PathRoute route)` and pass `route` into the goal:

```java
        Bukkit.getMobGoals().addGoal(zombie, 1,
                new ZombieGoal(goalKey, zombie, type, arena, hooks, idle, visuals, route));
```

2e. Update all `finish` call sites to pass the route:
- in `spawn(...)` instant path: `finish(zombie, type, groundY, route);`
- `beginEmerge(zombie, type, groundY)` becomes `beginEmerge(zombie, type, groundY, route)`; inside `beginEmerge`, the early `finish(zombie, type, groundY);` becomes `finish(zombie, type, groundY, route);`
- in `tickEmerge()`: `finish(z, e.type, e.groundY);` becomes `finish(z, e.type, e.groundY, e.route);`

2f. Add `final PathRoute route;` to the `Emerge` class, a matching constructor parameter `PathRoute route` (assigned last), and pass `route` when constructing `Emerge` in `beginEmerge`.

**Step 3: Compile and run the zombie + map tests**

Run: `./gradlew.bat test --tests "dev.laststand.zombie.*" --tests "dev.laststand.map.*" --console=plain`
Expected: PASS.

**Step 4: Commit**

```bash
git add src/main/java/dev/laststand/zombie/ZombieGoal.java src/main/java/dev/laststand/zombie/ZombieSpawner.java
git commit -m "feat: zombies follow waypoint paths bound to their spawn group"
```

---

## Task 4: Warehouse generator, bundled map and starter rework

**Files:**
- Create: `src/main/java/dev/laststand/map/WarehouseGenerator.java`
- Modify: `src/main/java/dev/laststand/map/MapStarter.java`
- Create: `src/main/resources/maps/warehouse/map.yml`
- Create: `src/test/java/dev/laststand/map/WarehouseGeneratorTest.java`
- Modify: `src/main/java/dev/laststand/map/MapWorldManager.java` (log line only)

**Step 1: Create the bundled `warehouse/map.yml`**

```yaml
schema: 1
id: warehouse
display-name: "Warehouse"
structure: warehouse
world:
  name: laststand_warehouse
bounds:
  - min: [-50, 96, -82]
    max: [50, 122, 82]
objectives:
  core:
    at: [0, 102, -68]
    reach: 1.8
  ammo-box: { at: [3, 102, -68], yaw: 180 }
player-spawns:
  strategy: spread
  surface: { headroom: 2, max-rise: 4, max-drop: 6 }
  locations:
    - at: [-3, 102, -65]
      yaw: 0
      pitch: 0
    - at: [-1, 102, -65]
      yaw: 0
      pitch: 0
    - at: [1, 102, -65]
      yaw: 0
      pitch: 0
    - at: [3, 102, -65]
      yaw: 0
      pitch: 0
    - at: [-2, 102, -66]
      yaw: 0
      pitch: 0
    - at: [2, 102, -66]
      yaw: 0
      pitch: 0
spawn-groups:
  - id: gate
    locations: [[0, 100, 76]]
    radius: 2
    weight: 1
    no-build: true
    from-night: 1
    to-night: 99
    modifiers: [NONE, FOG, SWARM, CLIMBERS]
    path: main
    surface: { headroom: 3, max-rise: 4, max-drop: 4, tolerance: 8 }
paths:
  - id: main
    advance-radius: 2.5
    waypoints:
      - [0, 100, 72]
      - [0, 100, 20]
      - [0, 100, -30]
      - [0, 100, -58]
      - [0, 102, -66]
base:
  no-build-pad: 5
build:
  materials:
    OAK_PLANKS: 10
    COBBLESTONE: 18
    STONE_BRICKS: 24
  max-height: 118
```

**Step 2: Write the failing generator test**

> Implementation note: plain JUnit has no Bukkit server registry, so `MapDefinition.load` cannot run in unit tests
> (`Material.isSolid()` needs `Registry`). The test builds the warehouse/generic `MapDefinition` fixtures with the
> public constructors and separately validates the bundled `map.yml` through `YamlConfiguration` plus
> `readStructure`/`readPaths`/`readSpawnGroups`. `MapDefinition.load` of the bundled map is exercised by the real
> server integration test in Task 11.

```java
package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class WarehouseGeneratorTest {
    private static final class Recorder implements MapStarter.BlockWriter {
        final Map<String, Material> blocks = new HashMap<>();
        final Map<String, BlockFace> stairs = new HashMap<>();
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE;
        int minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;

        @Override
        public void set(int x, int y, int z, Material material) {
            blocks.put(key(x, y, z), material);
            track(x, y, z);
        }

        @Override
        public void stairs(int x, int y, int z, Material material, BlockFace facing) {
            blocks.put(key(x, y, z), material);
            stairs.put(key(x, y, z), facing);
            track(x, y, z);
        }

        private void track(int x, int y, int z) {
            minX = Math.min(minX, x); maxX = Math.max(maxX, x);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }

        private static String key(int x, int y, int z) { return x + "," + y + "," + z; }

        Material at(int x, int y, int z) { return blocks.get(key(x, y, z)); }
    }

    private static MapDefinition def() throws Exception {
        File file = new File(Objects.requireNonNull(
                WarehouseGeneratorTest.class.getResource("/maps/warehouse/map.yml")).toURI());
        return MapDefinition.load(file);
    }

    private static Recorder build() throws Exception {
        Recorder recorder = new Recorder();
        MapStarter.build(def(), recorder);
        return recorder;
    }

    @Test
    void bundledMapIsValid() throws Exception {
        MapDefinition def = def();
        assertEquals("warehouse", def.id());
        assertEquals("warehouse", def.structure());
        assertNotNull(def.path("main"));
        assertEquals(5, def.path("main").waypoints().size());
        assertEquals("main", def.spawnGroups().get(0).path());
        assertEquals(6, def.playerSpawns().size());
    }

    @Test
    void floorIsLaidAcrossTheBounds() throws Exception {
        Recorder r = build();
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(0, 99, 0));
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(-50, 99, -82));
        assertEquals(Material.LIGHT_GRAY_CONCRETE, r.at(50, 99, 82));
    }

    @Test
    void wallsAndRoofEncloseTheHall() throws Exception {
        Recorder r = build();
        assertEquals(Material.GRAY_CONCRETE, r.at(-49, 100, 0));  // west wall bottom
        assertEquals(Material.GRAY_CONCRETE, r.at(49, 119, 0));   // east wall top
        assertEquals(Material.SMOOTH_STONE, r.at(0, 120, 0));     // roof
        assertNull(r.at(0, 119, 0));                              // interior is air
    }

    @Test
    void gateIsAnOpeningInTheSouthWall() throws Exception {
        Recorder r = build();
        assertNull(r.at(0, 100, 81));
        assertNull(r.at(2, 103, 81));
        assertEquals(Material.GRAY_CONCRETE, r.at(3, 100, 81));   // wall beside the gate
        assertEquals(Material.GRAY_CONCRETE, r.at(0, 104, 81));   // wall above the gate
    }

    @Test
    void centralAisleIsClearOfShelves() throws Exception {
        Recorder r = build();
        for (int z = 70; z >= -60; z -= 5) {
            assertNull(r.at(0, 100, z), "aisle blocked at z=" + z);
            assertNull(r.at(3, 100, z), "aisle edge blocked at z=" + z);
            assertNull(r.at(-3, 100, z), "aisle edge blocked at z=" + z);
        }
    }

    @Test
    void shelvesStandOnBothSidesOfTheAisle() throws Exception {
        Recorder r = build();
        assertEquals(Material.BARREL, r.at(8, 100, -79));
        assertEquals(Material.OAK_PLANKS, r.at(9, 101, -79));
        assertEquals(Material.BARREL, r.at(-8, 100, -79));
        assertEquals(Material.OAK_PLANKS, r.at(-9, 102, -79));
    }

    @Test
    void basePlatformIsRaisedAroundTheCore() throws Exception {
        Recorder r = build();
        assertEquals(Material.POLISHED_ANDESITE, r.at(0, 101, -68));
        assertEquals(Material.POLISHED_ANDESITE, r.at(4, 101, -64));
        assertEquals(Material.GLOWSTONE, r.at(0, 102, -68));      // core marker block
        assertNull(r.at(5, 100, -68));                            // outside the platform
        assertNull(r.at(0, 101, -63));                            // above the stairs
    }

    @Test
    void stairsLeadUpTheSouthEdgeOfThePlatform() throws Exception {
        Recorder r = build();
        for (int x = -4; x <= 4; x++) {
            String key = x + ",100,-63";
            assertEquals(Material.POLISHED_ANDESITE_STAIRS, r.blocks.get(key), "missing stair at x=" + x);
            assertEquals(BlockFace.NORTH, r.stairs.get(key), "wrong stair facing at x=" + x);
        }
    }

    @Test
    void ceilingLightsAreEmbeddedInTheRoof() throws Exception {
        Recorder r = build();
        assertEquals(Material.SEA_LANTERN, r.at(0, 120, -8));
        assertEquals(Material.SEA_LANTERN, r.at(36, 120, 72));
        assertEquals(Material.SEA_LANTERN, r.at(-36, 120, -72));
    }

    @Test
    void everyWriteStaysInsideTheMapBounds() throws Exception {
        Recorder r = build();
        var b = def().bounds();
        assertTrue(r.minX >= b.min().x() && r.maxX <= b.max().x());
        assertTrue(r.minY >= b.min().y() && r.maxY <= b.max().y());
        assertTrue(r.minZ >= b.min().z() && r.maxZ <= b.max().z());
    }

    @Test
    void genericStarterLaysAFloorAndABasePlatform() throws Exception {
        MapDefinition generic = MapDefinition.load(writeGenericMap());
        Recorder r = new Recorder();
        MapStarter.build(generic, r);
        assertEquals(Material.STONE, r.at(0, 99, 0));             // flat floor at spawnY - 1
        assertEquals(Material.STONE_BRICKS, r.at(0, 100, 10));    // platform around the core
        assertEquals(Material.GLOWSTONE, r.at(0, 101, 10));       // core marker on the platform top
        assertTrue(r.stairs.isEmpty());
    }

    private static File writeGenericMap() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("laststand-generic-map");
        java.nio.file.Path file = dir.resolve("map.yml");
        java.nio.file.Files.writeString(file, """
                schema: 1
                id: generic
                bounds:
                  - min: [-10, 95, -20]
                    max: [10, 115, 20]
                objectives:
                  core:
                    at: [0, 100, 10]
                player-spawns:
                  locations:
                    - at: [0, 100, 5]
                spawn-groups:
                  - id: main
                    locations: [[0, 100, -15]]
                build:
                  materials:
                    STONE: 10
                  max-height: 110
                """);
        return file.toFile();
    }
}
```

**Step 3: Run test to verify it fails**

Run: `./gradlew.bat test --tests "dev.laststand.map.WarehouseGeneratorTest" --console=plain`
Expected: FAIL — `WarehouseGenerator` missing, `MapStarter.BlockWriter.stairs` missing.

**Step 4: Rewrite `MapStarter.java`**

```java
package dev.laststand.map;

import dev.laststand.core.BlockPos;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;

/**
 * Writes the built-in layout into a freshly generated void map world. Every material write is
 * clipped to {@link MapDefinition#bounds()}; the void generator owns everything else.
 * Maps declaring {@code structure:} get that structure; every other map gets the minimal generic
 * starter (flat floor across the bounds plus a raised base platform at the core).
 */
public final class MapStarter {
    @FunctionalInterface
    public interface BlockWriter {
        void set(int x, int y, int z, Material material);

        /** Places a stair block with its high side facing the given direction; plain block by default. */
        default void stairs(int x, int y, int z, Material material, BlockFace facing) {
            set(x, y, z, material);
        }
    }

    private MapStarter() {}

    /** Floor height used for a fresh generic map: inside bounds and directly below the lowest spawn if possible. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = def.playerSpawns().stream()
                .mapToInt(spawn -> spawn.at().y()).min().orElse(def.playerSpawn().y());
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(World world, MapDefinition def) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        build(def, new BlockWriter() {
            @Override
            public void set(int x, int y, int z, Material material) {
                if (y >= minY && y <= maxY) world.getBlockAt(x, y, z).setType(material, false);
            }

            @Override
            public void stairs(int x, int y, int z, Material material, BlockFace facing) {
                if (y < minY || y > maxY) return;
                Block block = world.getBlockAt(x, y, z);
                block.setType(material, false);
                if (block.getBlockData() instanceof org.bukkit.block.data.type.Stairs stairs) {
                    stairs.setFacing(facing);
                    block.setBlockData(stairs, false);
                }
            }
        });
    }

    /** Enumerates the layout for this map; out-of-bounds cells are never passed to the writer. */
    public static void build(MapDefinition def, BlockWriter writer) {
        if (MapStructures.WAREHOUSE.equals(def.structure())) {
            WarehouseGenerator.build(def, writer);
            return;
        }
        buildGeneric(def, writer);
    }

    /** Minimal, direct starter: a flat floor across the bounds and a raised 9x9 base platform at the core. */
    static void buildGeneric(MapDefinition def, BlockWriter writer) {
        BlockPos min = def.bounds().min();
        BlockPos max = def.bounds().max();
        int floorY = floorY(def);
        for (int x = min.x(); x <= max.x(); x++) {
            for (int z = min.z(); z <= max.z(); z++) {
                putIfInside(writer, def, x, floorY, z, Material.STONE);
            }
        }
        int cx = def.core().x();
        int cz = def.core().z();
        for (int x = cx - 4; x <= cx + 4; x++) {
            for (int z = cz - 4; z <= cz + 4; z++) {
                for (int y = floorY + 1; y <= floorY + 2; y++) {
                    putIfInside(writer, def, x, y, z, Material.STONE_BRICKS);
                }
            }
        }
        putIfInside(writer, def, cx, floorY + 2, cz, Material.GLOWSTONE);
    }

    private static void putIfInside(BlockWriter writer, MapDefinition def, int x, int y, int z, Material material) {
        if (def.bounds().contains(new BlockPos(x, y, z))) writer.set(x, y, z, material);
    }
}
```

Wait: generic test expects `r.at(0, 101, 10)` to be GLOWSTONE, and the platform fills `floorY+1..floorY+2` = 100..101, so `(0,101,10)` is GLOWSTONE (overwrites the STONE_BRICKS at 101). `(0,100,10)` is STONE_BRICKS. In the test above `assertEquals(Material.STONE_BRICKS, r.at(0, 101, 10))` is WRONG — it must be `(0, 100, 10)` for STONE_BRICKS and `(0, 101, 10)` for GLOWSTONE. Use:

```java
        assertEquals(Material.STONE_BRICKS, r.at(0, 100, 10));    // platform around the core
        assertEquals(Material.GLOWSTONE, r.at(0, 101, 10));       // core marker on the platform top
```

**Step 5: Create `WarehouseGenerator.java`**

```java
package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;

/**
 * Deterministic layout for the bundled {@code warehouse} structure: a large roofed hall with a
 * south entrance gate, a clear central aisle, shelving rows on both sides, ceiling lights and a
 * raised base platform with stairs at the north end. Geometry is derived from the map definition
 * (bounds, core, first spawn group); every write is clipped to the map bounds.
 */
public final class WarehouseGenerator {
    public static final int WALL_HEIGHT = 20;
    public static final int AISLE_HALF_WIDTH = 3;
    public static final int PLATFORM_HALF = 4;
    public static final int GATE_HALF_WIDTH = 2;
    public static final int GATE_HEIGHT = 4;
    public static final int SHELF_HEIGHT = 3;
    public static final int SHELF_LENGTH = 8;
    public static final int SHELF_GAP = 3;
    private static final int[] SHELF_OFFSETS = {8, 16, 24, 32, 40};
    private static final int[] LIGHT_OFFSETS = {-36, -24, -12, 0, 12, 24, 36};
    private static final int LIGHT_SPACING = 16;
    private static final int LIGHT_EDGE_MARGIN = 8;
    private static final int SHELF_EDGE_MARGIN = 1;
    private static final int PILLAR_SEGMENTS = 4;

    private WarehouseGenerator() {}

    /** Floor block Y: directly below the lowest spawn-group location. Entities stand at floorY + 1. */
    public static int floorY(MapDefinition def) {
        int minSpawnY = Integer.MAX_VALUE;
        for (SpawnGroup g : def.spawnGroups()) {
            for (BlockPos p : g.locations()) minSpawnY = Math.min(minSpawnY, p.y());
        }
        if (minSpawnY == Integer.MAX_VALUE) return def.bounds().min().y() + 1;
        return Math.max(def.bounds().min().y(), minSpawnY - 1);
    }

    public static void build(MapDefinition def, MapStarter.BlockWriter writer) {
        Cuboid bounds = def.bounds();
        int floorY = floorY(def);
        int wallY0 = floorY + 1;
        int wallTop = wallY0 + WALL_HEIGHT - 1;
        int roofY = wallTop + 1;
        int minX = bounds.min().x(), maxX = bounds.max().x();
        int minZ = bounds.min().z(), maxZ = bounds.max().z();
        int wallMinX = minX + 1, wallMaxX = maxX - 1;
        int wallMinZ = minZ + 1, wallMaxZ = maxZ - 1;
        int inMinX = wallMinX + 1, inMaxX = wallMaxX - 1;
        int inMinZ = wallMinZ + 1, inMaxZ = wallMaxZ - 1;

        BlockPos gate = firstSpawn(def);
        int gateX = gate.x();
        int gateZ = wallMaxZ; // south wall (+Z)

        // Floor across the whole bounds.
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                put(writer, bounds, x, floorY, z, Material.LIGHT_GRAY_CONCRETE);
            }
        }
        // Outer wall ring with the gate opening in the south wall.
        for (int y = wallY0; y <= wallTop; y++) {
            for (int x = wallMinX; x <= wallMaxX; x++) {
                put(writer, bounds, x, y, wallMinZ, Material.GRAY_CONCRETE);
                boolean gateCell = x >= gateX - GATE_HALF_WIDTH && x <= gateX + GATE_HALF_WIDTH
                        && y < wallY0 + GATE_HEIGHT;
                if (!gateCell) put(writer, bounds, x, y, gateZ, Material.GRAY_CONCRETE);
            }
            for (int z = wallMinZ; z <= wallMaxZ; z++) {
                put(writer, bounds, wallMinX, y, z, Material.GRAY_CONCRETE);
                put(writer, bounds, wallMaxX, y, z, Material.GRAY_CONCRETE);
            }
        }
        // Roof.
        for (int x = wallMinX; x <= wallMaxX; x++) {
            for (int z = wallMinZ; z <= wallMaxZ; z++) {
                put(writer, bounds, x, roofY, z, Material.SMOOTH_STONE);
            }
        }
        // Interior pillars along the long walls.
        for (int segment = 0; segment <= PILLAR_SEGMENTS; segment++) {
            int z = inMinZ + (inMaxZ - inMinZ) * segment / PILLAR_SEGMENTS;
            for (int y = wallY0; y <= wallTop; y++) {
                put(writer, bounds, inMinX, y, z, Material.IRON_BLOCK);
                put(writer, bounds, inMaxX, y, z, Material.IRON_BLOCK);
            }
        }
        // Ceiling lights embedded in the roof.
        for (int off : LIGHT_OFFSETS) {
            for (int z = inMinZ + LIGHT_EDGE_MARGIN; z <= inMaxZ - LIGHT_EDGE_MARGIN; z += LIGHT_SPACING) {
                put(writer, bounds, gateX + off, roofY, z, Material.SEA_LANTERN);
            }
        }
        // Shelving rows on both sides of the central aisle.
        int shelfTop = floorY + SHELF_HEIGHT;
        for (int side = -1; side <= 1; side += 2) {
            for (int off : SHELF_OFFSETS) {
                int x0 = gateX + side * off;
                int x1 = gateX + side * (off + 1);
                int xFrom = Math.min(x0, x1), xTo = Math.max(x0, x1);
                for (int z0 = inMinZ + SHELF_EDGE_MARGIN; z0 + SHELF_LENGTH - 1 <= inMaxZ - SHELF_EDGE_MARGIN;
                     z0 += SHELF_LENGTH + SHELF_GAP) {
                    for (int x = xFrom; x <= xTo; x++) {
                        for (int z = z0; z < z0 + SHELF_LENGTH; z++) {
                            for (int y = wallY0; y <= shelfTop; y++) {
                                Material material = z == z0 && y == wallY0 ? Material.BARREL : Material.OAK_PLANKS;
                                put(writer, bounds, x, y, z, material);
                            }
                        }
                    }
                }
            }
        }
        // Raised base platform around the core, with stairs up its south edge.
        BlockPos core = def.core();
        int cx = core.x(), cz = core.z();
        for (int x = cx - PLATFORM_HALF; x <= cx + PLATFORM_HALF; x++) {
            for (int z = cz - PLATFORM_HALF; z <= cz + PLATFORM_HALF; z++) {
                for (int y = wallY0; y < core.y(); y++) {
                    put(writer, bounds, x, y, z, Material.POLISHED_ANDESITE);
                }
            }
        }
        put(writer, bounds, cx, core.y(), cz, Material.GLOWSTONE);
        for (int x = cx - PLATFORM_HALF; x <= cx + PLATFORM_HALF; x++) {
            putStairs(writer, bounds, x, wallY0, cz + PLATFORM_HALF + 1,
                    Material.POLISHED_ANDESITE_STAIRS, BlockFace.NORTH);
        }
    }

    private static BlockPos firstSpawn(MapDefinition def) {
        for (SpawnGroup g : def.spawnGroups()) {
            if (!g.locations().isEmpty()) return g.locations().get(0);
        }
        return def.core();
    }

    private static void put(MapStarter.BlockWriter w, Cuboid b, int x, int y, int z, Material m) {
        if (x < b.min().x() || x > b.max().x() || y < b.min().y() || y > b.max().y()
                || z < b.min().z() || z > b.max().z()) return;
        w.set(x, y, z, m);
    }

    private static void putStairs(MapStarter.BlockWriter w, Cuboid b, int x, int y, int z,
                                  Material m, BlockFace facing) {
        if (x < b.min().x() || x > b.max().x() || y < b.min().y() || y > b.max().y()
                || z < b.min().z() || z > b.max().z()) return;
        w.stairs(x, y, z, m, facing);
    }
}
```

**Step 6: Update the `MapWorldManager` log line**

Replace:

```java
                MapStarter.build(world, def);
                plugin.getLogger().info("Built bounded starter layout for map " + def.id() + " at y=" + MapStarter.floorY(def)
                        + " inside " + def.bounds());
```

with:

```java
                MapStarter.build(world, def);
                plugin.getLogger().info("Built map layout for " + def.id() + " inside " + def.bounds());
```

**Step 7: Run tests to verify they pass**

Run: `./gradlew.bat test --tests "dev.laststand.map.WarehouseGeneratorTest" --console=plain`
Expected: PASS (12 tests).

**Step 8: Commit**

```bash
git add src/main/java/dev/laststand/map/WarehouseGenerator.java src/main/java/dev/laststand/map/MapStarter.java \
  src/main/java/dev/laststand/map/MapWorldManager.java src/main/resources/maps/warehouse/map.yml \
  src/test/java/dev/laststand/map/WarehouseGeneratorTest.java
git commit -m "feat: add warehouse structure generator, bundled warehouse map and reworked generic starter"
```

---

## Task 5: Warehouse becomes the bundled default map

**Files:**
- Modify: `src/main/java/dev/laststand/map/MapIds.java`
- Modify: `src/main/java/dev/laststand/map/MapRegistry.java`
- Modify: `src/main/resources/config.yml`
- Delete: `src/main/resources/maps/testmap/map.yml`

**Step 1: `MapIds.java`**

```java
    public static final String DEFAULT = "warehouse";
    /** Maps installed from the plugin jar on clean setups. */
    public static final List<String> BUNDLED = List.of("warehouse");
```
(Add `import java.util.List;`.)

**Step 2: `MapRegistry.installBundledDefaults()`**

Replace the whole method with:

```java
    private void installBundledDefaults() {
        for (String id : MapIds.BUNDLED) {
            File file = new File(mapsDir, id + "/map.yml");
            if (file.isFile()) continue;
            try {
                if (!mapsDir.exists() && !mapsDir.mkdirs()) return;
                plugin.saveResource("maps/" + id + "/map.yml", false);
            } catch (IllegalArgumentException ignored) {
                // resource not bundled in this build
            } catch (Exception e) {
                plugin.getLogger().warning("Could not install bundled map " + id + ": " + e.getMessage());
            }
        }
    }
```

Also update the `active()` error message text: replace `(a bundled test map is installed automatically on clean setups)` with `(a bundled map is installed automatically on clean setups)`.

**Step 3: `config.yml`** — change `active-map: testmap` to `active-map: warehouse`.

**Step 4: Delete the old bundled test map resource**

```bash
git rm src/main/resources/maps/testmap/map.yml
```
(The integration-test fixture `src/integrationTest/resources/laststand/maps/testmap/map.yml` stays — it is a separate copy.)

**Step 5: Run the full test suite**

Run: `./gradlew.bat test --console=plain`
Expected: PASS (no test depends on `MapIds.DEFAULT` or the bundled resource).

**Step 6: Commit**

```bash
git add -A src/main/java/dev/laststand/map/MapIds.java src/main/java/dev/laststand/map/MapRegistry.java \
  src/main/resources/config.yml src/main/resources/maps/testmap
git commit -m "feat: bundle warehouse as the default map"
```

---

## Task 6: Lobby provisioning (service changes, builder, provisioner, world helpers)

**Files:**
- Modify: `src/main/java/dev/laststand/game/LobbyService.java`
- Create: `src/main/java/dev/laststand/setup/LobbyBuilder.java`
- Create: `src/main/java/dev/laststand/setup/LobbyProvisioner.java`
- Create: `src/test/java/dev/laststand/setup/LobbyBuilderTest.java`
- Modify: `src/main/java/dev/laststand/map/MapWorldSupport.java`
- Modify: `src/main/java/dev/laststand/map/MapWorldProvider.java`
- Modify: `src/main/java/dev/laststand/map/MapWorldManager.java`
- Modify: `src/main/java/dev/laststand/map/MultiverseMapWorldProvider.java`

**Step 1: Write the failing `LobbyBuilderTest`**

```java
package dev.laststand.setup;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

class LobbyBuilderTest {
    private final Map<String, Material> blocks = new HashMap<>();

    private Material at(int x, int y, int z) { return blocks.get(x + "," + y + "," + z); }

    private void build(int sx, int sy, int sz) {
        LobbyBuilder.build(sx, sy, sz, (x, y, z, m) -> blocks.put(x + "," + y + "," + z, m));
    }

    @Test
    void buildsPlatformWallsPillarsAndLightsAroundSpawn() {
        build(0, 64, 0);
        assertEquals(Material.STONE_BRICKS, at(0, 63, 0));       // platform under the spawn
        assertEquals(Material.STONE_BRICKS, at(16, 63, -16));    // platform corner
        assertNull(at(17, 63, 0));                               // nothing beyond the platform
        assertEquals(Material.SEA_LANTERN, at(16, 64, 16));      // corner pillar
        assertEquals(Material.SEA_LANTERN, at(16, 69, 16));      // pillar top
        assertEquals(Material.SMOOTH_QUARTZ, at(0, 64, 16));     // perimeter wall
        assertEquals(Material.SMOOTH_QUARTZ, at(0, 67, 16));     // wall top
        assertNull(at(0, 68, 16));                               // open above the wall
        assertEquals(Material.SEA_LANTERN, at(8, 63, 8));        // lit floor accent
        assertEquals(Material.SEA_LANTERN, at(-8, 63, -8));
    }

    @Test
    void layoutFollowsTheSpawnOrigin() {
        build(100, 70, -40);
        assertEquals(Material.STONE_BRICKS, at(100, 69, -40));
        assertEquals(Material.SMOOTH_QUARTZ, at(116, 70, -40));
        assertNull(at(0, 63, 0));
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew.bat test --tests "dev.laststand.setup.LobbyBuilderTest" --console=plain`
Expected: FAIL — `LobbyBuilder` missing.

**Step 3: Create `LobbyBuilder.java`**

```java
package dev.laststand.setup;

import org.bukkit.Material;
import org.bukkit.World;

/** Deterministic block layout for the lobby: platform, perimeter wall, corner pillars and lit floor accents. */
public final class LobbyBuilder {
    public static final int HALF_SIZE = 16;
    public static final int WALL_HEIGHT = 4;
    private static final int[] ACCENT_OFFSETS = {-8, 8};

    @FunctionalInterface
    public interface BlockWriter {
        void set(int x, int y, int z, Material material);
    }

    private LobbyBuilder() {}

    public static void build(World world, double spawnX, double spawnY, double spawnZ) {
        int minY = world.getMinHeight();
        int maxY = world.getMaxHeight() - 1;
        build((int) Math.floor(spawnX), (int) Math.floor(spawnY), (int) Math.floor(spawnZ), (x, y, z, material) -> {
            if (y >= minY && y <= maxY) world.getBlockAt(x, y, z).setType(material, false);
        });
    }

    /** Enumerates the lobby layout around the spawn block (sx, sy, sz); the platform sits at sy - 1. */
    public static void build(int sx, int sy, int sz, BlockWriter writer) {
        int floorY = sy - 1;
        for (int dx = -HALF_SIZE; dx <= HALF_SIZE; dx++) {
            for (int dz = -HALF_SIZE; dz <= HALF_SIZE; dz++) {
                boolean edge = Math.abs(dx) == HALF_SIZE || Math.abs(dz) == HALF_SIZE;
                boolean corner = Math.abs(dx) == HALF_SIZE && Math.abs(dz) == HALF_SIZE;
                writer.set(sx + dx, floorY, sz + dz, Material.STONE_BRICKS);
                if (corner) {
                    for (int dy = 1; dy <= WALL_HEIGHT + 2; dy++) {
                        writer.set(sx + dx, floorY + dy, sz + dz, Material.SEA_LANTERN);
                    }
                } else if (edge) {
                    for (int dy = 1; dy <= WALL_HEIGHT; dy++) {
                        writer.set(sx + dx, floorY + dy, sz + dz, Material.SMOOTH_QUARTZ);
                    }
                }
            }
        }
        for (int dx : ACCENT_OFFSETS) {
            for (int dz : ACCENT_OFFSETS) {
                writer.set(sx + dx, floorY, sz + dz, Material.SEA_LANTERN);
            }
        }
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew.bat test --tests "dev.laststand.setup.LobbyBuilderTest" --console=plain`
Expected: PASS (2 tests).

**Step 5: Rework `LobbyService.java`**

Replace the class content with (same package, same public surface plus the new helpers):

```java
package dev.laststand.game;

import java.util.Locale;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Dedicated lobby world and spawn. Never falls back to the survival overworld. */
public final class LobbyService {
    private static final Set<String> PRIMARY_WORLDS = Set.of("world", "world_nether", "world_the_end");

    private final JavaPlugin plugin;

    public LobbyService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    private ConfigurationSection section() {
        return plugin.getConfig().getConfigurationSection("lobby");
    }

    public String worldName() {
        ConfigurationSection lobby = section();
        String name = lobby == null ? null : lobby.getString("world");
        return name == null ? "" : name;
    }

    private double coordinate(String key, double fallback) {
        ConfigurationSection lobby = section();
        return lobby == null ? fallback : lobby.getDouble(key, fallback);
    }

    public double x() { return coordinate("x", 0.5); }
    public double y() { return coordinate("y", 64.0); }
    public double z() { return coordinate("z", 0.5); }

    /** @return null when lobby.* is usable, otherwise the configuration problem. */
    public String configProblem() {
        String name = worldName();
        if (name.isBlank()) return "Missing lobby.world in config.yml (configure a dedicated lobby world)";
        if (PRIMARY_WORLDS.contains(name.toLowerCase(Locale.ROOT))) {
            return "lobby.world '" + name + "' is a primary server world; configure a dedicated lobby world instead";
        }
        if (!Double.isFinite(coordinate("x", 0.5)) || !Double.isFinite(coordinate("y", 64.0))
                || !Double.isFinite(coordinate("z", 0.5)) || !Double.isFinite(coordinate("yaw", 0.0))
                || !Double.isFinite(coordinate("pitch", 0.0))) {
            return "Lobby spawn coordinates in config.yml must be finite numbers";
        }
        return null;
    }

    /** True when lobby.* is fully configured (the world itself may still need to be created). */
    public boolean isConfigured() { return configProblem() == null; }

    /** True when the configured lobby world is currently loaded. */
    public boolean isWorldLoaded() { return Bukkit.getWorld(worldName()) != null; }

    /** Fail fast on a missing, primary, or unloaded lobby world; there is no fallback. */
    public void validate() {
        String problem = configProblem();
        if (problem != null) throw new IllegalStateException(problem);
        World world = Bukkit.getWorld(worldName());
        if (world == null) {
            throw new IllegalStateException("Lobby world '" + worldName()
                    + "' is not loaded. Run /laststand setup to create the lobby");
        }
        applySafeRules(world);
    }

    /**
     * The lobby is a safe staging area, so natural mob spawning and phantom/patrol/trader spawns
     * are switched off. Player damage is cancelled by GameListener regardless; these rules stop
     * the world itself populating. Operator customisations to other rules are left untouched.
     */
    public void applySafeRules(World world) {
        try {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_PATROL_SPAWNING, false);
            world.setGameRule(GameRule.DO_TRADER_SPAWNING, false);
            world.setGameRule(GameRule.DO_INSOMNIA, false);
        } catch (RuntimeException ignored) {
            // A gamerule write failure must not block lobby setup; damage protection still applies.
        }
    }

    public Location spawn() {
        World world = Bukkit.getWorld(worldName());
        if (world == null) {
            throw new IllegalStateException("Lobby world '" + worldName() + "' is not loaded");
        }
        return new Location(world, coordinate("x", 0.5), coordinate("y", 64.0), coordinate("z", 0.5),
                (float) coordinate("yaw", 0.0), (float) coordinate("pitch", 0.0));
    }

    /** @return true only when the player actually arrived in the lobby world */
    public boolean teleport(Player player) {
        Location destination = spawn();
        return player.teleport(destination) && player.getWorld().equals(destination.getWorld());
    }

    public boolean isLobbyWorld(String name) {
        return name != null && name.equalsIgnoreCase(worldName());
    }

    public String describe() {
        return String.format(Locale.ROOT, "%s %.1f %.1f %.1f", worldName(), x(), y(), z());
    }
}
```

Note: `validate()` no longer auto-creates a plain vanilla world when missing.

**Step 6: Add helpers to `MapWorldSupport.java`**

- Make the marker constant public: change `static final String MARKER = "laststand-map.id";` to `public static final String MARKER = "laststand-map.id";`.
- Add `import java.util.Comparator;`.
- Add these two public methods (near `looksLikeWorld`):

```java
    /** The existing world folder for a world name (loaded or on disk), or null when none exists. */
    public static Path worldFolderOnDisk(String worldName) {
        if (worldName == null || worldName.isBlank()) return null;
        World loaded = Bukkit.getWorld(worldName);
        Path folder = resolveFolder(loaded, levelDirectory(), container(), worldName);
        return looksLikeWorld(folder) ? folder : null;
    }

    /** Deletes a world folder and everything inside it. */
    public static void deleteFolder(Path folder) throws IOException {
        if (folder == null || !Files.exists(folder)) return;
        List<Path> all;
        try (var paths = Files.walk(folder)) {
            all = paths.sorted(Comparator.reverseOrder()).toList();
        }
        for (Path p : all) Files.delete(p);
    }
```

**Step 7: Add `worldExists` to the world-provider boundary**

`MapWorldProvider.java` — add to the interface:

```java
    /** Whether the world for this map is loaded or exists on disk. */
    boolean worldExists(MapDefinition def);
```

`MapWorldManager.java` — add:

```java
    @Override
    public boolean worldExists(MapDefinition def) {
        if (Bukkit.getWorld(def.worldName()) != null) return true;
        return MapWorldSupport.worldFolderOnDisk(def.worldName()) != null;
    }
```

`MultiverseMapWorldProvider.java` — add (same imports already present in the class: `WorldManager`, `Bukkit`):

```java
    @Override
    public boolean worldExists(MapDefinition def) {
        if (Bukkit.getWorld(def.worldName()) != null) return true;
        try {
            WorldManager manager = api().getWorldManager();
            return manager.getLoadedWorld(def.worldName()).isDefined()
                    || manager.getUnloadedWorld(def.worldName()).isDefined();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }
```

**Step 8: Create `LobbyProvisioner.java`**

```java
package dev.laststand.setup;

import dev.laststand.game.LobbyService;
import dev.laststand.map.MapWorldSupport;
import dev.laststand.map.VoidBiomeProvider;
import dev.laststand.map.VoidGenerator;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/** Creates, loads and removes the dedicated Last Stand lobby world and its structure. */
public final class LobbyProvisioner {
    public static final String DEFAULT_WORLD = "laststand_lobby";
    public static final String MARKER = "laststand-lobby.marker";

    private final JavaPlugin plugin;
    private final LobbyService lobby;

    public LobbyProvisioner(JavaPlugin plugin, LobbyService lobby) {
        this.plugin = plugin;
        this.lobby = lobby;
    }

    /** True when the configured lobby world exists on disk (loaded or not). */
    public boolean onDisk() {
        return MapWorldSupport.worldFolderOnDisk(lobby.worldName()) != null;
    }

    /** True when the named lobby world is loaded or exists on disk. */
    public boolean exists(String worldName) {
        return Bukkit.getWorld(worldName) != null || MapWorldSupport.worldFolderOnDisk(worldName) != null;
    }

    /** Loads an existing lobby world from disk (never generates a new one). */
    public World load() {
        String name = lobby.worldName();
        World existing = Bukkit.getWorld(name);
        if (existing != null) return existing;
        World world = new WorldCreator(name).environment(World.Environment.NORMAL).type(WorldType.NORMAL)
                .generateStructures(false).createWorld();
        if (world == null) throw new IllegalStateException("Could not load lobby world '" + name + "'");
        lobby.applySafeRules(world);
        return world;
    }

    /** Creates a fresh void lobby world with its platform, walls and lit spawn area. */
    public World create() {
        String name = lobby.worldName();
        if (Bukkit.getWorld(name) != null) {
            throw new IllegalStateException("Lobby world '" + name + "' already exists");
        }
        World world = new WorldCreator(name).environment(World.Environment.NORMAL).type(WorldType.NORMAL)
                .generateStructures(false)
                .generator(new VoidGenerator()).biomeProvider(new VoidBiomeProvider())
                .createWorld();
        if (world == null) throw new IllegalStateException("Could not create lobby world '" + name + "'");
        try {
            LobbyBuilder.build(world, lobby.x(), lobby.y(), lobby.z());
            Path folder = world.getWorldFolder().toPath();
            Files.writeString(folder.resolve(MARKER), "laststand-lobby");
            world.setSpawnLocation((int) Math.floor(lobby.x()), (int) Math.floor(lobby.y()), (int) Math.floor(lobby.z()));
            lobby.applySafeRules(world);
            world.save();
        } catch (IOException e) {
            throw new IllegalStateException("Could not finish lobby world '" + name + "': " + e.getMessage(), e);
        }
        plugin.getLogger().info("Created lobby world '" + name + "' at " + lobby.describe());
        return world;
    }

    /** Deletes the named lobby world (unloading it first). Refuses worlds Last Stand did not create. */
    public void delete(String worldName) {
        World world = Bukkit.getWorld(worldName);
        Path folder;
        if (world != null) {
            folder = world.getWorldFolder().toPath();
            if (!Files.isRegularFile(folder.resolve(MARKER))) {
                throw new IllegalStateException("Lobby world '" + worldName
                        + "' was not created by Last Stand (no lobby marker); refusing to delete it");
            }
            Location temp = Bukkit.getWorlds().get(0).getSpawnLocation();
            for (Player p : new ArrayList<>(world.getPlayers())) {
                if (!p.teleport(temp)) {
                    throw new IllegalStateException("Could not move " + p.getName()
                            + " out of lobby world '" + worldName + "'");
                }
            }
            if (!Bukkit.unloadWorld(world, false)) {
                throw new IllegalStateException("Could not unload lobby world '" + worldName + "'");
            }
        } else {
            folder = MapWorldSupport.worldFolderOnDisk(worldName);
            if (folder == null) return; // nothing to delete
            if (!Files.isRegularFile(folder.resolve(MARKER))) {
                throw new IllegalStateException("Lobby world '" + worldName
                        + "' was not created by Last Stand (no lobby marker); refusing to delete it");
            }
        }
        try {
            MapWorldSupport.deleteFolder(folder);
        } catch (IOException e) {
            throw new IllegalStateException("Could not delete lobby world folder " + folder + ": " + e.getMessage(), e);
        }
    }
}
```

**Step 9: Run tests**

Run: `./gradlew.bat test --tests "dev.laststand.setup.*" --tests "dev.laststand.map.*" --console=plain`
Expected: PASS.

**Step 10: Commit**

```bash
git add src/main/java/dev/laststand/game/LobbyService.java src/main/java/dev/laststand/setup \
  src/test/java/dev/laststand/setup/LobbyBuilderTest.java \
  src/main/java/dev/laststand/map/MapWorldSupport.java src/main/java/dev/laststand/map/MapWorldProvider.java \
  src/main/java/dev/laststand/map/MapWorldManager.java src/main/java/dev/laststand/map/MultiverseMapWorldProvider.java
git commit -m "feat: add lobby builder/provisioner and lobby/world helpers for setup"
```

---

## Task 7: Pure setup planner

**Files:**
- Create: `src/main/java/dev/laststand/core/SetupPlanner.java`
- Create: `src/test/java/dev/laststand/core/SetupPlannerTest.java`

**Step 1: Write the failing test**

```java
package dev.laststand.core;

import static dev.laststand.core.SetupPlanner.Action.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SetupPlannerTest {
    @Test
    void freshServerCreatesLobbyAndMapWorld() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(false, false, false, false, false));
        assertEquals(List.of(CREATE_LOBBY, CREATE_MAP_WORLD, SET_ACTIVE_MAP), plan);
    }

    @Test
    void worldsOnDiskAreLoadedNotRecreated() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(false, true, false, true, true));
        assertEquals(List.of(LOAD_LOBBY, LOAD_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }

    @Test
    void loadedWorldsAreSkipped() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(true, true, true, true, true));
        assertEquals(List.of(SKIP_LOBBY, SKIP_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }

    @Test
    void partialStateOnlyFillsWhatIsMissing() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(true, true, false, false, true));
        assertEquals(List.of(SKIP_LOBBY, CREATE_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }
}
```

**Step 2: Run test to verify it fails**

Run: `./gradlew.bat test --tests "dev.laststand.core.SetupPlannerTest" --console=plain`
Expected: FAIL — `SetupPlanner` missing.

**Step 3: Implement `SetupPlanner.java`**

```java
package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/** Decides which setup actions a server needs from its current world/config state. Pure logic. */
public final class SetupPlanner {
    public enum Action {
        CREATE_LOBBY, LOAD_LOBBY, SKIP_LOBBY,
        CREATE_MAP_WORLD, LOAD_MAP_WORLD, SKIP_MAP_WORLD,
        SET_ACTIVE_MAP, KEEP_ACTIVE_MAP
    }

    /**
     * @param lobbyWorldLoaded lobby world is currently loaded
     * @param lobbyWorldOnDisk lobby world folder exists on disk
     * @param mapWorldLoaded   active map world is currently loaded
     * @param mapWorldOnDisk   active map world folder exists on disk
     * @param activeMapValid   active-map points at a loaded map definition
     */
    public record State(boolean lobbyWorldLoaded, boolean lobbyWorldOnDisk,
                        boolean mapWorldLoaded, boolean mapWorldOnDisk, boolean activeMapValid) {}

    public static List<Action> plan(State state) {
        List<Action> actions = new ArrayList<>(3);
        if (state.lobbyWorldLoaded()) actions.add(Action.SKIP_LOBBY);
        else if (state.lobbyWorldOnDisk()) actions.add(Action.LOAD_LOBBY);
        else actions.add(Action.CREATE_LOBBY);
        if (state.mapWorldLoaded()) actions.add(Action.SKIP_MAP_WORLD);
        else if (state.mapWorldOnDisk()) actions.add(Action.LOAD_MAP_WORLD);
        else actions.add(Action.CREATE_MAP_WORLD);
        actions.add(state.activeMapValid() ? Action.KEEP_ACTIVE_MAP : Action.SET_ACTIVE_MAP);
        return List.copyOf(actions);
    }
}
```

**Step 4: Run test to verify it passes**

Run: `./gradlew.bat test --tests "dev.laststand.core.SetupPlannerTest" --console=plain`
Expected: PASS (4 tests).

**Step 5: Commit**

```bash
git add src/main/java/dev/laststand/core/SetupPlanner.java src/test/java/dev/laststand/core/SetupPlannerTest.java
git commit -m "feat: add pure setup planner"
```

---

## Task 8: Config writer + active-world rebuild for reset

**Files:**
- Create: `src/main/java/dev/laststand/store/ConfigFiles.java`
- Modify: `src/main/java/dev/laststand/map/MapLifecycle.java`

**Step 1: Create `ConfigFiles.java`**

```java
package dev.laststand.store;

import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bukkit.plugin.java.JavaPlugin;

/** Explicit config.yml persistence: IOExceptions surface instead of being swallowed by saveConfig(). */
public final class ConfigFiles {
    private ConfigFiles() {}

    public static void persist(JavaPlugin plugin) throws IOException {
        File dir = plugin.getDataFolder();
        File target = new File(dir, "config.yml");
        File tmp = new File(dir, "config.yml.tmp");
        if (!dir.exists() && !dir.mkdirs()) throw new IOException("cannot create " + dir);
        plugin.getConfig().save(tmp);
        if (!tmp.isFile() || tmp.length() == 0L) throw new IOException("config.yml.tmp was not written successfully");
        try {
            Files.move(tmp.toPath(), target.toPath(),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
```

**Step 2: `MapLifecycle` — delegate `persistConfig`**

Replace the body of `private void persistConfig() throws IOException { ... }` with:

```java
    private void persistConfig() throws IOException {
        ConfigFiles.persist(plugin);
    }
```
Add `import dev.laststand.store.ConfigFiles;` (and remove the now-unused `AtomicMoveNotSupportedException`/`StandardCopyOption`/`Files` imports only if the compiler flags them — unused imports do not fail the build, leave them if unsure).

**Step 3: `MapLifecycle` — add `rebuildActiveWorld()`**

Add `import java.nio.file.Path;` and this method right after `regenerateActive()`:

```java
    /**
     * Unloads, deletes and freshly regenerates the active map world (generated maps rebuild their
     * structure). Used by /laststand setup --reset while the runtime is running. Mirrors the
     * regeneration rebind path: the old world is only deleted after every player was evacuated.
     */
    public synchronized String rebuildActiveWorld() {
        if (game.match().phase() != dev.laststand.core.Match.Phase.LOBBY) return "Stop the match first";
        MapDefinition def = arena.definition();
        World oldWorld = arena.world();
        Location evac;
        try {
            evac = lobby.spawn();
        } catch (IllegalStateException e) {
            return "Rebuild aborted: configured lobby world is not loaded";
        }
        if (evac.getWorld().equals(oldWorld)) return "Rebuild aborted: lobby world cannot be the active map world";

        EvacResult evacResult = evacuate(new ArrayList<>(oldWorld.getPlayers()), evac);
        if (!evacResult.ok()) return "Rebuild aborted: " + evacResult.error() + " (old map intact)";

        store.flush(oldWorld, arena.placed()); // disk snapshot only
        arena.releaseChunks(plugin);
        String name = oldWorld.getName();
        Path folder = oldWorld.getWorldFolder().toPath().toAbsolutePath().normalize();
        try {
            worlds.unloadWorld(oldWorld, false);
        } catch (Exception unloadError) {
            arena.holdChunks(plugin);
            return "Could not unload world " + name + " for rebuild (old map intact)";
        }
        try {
            if (!MapWorldSupport.hasMarker(folder)) {
                throw new IllegalStateException("world folder has no Last Stand ownership marker");
            }
            MapWorldSupport.deleteFolder(folder);
        } catch (Exception deleteErr) {
            // World is unloaded but still on disk: reload and rebind so the server stays playable.
            try {
                rebindRuntime(def);
                return "Rebuild aborted: could not delete world folder " + folder + ": " + deleteErr.getMessage();
            } catch (Exception rebindErr) {
                plugin.getLogger().severe("Rebuild abort failed for " + def.id() + ": " + rebindErr.getMessage());
                return "Rebuild aborted and runtime rebind failed: " + deleteErr.getMessage()
                        + " / runtime: " + rebindErr.getMessage();
            }
        }
        clearRuntimeMemory();
        try {
            World restored = worlds.ensureWorld(def); // folder gone: fresh void world with the map structure
            if (!worlds.hasSafePlayerSpawn(def, restored)) {
                throw new IllegalStateException("rebuilt world has no safe surface for one of the configured player spawns near "
                        + def.playerSpawn());
            }
            arena.bind(def, restored);
            arena.holdChunks(plugin);
            store.rebind(plugin, restored, arena.placed());
            if (!store.forgetLeftoverBlocks()) {
                throw new IOException("Could not clear stale leftover-block record for " + restored.getName());
            }
            lockout.rebind(restored);
            return "Rebuilt map " + def.id() + " (fresh world generated, players were evacuated to " + evac.getWorld().getName() + ")";
        } catch (Exception e) {
            plugin.getLogger().severe("Map rebuild failed for " + def.id() + " after deleting the old world: " + e.getMessage());
            return "Map rebuild failed after deleting the old world: " + e.getMessage()
                    + ". Run /laststand setup to recover.";
        }
    }
```

**Step 4: Compile**

Run: `./gradlew.bat compileJava --console=plain`
Expected: BUILD SUCCESSFUL.

**Step 5: Commit**

```bash
git add src/main/java/dev/laststand/store/ConfigFiles.java src/main/java/dev/laststand/map/MapLifecycle.java
git commit -m "feat: add config writer and active-world rebuild for setup reset"
```

---

## Task 9: SetupService, setup command and command tree wiring

**Files:**
- Create: `src/main/java/dev/laststand/setup/SetupReport.java`
- Create: `src/main/java/dev/laststand/setup/SetupService.java`
- Create: `src/main/java/dev/laststand/command/commands/SetupCommands.java`
- Modify: `src/main/java/dev/laststand/command/CommandDeps.java`
- Modify: `src/main/java/dev/laststand/command/CommandManager.java`
- Test: modify `src/test/java/dev/laststand/command/CommandTreeTest.java`

**Step 1: Create `SetupReport.java`**

```java
package dev.laststand.setup;

import java.util.List;

/** Outcome of one setup run: human-readable report lines plus overall success. */
public record SetupReport(List<String> lines, boolean ok, String error) {
    public SetupReport {
        lines = List.copyOf(lines);
    }

    public static SetupReport ok(List<String> lines) { return new SetupReport(lines, true, null); }

    public static SetupReport failed(List<String> lines, String error) { return new SetupReport(lines, false, error); }
}
```

**Step 2: Create `SetupService.java`**

```java
package dev.laststand.setup;

import dev.laststand.core.Match;
import dev.laststand.game.Game;
import dev.laststand.game.LobbyService;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapIds;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.map.MapWorldProvider;
import dev.laststand.map.MapWorldSupport;
import dev.laststand.store.ConfigFiles;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * One-command bootstrap: creates the lobby, map worlds and configuration needed to play.
 * Stages are idempotent — they only create what is missing and report what already existed.
 */
public final class SetupService {
    private final JavaPlugin plugin;
    private final LobbyService lobby;
    private final LobbyProvisioner lobbyProvisioner;
    private final MapRegistry maps;
    private final MapWorldProvider worlds;
    private Game game;
    private MapLifecycle lifecycle;
    private BooleanSupplier onReady = () -> true;

    public SetupService(JavaPlugin plugin, LobbyService lobby, MapRegistry maps, MapWorldProvider worlds) {
        this.plugin = plugin;
        this.lobby = lobby;
        this.lobbyProvisioner = new LobbyProvisioner(plugin, lobby);
        this.maps = maps;
        this.worlds = worlds;
    }

    /** Called by the plugin once the game runtime exists. */
    public void bindRuntime(Game game, MapLifecycle lifecycle) {
        this.game = game;
        this.lifecycle = lifecycle;
    }

    /** Called by the plugin after a successful setup run; returns true when the runtime is up. */
    public void onReady(BooleanSupplier callback) { this.onReady = callback; }

    public boolean runtimeRunning() { return game != null; }

    private MapDefinition activeMap() {
        String id = maps.activeId();
        return id == null ? null : maps.get(id);
    }

    /** True when the full game runtime can boot right now. */
    public boolean isReady() {
        if (!lobby.isConfigured()) return false;
        if (!lobby.isWorldLoaded() && !lobbyProvisioner.onDisk()) return false;
        MapDefinition def = activeMap();
        return def != null && worlds.worldExists(def);
    }

    /** What is missing, for the setup-mode boot message. */
    public String missingSummary() {
        List<String> missing = new ArrayList<>();
        if (!lobby.isConfigured()) missing.add("lobby configuration invalid: " + lobby.configProblem());
        else if (!lobby.isWorldLoaded() && !lobbyProvisioner.onDisk()) {
            missing.add("lobby world '" + lobby.worldName() + "' missing");
        }
        MapDefinition def = activeMap();
        if (def == null) missing.add("no active map");
        else if (!worlds.worldExists(def)) missing.add("world for map '" + def.id() + "' missing");
        return missing.isEmpty() ? "ready" : String.join("; ", missing);
    }

    /** Loads an existing lobby world at boot, before the runtime starts. */
    public void loadExistingLobby() {
        if (lobby.isConfigured() && !lobby.isWorldLoaded() && lobbyProvisioner.onDisk()) lobbyProvisioner.load();
    }

    /** Runs the setup pipeline. {@code reset} wipes the plugin-owned lobby and active map world first. */
    public synchronized SetupReport run(boolean reset) {
        List<String> lines = new ArrayList<>();
        boolean running = runtimeRunning();
        if (running && game.match().phase() != Match.Phase.LOBBY) {
            return SetupReport.failed(lines, "Stop the match first");
        }
        try {
            if (reset) {
                resetInternal(lines, running);
            } else {
                lobbyStage(lines);
                mapStage(lines);
                selectionStage(lines);
            }
        } catch (RuntimeException e) {
            return SetupReport.failed(lines, e.getMessage() == null ? e.toString() : e.getMessage());
        }
        MapDefinition def = activeMap();
        if (def == null || !worlds.worldExists(def)) {
            return SetupReport.failed(lines, "no usable active map after setup");
        }
        World world = Bukkit.getWorld(def.worldName());
        if (world != null && !worlds.hasSafePlayerSpawn(def, world)) {
            lines.add("[error] map '" + def.id() + "' has no safe surface for one of its player spawns");
            return SetupReport.failed(lines, "map spawn validation failed");
        }
        if (running) {
            lines.add("[ready] active map '" + def.id() + "' (runtime already running)");
            return SetupReport.ok(lines);
        }
        if (!isReady()) return SetupReport.failed(lines, "setup finished but the server is still not ready");
        if (!onReady.getAsBoolean()) {
            return SetupReport.failed(lines, "worlds are ready but the game runtime failed to start; see the server log");
        }
        lines.add("[ready] lobby world '" + lobby.worldName() + "', active map '" + def.id() + "'");
        return SetupReport.ok(lines);
    }

    // ---- stages ----

    private void lobbyStage(List<String> lines) {
        ensureLobbyConfig(lines);
        String problem = lobby.configProblem();
        if (problem != null) throw new IllegalStateException(problem);
        MapDefinition def = activeMap();
        if (def != null && lobby.worldName().equalsIgnoreCase(def.worldName())) {
            throw new IllegalStateException("lobby.world cannot be the active map world '" + def.worldName() + "'");
        }
        if (lobby.isWorldLoaded()) {
            lines.add("[skipped] lobby world '" + lobby.worldName() + "' already loaded");
            return;
        }
        if (lobbyProvisioner.onDisk()) {
            lobbyProvisioner.load();
            lines.add("[loaded] lobby world '" + lobby.worldName() + "'");
            return;
        }
        lobbyProvisioner.create();
        lines.add("[created] lobby world '" + lobby.worldName() + "' + structure");
    }

    private void mapStage(List<String> lines) {
        MapDefinition def = activeMap();
        if (def == null) throw new IllegalStateException("no map definitions are installed");
        if (Bukkit.getWorld(def.worldName()) != null) {
            lines.add("[skipped] map '" + def.id() + "' world '" + def.worldName() + "' already loaded");
            return;
        }
        boolean existed = worlds.worldExists(def);
        worlds.ensureWorld(def);
        if (existed) {
            lines.add("[loaded] map '" + def.id() + "' world '" + def.worldName() + "'");
        } else {
            int waypoints = def.paths().stream().mapToInt(p -> p.waypoints().size()).sum();
            lines.add("[created] map '" + def.id() + "' (world generated, " + def.spawnGroups().size()
                    + " spawn groups, " + def.paths().size() + " paths, " + waypoints + " waypoints)");
        }
    }

    private void selectionStage(List<String> lines) {
        String configured = MapIds.normalize(plugin.getConfig().getString("active-map"));
        if (configured != null && maps.get(configured) != null && configured.equals(maps.activeId())) {
            lines.add("[skipped] active-map already set to '" + configured + "'");
            return;
        }
        String chosen = maps.activeId();
        if (chosen == null) chosen = maps.get("warehouse") != null ? "warehouse" : null;
        if (chosen == null) throw new IllegalStateException("no map is available to select as active-map");
        plugin.getConfig().set("active-map", chosen);
        persistConfig();
        maps.setActiveId(chosen);
        lines.add("[set] active-map: " + chosen);
    }

    private void resetInternal(List<String> lines, boolean running) {
        String oldLobby = lobby.worldName();
        resetConfigDefaults(lines);
        if (oldLobby != null && !oldLobby.isBlank() && lobbyProvisioner.exists(oldLobby)) {
            lobbyProvisioner.delete(oldLobby);
            lines.add("[deleted] lobby world '" + oldLobby + "'");
        }
        if (!running) {
            MapDefinition oldActive = activeMap();
            MapDefinition warehouse = maps.get("warehouse");
            if (warehouse != null) maps.setActiveId(warehouse.id());
            if (oldActive != null) {
                World loaded = Bukkit.getWorld(oldActive.worldName());
                if (loaded != null) {
                    try {
                        worlds.unloadWorld(loaded, false);
                    } catch (Exception e) {
                        throw new IllegalStateException("Could not unload map world '" + oldActive.worldName()
                                + "': " + e.getMessage(), e);
                    }
                }
                Path folder = MapWorldSupport.worldFolderOnDisk(oldActive.worldName());
                if (folder != null && Files.isRegularFile(folder.resolve(MapWorldSupport.MARKER))) {
                    deleteFolder(folder);
                    lines.add("[deleted] map '" + oldActive.id() + "' world '" + oldActive.worldName() + "'");
                }
            }
            lobbyStage(lines);
            mapStage(lines);
            selectionStage(lines);
            return;
        }
        lobbyProvisioner.create();
        lines.add("[created] lobby world '" + lobby.worldName() + "' + structure");
        for (Player p : Bukkit.getOnlinePlayers()) lobby.teleport(p);
        MapDefinition target = maps.get("warehouse");
        if (target == null) throw new IllegalStateException("bundled map 'warehouse' is not installed");
        if (!target.id().equals(maps.activeId())) {
            MapDefinition old = maps.get(maps.activeId());
            Path oldFolder = old == null ? null : MapWorldSupport.worldFolderOnDisk(old.worldName());
            String result = lifecycle.activate(target.id());
            if (!result.startsWith("Active map:")) throw new IllegalStateException(result);
            if (old != null && oldFolder != null && Files.isRegularFile(oldFolder.resolve(MapWorldSupport.MARKER))) {
                deleteFolder(oldFolder);
                lines.add("[deleted] map '" + old.id() + "' world '" + old.worldName() + "'");
            }
        } else {
            String result = lifecycle.rebuildActiveWorld();
            if (!result.startsWith("Rebuilt map")) throw new IllegalStateException(result);
        }
        lines.add("[created] map '" + target.id() + "' world '" + target.worldName() + "'");
    }

    // ---- helpers ----

    private void ensureLobbyConfig(List<String> lines) {
        FileConfiguration cfg = plugin.getConfig();
        boolean changed = false;
        String world = cfg.getString("lobby.world");
        if (world == null || world.isBlank()) {
            cfg.set("lobby.world", LobbyProvisioner.DEFAULT_WORLD);
            changed = true;
        }
        changed |= ensureFinite(cfg, "lobby.x", 0.5);
        changed |= ensureFinite(cfg, "lobby.y", 64.0);
        changed |= ensureFinite(cfg, "lobby.z", 0.5);
        changed |= ensureFinite(cfg, "lobby.yaw", 0.0);
        changed |= ensureFinite(cfg, "lobby.pitch", 0.0);
        if (changed) {
            persistConfig();
            lines.add("[set] lobby.* defaults written to config.yml");
        }
    }

    private static boolean ensureFinite(FileConfiguration cfg, String key, double fallback) {
        if (cfg.contains(key) && Double.isFinite(cfg.getDouble(key))) return false;
        cfg.set(key, fallback);
        return true;
    }

    private void resetConfigDefaults(List<String> lines) {
        FileConfiguration cfg = plugin.getConfig();
        cfg.set("lobby.world", LobbyProvisioner.DEFAULT_WORLD);
        cfg.set("lobby.x", 0.5);
        cfg.set("lobby.y", 64.0);
        cfg.set("lobby.z", 0.5);
        cfg.set("lobby.yaw", 0.0);
        cfg.set("lobby.pitch", 0.0);
        cfg.set("active-map", "warehouse");
        persistConfig();
        lines.add("[set] lobby.* and active-map restored to defaults");
    }

    private void persistConfig() {
        try {
            ConfigFiles.persist(plugin);
        } catch (IOException e) {
            throw new IllegalStateException("Could not persist config.yml: " + e.getMessage(), e);
        }
    }

    private static void deleteFolder(Path folder) {
        try {
            MapWorldSupport.deleteFolder(folder);
        } catch (IOException e) {
            throw new IllegalStateException("Could not delete world folder " + folder + ": " + e.getMessage(), e);
        }
    }
}
```

**Step 3: Create `SetupCommands.java`**

```java
package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.setup.SetupReport;
import dev.laststand.setup.SetupService;

/** /laststand setup — one-command bootstrap of the lobby, worlds and configuration. */
public final class SetupCommands {
    private SetupCommands() {}

    public static CommandNode node(CommandDeps d) {
        return CommandNode.builder("setup")
                .description("Create the lobby, map worlds and configuration needed to play")
                .permission(CommandPermission.ADMIN)
                .arg("reset", ArgumentTypes.literal("--reset"), false)
                .handler(ctx -> {
                    SetupService setup = d.setup();
                    if (setup == null) {
                        ctx.error("Setup is not available");
                        return;
                    }
                    SetupReport report = setup.run(ctx.args().has("reset"));
                    for (String line : report.lines()) ctx.info(line);
                    if (!report.ok()) {
                        ctx.error("Setup did not finish: " + report.error());
                        return;
                    }
                    ctx.success("Setup complete. Ready to start a match with /laststand match start");
                })
                .build();
    }
}
```

**Step 4: `CommandDeps.java`** — add `SetupService setup` component and the 8-arg convenience constructor:

```java
package dev.laststand.command;

import dev.laststand.ammo.AmmoBox;
import dev.laststand.arena.Arena;
import dev.laststand.game.Game;
import dev.laststand.map.MapCatalog;
import dev.laststand.map.MapLifecycle;
import dev.laststand.map.MapRegistry;
import dev.laststand.setup.SetupService;
import dev.laststand.zombie.ZombieSpawner;
import org.bukkit.plugin.java.JavaPlugin;

/** The runtime services command handlers delegate to. */
public record CommandDeps(Game game, Arena arena, ZombieSpawner zombies, MapRegistry maps,
                          MapCatalog catalog, MapLifecycle lifecycle, AmmoBox ammoBox, JavaPlugin plugin,
                          SetupService setup) {
    /** Runtime-less variant used by tests and the setup-only command tree. */
    public CommandDeps(Game game, Arena arena, ZombieSpawner zombies, MapRegistry maps,
                       MapCatalog catalog, MapLifecycle lifecycle, AmmoBox ammoBox, JavaPlugin plugin) {
        this(game, arena, zombies, maps, catalog, lifecycle, ammoBox, plugin, null);
    }
}
```

**Step 5: `CommandManager.java`** — register the setup node and add the setup-only tree:

```java
    public CommandManager(CommandDeps deps) {
        this.deps = deps;
        CommandNode help = HelpCommand.node(deps, this);
        this.root = CommandNode.builder("laststand")
                .description("/laststand commands")
                .child(PlayerCommands.join(deps))
                .child(PlayerCommands.leave(deps))
                .child(PlayerCommands.ready(deps))
                .child(PlayerCommands.advancements(deps))
                .child(PlayerCommands.perk(deps))
                .child(MatchCommands.group(deps))
                .child(ZombieCommands.group(deps))
                .child(MapCommands.group(deps))
                .child(ArenaCommands.group(deps))
                .child(DebugCommands.group(deps))
                .child(SetupCommands.node(deps))
                .child(help)
                .build();
    }

    /** Command tree available before the runtime starts: only /laststand setup. */
    public static CommandManager setupOnly(CommandDeps deps) {
        CommandNode root = CommandNode.builder("laststand")
                .description("/laststand commands")
                .child(SetupCommands.node(deps))
                .build();
        return new CommandManager(deps, root);
    }

    private CommandManager(CommandDeps deps, CommandNode root) {
        this.deps = deps;
        this.root = root;
    }
```
Add `import dev.laststand.command.commands.SetupCommands;`.

**Step 6: Extend `CommandTreeTest.java`**

Add to `rootRegistersEveryTopLevelCommand`'s list `"setup"`. Add two tests:

```java
    @Test
    void setupResolvesWithOptionalResetFlag() {
        CommandNode setup = manager.resolve("setup").get(0);
        assertEquals("setup", setup.name());
        assertEquals(1, setup.arguments().size());
        assertFalse(setup.arguments().get(0).required());
        assertNotNull(manager.resolve("setup"));
    }

    @Test
    void setupOnlyTreeExposesOnlySetup() {
        CommandManager setupOnly = CommandManager.setupOnly(new CommandDeps(null, null, null, null, null, null, null, null));
        List<String> names = setupOnly.root().children().stream().map(CommandNode::name).toList();
        assertEquals(List.of("setup"), names);
        assertNull(setupOnly.resolve("match"));
    }
```

**Step 7: Run tests**

Run: `./gradlew.bat test --tests "dev.laststand.command.*" --console=plain`
Expected: PASS. Then run the full suite: `./gradlew.bat test --console=plain` — PASS.

**Step 8: Commit**

```bash
git add src/main/java/dev/laststand/setup/SetupReport.java src/main/java/dev/laststand/setup/SetupService.java \
  src/main/java/dev/laststand/command/commands/SetupCommands.java src/main/java/dev/laststand/command/CommandDeps.java \
  src/main/java/dev/laststand/command/CommandManager.java src/test/java/dev/laststand/command/CommandTreeTest.java
git commit -m "feat: add SetupService, /laststand setup command and setup-only command tree"
```

---

## Task 10: Plugin boot refactor (setup mode + runtime start)

**Files:**
- Modify: `src/main/java/dev/laststand/LastStandPlugin.java`

No unit test covers plugin boot; compile + full suite + careful review of the diff.

**Step 1: Add fields**

```java
    private SetupService setup;
    private MapLifecycle lifecycle;
    private boolean runtimeStarted;
```
Add imports `dev.laststand.setup.SetupService;` and `dev.laststand.map.MapLifecycle;` (MapLifecycle already imported).

**Step 2: Replace `onEnable()`**

Replace the entire existing `onEnable()` body (from `saveDefaultConfig();` down to the final `getLogger().info("Active map: ...")` line) with:

```java
    @Override
    public void onEnable() {
        saveDefaultConfig();
        catalog = new MapCatalog(this);
        lobby = new LobbyService(this);
        maps = new MapRegistry(this);
        maps.load(getConfig());
        try {
            worlds = MapWorldProviders.create(this, catalog);
        } catch (RuntimeException | LinkageError e) {
            getLogger().severe("Could not initialise map world provider: " + e.getMessage());
            getLogger().log(Level.SEVERE, "Map world provider failure", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        setup = new SetupService(this, lobby, maps, worlds);
        setup.onReady(this::completeSetup);
        registerCommands(false);
        if (!setup.isReady()) {
            getLogger().warning("Last Stand is not set up yet (" + setup.missingSummary()
                    + "). Run /laststand setup to create the lobby, worlds and configuration.");
            return;
        }
        setup.loadExistingLobby();
        startRuntime();
    }

    /** Starts the runtime right after /laststand setup made the server ready. */
    public boolean completeSetup() {
        if (runtimeStarted) return true;
        if (!setup.isReady()) return false;
        return startRuntime();
    }

    /** Boots the full game runtime once the lobby and active map world exist. */
    private boolean startRuntime() {
        if (runtimeStarted) return true;
        try {
            lobby.validate();
        } catch (IllegalStateException e) {
            getLogger().severe("Lobby setup error: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        MapDefinition def;
        try {
            def = maps.active();
        } catch (Exception e) {
            getLogger().severe("No valid map found: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        World world;
        try {
            world = worlds.ensureWorld(def);
        } catch (Exception e) {
            getLogger().severe("Could not load map world for " + def.id() + ": " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        if (lobby.isLobbyWorld(def.worldName())) {
            getLogger().severe("Lobby world '" + lobby.worldName() + "' cannot be the active arena map");
            getServer().getPluginManager().disablePlugin(this);
            return false;
        }
        if (!worlds.hasSafePlayerSpawn(def, world)) {
            String msg = "Map " + def.id() + " has no safe surface for one of its player spawns near " + def.playerSpawn()
                    + ". Import a prebuilt world into maps/" + def.id() + "/world or pristine.zip, or fix player-spawns in map.yml";
            if (worlds.hasPristine(def)) {
                getLogger().severe(msg);
                getServer().getPluginManager().disablePlugin(this);
                return false;
            }
            getLogger().warning(msg + " (no pristine world found; enabling for setup/import only)");
        }
        // ... keep the existing body unchanged from `PackBootstrap.Result packed = PackBootstrap.init(this);`
        // down to `MapLifecycle lifecycle = new MapLifecycle(...)`, EXCEPT:
        //   - `if (!store.clearLeftoverBlocks(world)) { ... return; }` becomes `return false;`
        //   - the PacketEvents failure block `return;` becomes `return false;`
        //   - `MapLifecycle lifecycle = new MapLifecycle(...)` assigns the field: `lifecycle = new MapLifecycle(...)`
        //   - replace the old command registration block (CommandDeps/CommandManager/CommandDispatcher/getCommand)
        //     and the final log with:

        setup.bindRuntime(game, lifecycle);
        runtimeStarted = true;
        registerCommands(true);
        getLogger().info("Active map: " + def.id() + " (" + def.displayName() + ") world=" + world.getName()
                + " lobby=" + lobby.describe());
        return true;
    }

    private void registerCommands(boolean full) {
        CommandDeps deps = new CommandDeps(game, arena, zombies, maps, catalog, lifecycle, ammoBox, this, setup);
        CommandManager commands = full ? new CommandManager(deps) : CommandManager.setupOnly(deps);
        CommandDispatcher dispatcher = new CommandDispatcher(commands, this);
        var command = Objects.requireNonNull(getCommand("laststand"));
        command.setExecutor(dispatcher);
        command.setTabCompleter(dispatcher);
    }
```

The existing `MapLifecycle` local variable becomes a field assignment; the old `MapLifecycle lifecycle = new MapLifecycle(this, arena, zombies, game, store, maps, worlds, lockout, buildPieces, lobby);` line is replaced by `lifecycle = new MapLifecycle(this, arena, zombies, game, store, maps, worlds, lockout, buildPieces, lobby);`.

**Step 3: Verify**

Run: `./gradlew.bat build --console=plain`
Expected: BUILD SUCCESSFUL, all tests pass.

Also grep the file to confirm no stray `return;` remains in `startRuntime()`: `grep -n "return;" src/main/java/dev/laststand/LastStandPlugin.java` should show only onDisable-related stages (none inside startRuntime).

**Step 4: Commit**

```bash
git add src/main/java/dev/laststand/LastStandPlugin.java
git commit -m "feat: boot into setup mode until /laststand setup creates the lobby and map world"
```

---

## Task 11: Integration test + docs

**Files:**
- Modify: `src/integrationTest/java/dev/laststand/boot/PluginBootIT.java`
- Modify: `README.md`
- Modify: `CHANGELOG.md`
- Modify: `GAME_DESIGN.md`

**Step 1: Update `PluginBootIT.java`**

1. Add marker constant: `private static final String MARKER_SETUP_MODE = "Last Stand is not set up yet";`
2. Add `private static final Duration STEP_DEADLINE = Duration.ofMinutes(3);` and a record:

```java
    private record ConsoleStep(String command, String marker) {}
```
3. Change `boot(Path serverDir)` to `boot(Path serverDir, ConsoleStep... steps)` and, after the Phase 1 wait loop (before Phase 2's `stop` write), insert:

```java
        // Phase 1b: optional console steps (e.g. run /laststand setup and wait for its marker).
        for (ConsoleStep step : steps) {
            process.getOutputStream().write((step.command() + "\n").getBytes(StandardCharsets.UTF_8));
            process.getOutputStream().flush();
            long stepDeadline = System.nanoTime() + STEP_DEADLINE.toNanos();
            while (System.nanoTime() < stepDeadline) {
                if (processExitTimed(process)) break;
                if (containsLine(lines, step.marker())) break;
                if (FAILURE_MARKERS.stream().anyMatch(m -> containsLine(lines, m))) break;
                Thread.sleep(250);
            }
        }
```
4. Replace the two tests with:

```java
    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void freshServerEntersSetupModeAndSetupCommandBootsTheRuntime(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, null);
        BootResult result = boot(serverDir, new ConsoleStep("laststand setup", MARKER_ACTIVE_MAP));

        assertAll(
                () -> assertEquals(0, result.exitCode(), "clean shutdown expected\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_ENABLING)),
                        "plugin enable marker missing\n" + result.tail()),
                () -> assertTrue(containsLine(result.lines(), MARKER_SETUP_MODE),
                        "fresh server must boot into setup mode\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_ACTIVE_MAP)),
                        "setup command did not boot the runtime (Active map marker missing)\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_SERVER_DONE)),
                        "server 'Done' marker missing\n" + result.tail()),
                () -> assertTrue(result.lines().stream().anyMatch(l -> l.contains(MARKER_DISABLING)),
                        "clean disable marker missing\n" + result.tail()),
                () -> assertTrue(FAILURE_MARKERS.stream().noneMatch(m -> containsLine(result.lines(), m)),
                        "unexpected enable failure marker\n" + result.tail()));
    }

    @Test
    @Timeout(value = 14, unit = TimeUnit.MINUTES)
    void blankLobbyWorldStaysInSetupModeInsteadOfDisabling(@TempDir Path serverDir) throws Exception {
        assembleServer(serverDir, """
                lobby:
                  world: ""
                """);
        BootResult result = boot(serverDir);

        assertAll(
                () -> assertEquals(0, result.exitCode(), "clean shutdown expected\n" + result.tail()),
                () -> assertTrue(containsLine(result.lines(), MARKER_SETUP_MODE),
                        "expected setup-mode marker\n" + result.tail()),
                () -> assertTrue(result.lines().stream().noneMatch(l -> l.contains(MARKER_ACTIVE_MAP)),
                        "runtime must not start before setup\n" + result.tail()),
                () -> assertTrue(FAILURE_MARKERS.stream().noneMatch(m -> containsLine(result.lines(), m)),
                        "setup mode must not log fatal enable failures\n" + result.tail()));
    }
```
Note: in the first test, `boot()` waits for `MARKER_SERVER_DONE` in Phase 1, then Phase 1b sends `laststand setup`; console commands work without a leading slash. The `Active map: warehouse` line is logged by `startRuntime()`.

**Step 2: Compile the integration test**

Run: `./gradlew.bat compileIntegrationTestJava --console=plain`
Expected: BUILD SUCCESSFUL. (Running `integrationTest` is optional/explicit and needs network access to download Paper/PacketEvents/BetterModel into `build/it-cache`.)

**Step 3: README updates**

- Commands table: add a row near the top: `| /laststand setup [--reset] | One-command setup: creates the lobby world + structure, generates bundled map worlds with their builds, selects active-map and reports what was created/skipped; --reset wipes the plugin-owned lobby + active map world and rebuilds |`
- Features list: update the "Data-driven maps" bullet: bundled default is now `warehouse`; mention `/laststand setup`.
- Features list: add a bullet for the Warehouse map (large hall, gate, fixed waypoint path, raised base platform) and the `paths:`/`structure:` map keys.
- Installation step 3: rewrite to say a fresh server boots into setup mode and `/laststand setup` creates the lobby world + structure, installs the bundled `warehouse` map, generates its world with the warehouse build and selects it as `active-map`; subsequent boots load the existing worlds automatically.
- Remove the sentence claiming old `/laststand setup` is obsolete (line ~49) and replace with a note that `/laststand setup` is now the one-command bootstrap.
- Map file notes: document `paths:` (`id`, `waypoints`, `advance-radius` default 2.0), spawn-group `path:` binding (unknown path is rejected; groups without `path:` keep free pathfinding to the core) and optional `structure:` (`warehouse`).
- Map world generation section: replace the description of the starter layout with the new generic starter (flat floor + raised base platform) and note the warehouse structure.

**Step 4: CHANGELOG entry** — under `## [Unreleased]` → `### Added`, add bullets:

```markdown
- One-command setup: `/laststand setup [--reset]` (admin) bootstraps the whole game mode — creates the `laststand_lobby` void world with a built platform, perimeter wall and lit spawn, installs the bundled maps, generates missing map worlds with their builds, selects `active-map` and prints a `[created]`/`[loaded]`/`[skipped]`/`[set]` report. A server without a lobby or map world now boots into setup mode (the plugin stays enabled and only `/laststand setup` is available) instead of disabling; `--reset` wipes the plugin-owned lobby and active map world (marker-guarded) and rebuilds everything from defaults.
- Bundled "Warehouse" map (new default, replacing `testmap` on clean setups): a ~100×164 roofed hall with a south entrance gate, a clear central aisle, shelving rows, ceiling lights and a raised base platform with stairs; generated deterministically by `WarehouseGenerator` (`structure: warehouse`). The generic void starter is now a flat floor plus a raised base platform.
- Waypoint paths: maps declare `paths:` (`id`, `waypoints`, `advance-radius`) and spawn groups bind one with `path:`. Zombies spawned into a bound group follow the waypoints in order (`core.PathRoute`) and resume normal core attacks after the last one; groups without `path:` keep free pathfinding.
```

**Step 5: GAME_DESIGN.md note** — in section 17 "Current implementation notes", add a bullet:

```markdown
- `/laststand setup [--reset]` is the one-command bootstrap: it creates the dedicated lobby world and its structure, installs the bundled maps, generates their worlds with builds (the default `warehouse` map is generated by `WarehouseGenerator`) and selects `active-map`. Zombies in spawn groups bound to a map `path` follow that fixed waypoint route before attacking the base.
```

**Step 6: Commit**

```bash
git add src/integrationTest/java/dev/laststand/boot/PluginBootIT.java README.md CHANGELOG.md GAME_DESIGN.md
git commit -m "test/docs: cover setup mode in PluginBootIT and document setup, warehouse and paths"
```

---

## Task 12: Final verification

**Step 1: Full build gate**

Run: `./gradlew.bat build --console=plain`
Expected: BUILD SUCCESSFUL, all unit tests pass, `build/libs/LastStand-0.1.0.jar` produced.

**Step 2: Review the diff for the risky spots**

- `LastStandPlugin.startRuntime()` has no leftover `return;` statements and registers the full command tree exactly once at the end.
- `ZombieGoal.tick()` only attacks the core when `route == null || route.finished()`.
- `SetupService.run(false)` on a running server reports `[skipped]` for every stage and returns ok.
- `WarehouseGenerator` and `warehouse/map.yml` agree on coordinates: floor y=99, walls 100..119, roof 120, gate x∈[-2,2] y∈[100,103] at z=81, core `[0,102,-68]`, stairs z=-63 facing north, path waypoints `[0,100,72] → [0,100,20] → [0,100,-30] → [0,100,-58] → [0,102,-66]`.

**Step 3: Manual live checklist (documented for the operator; run `./gradlew.bat runServer` with PacketEvents + BetterModel in `run/plugins/`)**

1. Fresh `run/`: server boots with `Last Stand is not set up yet (...)`. `/laststand setup` reports `[created]` lobby + `[created] map 'warehouse'` + `[ready]`, and `Active map: warehouse` appears in the log.
2. Run `/laststand setup` again → all `[skipped]`, still ready.
3. `/laststand match start` → players spawn on the warehouse base platform facing south; zombies spawn at the gate and walk the aisle to the base; the HUD/menus work.
4. Wall off the aisle with build pieces → zombies claw through.
5. Restart the server → plugin boots straight to `Active map: warehouse` without setup (existing lobby world + warehouse world are loaded automatically).
6. `/laststand setup --reset` (lobby only) → `[deleted]` lobby + map, `[created]` again, `[ready]`; players end up in the rebuilt lobby.
7. Add round evidence under `test-results/` when gameplay behaviour changes (do not delete existing evidence).

**Step 4: Final commit (if any review fixes were needed)**

```bash
git add -A
git commit -m "fix: address final verification findings"
```
