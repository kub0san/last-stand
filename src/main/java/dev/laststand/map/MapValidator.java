package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.map.MapDefinition.SpawnSurface;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Semantic validation of an already-parsed {@link MapDefinition}: containment, required
 * collections, world-name conflicts and live surface safety.
 *
 * <p>The parser ({@link MapDefinition#load}) owns syntax/schema validation and already rejects
 * many of these cases; these checks are the command/studio gate and remain defensive for
 * definitions assembled in memory. Pure data checks live in {@link #validateData} (no Bukkit
 * server access); {@link #validate} adds checks against the currently loaded world.
 */
public final class MapValidator {

    private final JavaPlugin plugin;
    private final MapRegistry registry;

    public MapValidator(JavaPlugin plugin, MapRegistry registry) {
        this.plugin = plugin;
        this.registry = registry;
    }

    /**
     * Pure data validation.
     *
     * @param def               the map to check
     * @param others            all loaded maps (used for cross-map world-name conflicts; may include def)
     * @param primaryWorldName  the server's primary world name, or null when unavailable
     */
    public static List<MapProblem> validateData(MapDefinition def, Collection<MapDefinition> others,
                                                String primaryWorldName) {
        List<MapProblem> problems = new ArrayList<>();

        if (!def.bounds().contains(def.core())) {
            problems.add(MapProblem.error("objectives.core.at", def.core(), "core is outside bounds"));
        }

        for (int i = 0; i < def.playerSpawns().size(); i++) {
            BlockPos at = def.playerSpawns().get(i).at();
            if (!def.bounds().contains(at)) {
                problems.add(MapProblem.error("player-spawns.locations[" + i + "].at", at,
                        "player spawn " + i + " is outside bounds"));
            }
        }

        if (def.spawnGroups().isEmpty()) {
            problems.add(MapProblem.error("spawn-groups", null, "no spawn groups"));
        }
        if (def.buildMaterials().isEmpty()) {
            problems.add(MapProblem.error("build.materials", null, "no build materials"));
        }

        String worldName = def.worldName();
        if (worldName == null || worldName.isBlank()) {
            problems.add(MapProblem.error("world.name", null, "world name is missing"));
        } else if (primaryWorldName != null && worldName.equalsIgnoreCase(primaryWorldName)) {
            problems.add(MapProblem.error("world.name", null, "world name points at primary server world"));
        }

        if (others != null) {
            for (MapDefinition other : others) {
                if (!other.id().equals(def.id()) && worldName != null
                        && other.worldName().equalsIgnoreCase(worldName)) {
                    problems.add(MapProblem.error("world.name", null,
                            "world name conflicts with map " + other.id()));
                }
            }
        }

        for (SpawnGroup g : def.spawnGroups()) {
            if (g.locations().isEmpty()) {
                problems.add(MapProblem.error("spawn-groups." + g.id() + ".locations", null,
                        "spawn group " + g.id() + " has no locations"));
            }
            if (g.weight() <= 0) {
                problems.add(MapProblem.error("spawn-groups." + g.id() + ".weight", null,
                        "spawn group " + g.id() + " has invalid weight"));
            }
            for (BlockPos loc : g.locations()) {
                if (!def.bounds().contains(loc)) {
                    problems.add(MapProblem.error("spawn-groups." + g.id() + ".locations", loc,
                            "spawn " + g.id() + " location outside bounds: " + loc));
                }
            }
        }
        return problems;
    }

    /** Full validation including live surface checks when the map world is loaded. */
    public List<MapProblem> validate(MapDefinition def) {
        String primary = primaryWorldName();
        Collection<MapDefinition> others = registry == null ? List.of() : registry.all();
        List<MapProblem> problems = new ArrayList<>(validateData(def, others, primary));

        World world = null;
        if (plugin != null && plugin.getServer() != null && def.worldName() != null) {
            world = plugin.getServer().getWorld(def.worldName());
        }
        if (world != null) {
            addSurfaceChecks(def, world, problems);
        } else {
            problems.add(MapProblem.warning("world", null,
                    "world '" + def.worldName() + "' is not loaded; surface checks skipped"));
        }
        return problems;
    }

    /** Live ground/headroom checks for every player and zombie spawn. */
    static void addSurfaceChecks(MapDefinition def, World world, List<MapProblem> problems) {
        SpawnSurface surface = def.playerSurface();
        for (int i = 0; i < def.playerSpawns().size(); i++) {
            BlockPos spawn = def.playerSpawns().get(i).at();
            int py = MapWorldSupport.surfaceY(world, spawn.x(), spawn.z(), spawn.y(),
                    surface.maxDrop(), surface.maxRise(), surface.headroom());
            if (py == Integer.MIN_VALUE) {
                problems.add(MapProblem.error("player-spawns.locations[" + i + "]", spawn,
                        "player spawn " + i + " has no safe surface near " + spawn));
            }
        }
        for (SpawnGroup g : def.spawnGroups()) {
            for (BlockPos loc : g.locations()) {
                int y = MapWorldSupport.surfaceY(world, loc.x(), loc.z(), loc.y(),
                        g.maxDrop(), g.maxRise(), g.headroom());
                if (y == Integer.MIN_VALUE) {
                    problems.add(MapProblem.error("spawn-groups." + g.id(), loc,
                            "spawn " + g.id() + " has no safe surface at " + loc));
                } else if (Math.abs(y - loc.y()) > g.tolerance()) {
                    problems.add(MapProblem.error("spawn-groups." + g.id(), loc,
                            "spawn " + g.id() + " surface Y " + y + " differs from configured Y "
                                    + loc.y() + " by more than tolerance " + g.tolerance()));
                }
            }
        }
    }

    private String primaryWorldName() {
        if (plugin == null || plugin.getServer() == null) return null;
        List<World> worlds = plugin.getServer().getWorlds();
        return worlds == null || worlds.isEmpty() ? null : worlds.get(0).getName();
    }
}
