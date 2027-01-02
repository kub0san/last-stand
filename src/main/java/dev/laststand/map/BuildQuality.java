package dev.laststand.map;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.Material;

/**
 * Objective quality checks over a {@link Blueprint}, mirroring the "automated quality checks"
 * from the building workflow: zombie path clearance, walkable reachability (entrances, stairs,
 * base), floating-block detection, block-state sanity (doors, stairs, slabs, trapdoors, lanterns,
 * connected shapes), forbidden blocks (unwaxed copper, gravity blocks, powered lamps) and a
 * symmetry score. Pure Java so every check runs in unit tests and in the blueprint export tool.
 */
public final class BuildQuality {
    private BuildQuality() {}

    public record Report(int blocks, int components, int largestComponent, double symmetry,
                         List<String> issues) {
        public boolean clean() { return issues.isEmpty(); }
    }

    /** Runs every structural check and returns the combined report. */
    public static Report inspect(Blueprint bp, List<MapPath> paths, List<BlockPos> walkFrom,
                                 List<BlockPos> walkTo, int symmetryAxisX) {
        List<String> issues = new ArrayList<>();
        issues.addAll(stateIssues(bp));
        issues.addAll(forbiddenBlocks(bp));
        issues.addAll(pathIssues(bp, paths));
        for (BlockPos from : walkFrom) {
            for (BlockPos to : walkTo) {
                if (!canWalk(bp, from, to)) issues.add("unwalkable: " + from + " -> " + to);
            }
        }
        List<List<BlockPos>> comps = components(bp);
        int largest = 0;
        for (List<BlockPos> c : comps) largest = Math.max(largest, c.size());
        for (List<BlockPos> c : comps) {
            if (c.size() < largest) {
                BlockPos p = c.get(0);
                issues.add("floating component of " + c.size() + " block(s) at " + p);
            }
        }
        return new Report(bp.size(), comps.size(), largest, symmetry(bp, symmetryAxisX), issues);
    }

    // ---- paths ----

    /** Checks that every waypoint and every horizontal segment between waypoints is clear at feet and head height. */
    public static List<String> pathIssues(Blueprint bp, List<MapPath> paths) {
        List<String> issues = new ArrayList<>();
        for (MapPath path : paths) {
            List<BlockPos> wps = path.waypoints();
            for (int i = 0; i < wps.size(); i++) {
                BlockPos p = wps.get(i);
                checkStanding(bp, p, "path " + path.id() + " waypoint " + i, issues);
                if (i == 0) continue;
                BlockPos prev = wps.get(i - 1);
                if (prev.y() != p.y()) {
                    int horizontal = Math.abs(prev.x() - p.x()) + Math.abs(prev.z() - p.z());
                    if (horizontal > 3) {
                        issues.add("path " + path.id() + " segment " + (i - 1) + "->" + i
                                + " changes height across " + horizontal + " blocks");
                    }
                    continue;
                }
                int steps = Math.max(Math.abs(p.x() - prev.x()), Math.abs(p.z() - prev.z()));
                for (int s = 1; s < steps; s++) {
                    int x = prev.x() + Integer.signum(p.x() - prev.x()) * s;
                    int z = prev.z() + Integer.signum(p.z() - prev.z()) * s;
                    checkStanding(bp, new BlockPos(x, p.y(), z), "path " + path.id() + " segment " + (i - 1) + "->" + i, issues);
                }
            }
        }
        return issues;
    }

    private static void checkStanding(Blueprint bp, BlockPos p, String where, List<String> issues) {
        if (bp.isSolid(p.x(), p.y(), p.z())) {
            issues.add(where + ": blocked at feet " + p + " by " + bp.materialAt(p.x(), p.y(), p.z()));
        }
        if (bp.isSolid(p.x(), p.y() + 1, p.z())) {
            issues.add(where + ": blocked at head " + p + " by " + bp.materialAt(p.x(), p.y() + 1, p.z()));
        }
        if (!bp.isSolid(p.x(), p.y() - 1, p.z())) {
            issues.add(where + ": no floor under " + p);
        }
    }

    // ---- walkability ----

    /** True when a mob-sized entity can walk from {@code from} to {@code to} (2-high clearance, 1-block steps). */
    public static boolean canWalk(Blueprint bp, BlockPos from, BlockPos to) {
        if (!standable(bp, from) || !standable(bp, to)) return false;
        Set<BlockPos> seen = new HashSet<>();
        Deque<BlockPos> queue = new ArrayDeque<>();
        queue.add(from);
        seen.add(from);
        int minY = Math.min(from.y(), to.y()) - 4;
        int maxY = Math.max(from.y(), to.y()) + 8;
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (p.equals(to)) return true;
            for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                // Same level, step up one, step down one.
                for (int dy : new int[]{0, 1, -1}) {
                    if (dy == 1 && bp.isSolid(p.x(), p.y() + 2, p.z())) continue; // headroom to jump
                    BlockPos n = new BlockPos(p.x() + d[0], p.y() + dy, p.z() + d[1]);
                    if (n.y() < minY || n.y() > maxY) continue;
                    if (!standable(bp, n)) continue;
                    if (dy != 0 && !bp.isPassable(p.x() + d[0], p.y() + (dy > 0 ? 2 : 0), p.z() + d[1])) continue;
                    if (seen.add(n)) queue.add(n);
                }
            }
        }
        return false;
    }

    private static boolean standable(Blueprint bp, BlockPos p) {
        return bp.isPassable(p.x(), p.y(), p.z())
                && bp.isPassable(p.x(), p.y() + 1, p.z())
                && bp.isSolid(p.x(), p.y() - 1, p.z());
    }

    // ---- components ----

    /** Connected components of placed blocks (6-neighbourhood). */
    public static List<List<BlockPos>> components(Blueprint bp) {
        Set<BlockPos> remaining = new HashSet<>(bp.blocks().keySet());
        List<List<BlockPos>> out = new ArrayList<>();
        while (!remaining.isEmpty()) {
            BlockPos start = remaining.iterator().next();
            List<BlockPos> comp = new ArrayList<>();
            Deque<BlockPos> queue = new ArrayDeque<>();
            queue.add(start);
            remaining.remove(start);
            while (!queue.isEmpty()) {
                BlockPos p = queue.poll();
                comp.add(p);
                for (int[] d : new int[][]{{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                    BlockPos n = new BlockPos(p.x() + d[0], p.y() + d[1], p.z() + d[2]);
                    if (remaining.remove(n)) queue.add(n);
                }
            }
            out.add(comp);
        }
        out.sort((a, b) -> Integer.compare(b.size(), a.size()));
        return out;
    }

    // ---- symmetry ----

    /** Fraction of blocks whose mirror across {@code axisX} is the same material (1.0 = perfect mirror). */
    public static double symmetry(Blueprint bp, int axisX) {
        if (bp.size() == 0) return 1.0;
        int matched = 0;
        for (Map.Entry<BlockPos, BlockSpec> e : bp.blocks().entrySet()) {
            BlockPos p = e.getKey();
            BlockPos mirror = new BlockPos(2 * axisX - p.x(), p.y(), p.z());
            BlockSpec other = bp.specAt(mirror.x(), mirror.y(), mirror.z());
            if (other != null && other.material() == e.getValue().material()) matched++;
        }
        return matched / (double) bp.size();
    }

    // ---- block states ----

    public static List<String> stateIssues(Blueprint bp) {
        List<String> issues = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockSpec> e : bp.blocks().entrySet()) {
            BlockPos p = e.getKey();
            BlockSpec spec = e.getValue();
            Material m = spec.material();
            Map<String, String> props = spec.propertyMap();
            String name = m.name();
            if (name.endsWith("_DOOR")) {
                String half = props.get("half");
                int otherY = "lower".equals(half) ? p.y() + 1 : "upper".equals(half) ? p.y() - 1 : p.y();
                BlockSpec other = bp.specAt(p.x(), otherY, p.z());
                String expectedOther = "lower".equals(half) ? "upper" : "lower";
                if (half == null || other == null || other.material() != m
                        || !expectedOther.equals(other.propertyMap().get("half"))) {
                    issues.add("unpaired door at " + p + " (" + name + ")");
                }
                if (!props.containsKey("facing")) issues.add("door without facing at " + p);
            } else if (name.endsWith("_STAIRS")) {
                if (!props.containsKey("facing")) issues.add("stairs without facing at " + p);
            } else if (name.endsWith("_SLAB")) {
                if (!props.containsKey("type")) issues.add("slab without type at " + p);
            } else if (name.endsWith("_TRAPDOOR")) {
                if (!props.containsKey("facing") || !props.containsKey("half")) issues.add("trapdoor state incomplete at " + p);
            } else if (m == Material.LANTERN || m == Material.SOUL_LANTERN) {
                if (!props.containsKey("hanging")) issues.add("lantern without hanging at " + p);
            } else if (Blueprint.isFence(m) || Blueprint.isWall(m) || Blueprint.isPane(m)) {
                if (props.isEmpty()) issues.add("unconnected " + name + " at " + p);
            }
        }
        return issues;
    }

    /** Blocks that must not appear in a generated layout (unwaxed copper, gravity blocks, lit-by-power lamps). */
    public static List<String> forbiddenBlocks(Blueprint bp) {
        List<String> issues = new ArrayList<>();
        for (Map.Entry<BlockPos, BlockSpec> e : bp.blocks().entrySet()) {
            Material m = e.getValue().material();
            String name = m.name();
            boolean unwaxedCopper = (name.contains("COPPER") && !name.startsWith("WAXED_") && name.contains("COPPER_"))
                    || name.equals("COPPER_BLOCK") || name.equals("EXPOSED_COPPER") || name.equals("WEATHERED_COPPER")
                    || name.equals("OXIDIZED_COPPER");
            if (unwaxedCopper) issues.add("unwaxed copper " + name + " at " + e.getKey());
            if (m == Material.GRAVEL || m == Material.SAND || m == Material.RED_SAND || name.endsWith("_CONCRETE_POWDER")) {
                issues.add("gravity block " + name + " at " + e.getKey());
            }
            if (m == Material.REDSTONE_LAMP || m == Material.TNT) {
                issues.add("stateful block " + name + " at " + e.getKey());
            }
        }
        return issues;
    }

    /** Material counts, sorted by descending frequency. */
    public static Map<Material, Integer> palette(Blueprint bp) {
        Map<Material, Integer> counts = new HashMap<>();
        for (BlockSpec spec : bp.blocks().values()) counts.merge(spec.material(), 1, Integer::sum);
        List<Map.Entry<Material, Integer>> sorted = new ArrayList<>(counts.entrySet());
        sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
        Map<Material, Integer> out = new java.util.LinkedHashMap<>();
        for (Map.Entry<Material, Integer> e : sorted) out.put(e.getKey(), e.getValue());
        return out;
    }

    /** Blocks placed inside a region, used by tests to assert local invariants. */
    public static int countIn(Blueprint bp, Cuboid region) {
        int n = 0;
        for (BlockPos p : bp.blocks().keySet()) if (region.contains(p)) n++;
        return n;
    }
}
