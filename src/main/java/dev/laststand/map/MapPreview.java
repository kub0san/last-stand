package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

/** Time-boxed particle wireframe previews of a map's bounds, spawns and regions. */
public final class MapPreview {
    private final JavaPlugin plugin;
    private final Map<UUID, BukkitTask> tasks = new HashMap<>();

    public MapPreview(JavaPlugin plugin) { this.plugin = plugin; }

    /** Shows the preview to {@code viewer} for {@code seconds} (clamped to 1..60). */
    public void start(Player viewer, MapDefinition def, int seconds) {
        start(viewer, def, seconds, List.of());
    }

    /** Shows the preview plus red markers for the given validation problems. */
    public void start(Player viewer, MapDefinition def, int seconds, List<MapProblem> problems) {
        start(viewer, def, seconds, problems, List.of());
    }

    /**
     * Shows the preview plus problem markers and the given zombie routes. Pass the map's full
     * {@link MapDefinition#paths()} for an all-paths preview or a singleton list for one route.
     * An empty {@code paths} list keeps the legacy bounds/spawn/problems preview unchanged.
     */
    public void start(Player viewer, MapDefinition def, int seconds, List<MapProblem> problems,
                      List<MapPath> paths) {
        stop(viewer);
        int limit = Math.max(1, Math.min(60, seconds)) * 20;
        List<MapProblem> shown = problems == null ? List.of() : List.copyOf(problems);
        List<MapPath> routes = paths == null ? List.of() : List.copyOf(paths);
        int[] age = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            age[0] += 4;
            if (age[0] > limit || !viewer.isValid()) {
                stop(viewer);
                return;
            }
            draw(viewer, def, shown, routes);
        }, 0, 4);
        tasks.put(viewer.getUniqueId(), task);
    }

    public void stop(Player viewer) {
        BukkitTask task = tasks.remove(viewer.getUniqueId());
        if (task != null) task.cancel();
    }

    public void stopAll() {
        tasks.values().forEach(BukkitTask::cancel);
        tasks.clear();
    }

    private void draw(Player viewer, MapDefinition def, List<MapProblem> problems, List<MapPath> paths) {
        World world = Bukkit.getWorld(def.worldName());
        if (world == null) return;
        box(world, def.bounds(), Color.WHITE);
        for (MapRegion r : def.regions()) box(world, r.bounds(), Color.AQUA);
        marker(world, def.core(), Color.ORANGE);
        marker(world, def.ammoBox(), Color.YELLOW);
        for (var spawn : def.playerSpawns()) marker(world, spawn.at(), Color.LIME);
        for (var group : def.spawnGroups()) {
            for (BlockPos loc : group.locations()) marker(world, loc, Color.RED);
        }
        drawRoutes(world, paths);
        // Only problem coordinates are overlaid; explicit no-build cuboids are intentionally not
        // drawn because MapDefinition.noBuild() merges many full-height automatic spawn pads.
        for (MapProblem problem : problems) {
            if (problem.at() != null) marker(world, problem.at(), Color.FUCHSIA);
        }
    }

    /** Route line colors cycled per path; waypoint marker colors cycle per waypoint index. */
    private static final Color[] ROUTE_COLORS = {
            Color.AQUA, Color.FUCHSIA, Color.LIME, Color.ORANGE, Color.YELLOW, Color.TEAL
    };
    private static final Color[] WAYPOINT_COLORS = {
            Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME, Color.AQUA,
            Color.FUCHSIA, Color.WHITE
    };

    /** Draws every route as a continuous polyline plus distinct per-index waypoint markers. */
    public static void drawRoutes(World world, List<MapPath> routes) {
        if (routes == null) return;
        for (int r = 0; r < routes.size(); r++) {
            MapPath route = routes.get(r);
            if (route == null || route.waypoints().isEmpty()) continue;
            Color lineColor = ROUTE_COLORS[Math.floorMod(r, ROUTE_COLORS.length)];
            polyline(world, route.waypoints(), lineColor);
            List<BlockPos> waypoints = route.waypoints();
            for (int i = 0; i < waypoints.size(); i++) {
                Color markerColor = WAYPOINT_COLORS[Math.floorMod(i, WAYPOINT_COLORS.length)];
                marker(world, waypoints.get(i), markerColor, 2.6f);
            }
        }
    }

    /** Draws a continuous dust polyline through the given integer points (one dust per block step). */
    public static void polyline(World world, List<BlockPos> points, Color color) {
        if (points == null || points.size() < 2) return;
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.4f);
        for (int i = 1; i < points.size(); i++) {
            line(world, points.get(i - 1), points.get(i), dust, 1);
        }
    }

    public static void marker(World world, BlockPos at, Color color) {
        marker(world, at, color, 2f);
    }

    /** Sized waypoint marker; size > 2 makes route nodes readable through the polyline. */
    public static void marker(World world, BlockPos at, Color color, float size) {
        Particle.DustOptions dust = new Particle.DustOptions(color, size);
        world.spawnParticle(Particle.DUST, at.x() + 0.5, at.y() + 0.5, at.z() + 0.5,
                1, 0, 0, 0, 0, dust);
    }

    public static void box(World world, Cuboid c, Color color) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        BlockPos a = c.min(), b = c.max();
        int span = Math.max(b.x() - a.x(), Math.max(b.y() - a.y(), b.z() - a.z()));
        int step = Math.max(1, span / 32);
        line(world, a, new BlockPos(b.x(), a.y(), a.z()), dust, step);
        line(world, a, new BlockPos(a.x(), b.y(), a.z()), dust, step);
        line(world, a, new BlockPos(a.x(), a.y(), b.z()), dust, step);
        line(world, new BlockPos(b.x(), b.y(), a.z()), new BlockPos(b.x(), a.y(), a.z()), dust, step);
        line(world, new BlockPos(b.x(), b.y(), a.z()), new BlockPos(a.x(), b.y(), a.z()), dust, step);
        line(world, new BlockPos(b.x(), a.y(), b.z()), new BlockPos(b.x(), b.y(), b.z()), dust, step);
        line(world, new BlockPos(b.x(), a.y(), b.z()), new BlockPos(a.x(), a.y(), b.z()), dust, step);
        line(world, new BlockPos(a.x(), b.y(), b.z()), new BlockPos(b.x(), b.y(), b.z()), dust, step);
        line(world, new BlockPos(a.x(), b.y(), b.z()), new BlockPos(a.x(), a.y(), b.z()), dust, step);
        line(world, b, new BlockPos(b.x(), b.y(), a.z()), dust, step);
        line(world, b, new BlockPos(a.x(), b.y(), b.z()), dust, step);
        line(world, b, new BlockPos(b.x(), a.y(), b.z()), dust, step);
    }

    private static void line(World world, BlockPos from, BlockPos to,
                             Particle.DustOptions dust, int step) {
        int dx = to.x() - from.x(), dy = to.y() - from.y(), dz = to.z() - from.z();
        int span = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        for (int i = 0; i <= span; i += step) {
            double t = span == 0 ? 0 : (double) i / span;
            world.spawnParticle(Particle.DUST,
                    from.x() + dx * t + 0.5, from.y() + dy * t + 0.5, from.z() + dz * t + 0.5,
                    1, 0, 0, 0, 0, dust);
        }
    }
}
