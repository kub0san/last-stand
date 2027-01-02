package dev.laststand.core;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Simplifies recorded route points for zombie paths: 3D Ramer–Douglas–Peucker (RDP) followed by
 * max-spacing subdivision that re-interpolates integer points along every retained segment.
 *
 * <p>The subdivision interpolates all three axes, so vertical motion (stairs/ramps) keeps
 * intermediate Y values instead of being flattened to segment endpoints. Pure Java: no Bukkit
 * types, safe to unit-test and to run on the server main thread over a few thousand samples.
 */
public final class WaypointSimplifier {

    private WaypointSimplifier() {}

    /**
     * @param raw        recorded block positions, in walk order (duplicates tolerated)
     * @param epsilon    RDP perpendicular-distance tolerance in blocks (≈1.0)
     * @param maxSpacing maximum distance between consecutive output points (≈5–6)
     * @return simplified, evenly-spaced integer waypoints; never null
     */
    public static List<BlockPos> simplify(List<BlockPos> raw, double epsilon, int maxSpacing) {
        if (raw == null || raw.isEmpty()) return List.of();

        // Drop consecutive duplicates up front so zero-length segments cannot perturb RDP.
        List<BlockPos> points = new ArrayList<>(raw.size());
        for (BlockPos p : raw) {
            if (p == null) continue;
            if (points.isEmpty() || !points.get(points.size() - 1).equals(p)) points.add(p);
        }
        if (points.isEmpty()) return List.of();
        if (points.size() == 1) return List.of(points.get(0));

        List<BlockPos> kept = rdp(points, Math.max(0.0, epsilon));
        return subdivide(kept, Math.max(1, maxSpacing));
    }

    /** Iterative 3D RDP; returns the kept points in their original order. */
    private static List<BlockPos> rdp(List<BlockPos> points, double epsilon) {
        int n = points.size();
        boolean[] keep = new boolean[n];
        keep[0] = true;
        keep[n - 1] = true;

        Deque<int[]> stack = new ArrayDeque<>();
        stack.push(new int[] {0, n - 1});
        while (!stack.isEmpty()) {
            int[] range = stack.pop();
            int first = range[0];
            int last = range[1];
            if (last <= first + 1) continue;

            BlockPos a = points.get(first);
            BlockPos b = points.get(last);
            double maxDistance = -1.0;
            int index = -1;
            for (int i = first + 1; i < last; i++) {
                double distance = perpendicularDistance(points.get(i), a, b);
                if (distance > maxDistance) {
                    maxDistance = distance;
                    index = i;
                }
            }
            // Strictly greater: points sitting exactly on the tolerance envelope are removable.
            if (index >= 0 && maxDistance > epsilon) {
                keep[index] = true;
                stack.push(new int[] {first, index});
                stack.push(new int[] {index, last});
            }
        }

        List<BlockPos> out = new ArrayList<>();
        for (int i = 0; i < n; i++) if (keep[i]) out.add(points.get(i));
        return out;
    }

    /** Distance from {@code p} to segment {@code a-b} in 3D. */
    private static double perpendicularDistance(BlockPos p, BlockPos a, BlockPos b) {
        double ax = a.x(), ay = a.y(), az = a.z();
        double dx = b.x() - ax, dy = b.y() - ay, dz = b.z() - az;
        double lengthSquared = dx * dx + dy * dy + dz * dz;
        double px = p.x() - ax, py = p.y() - ay, pz = p.z() - az;
        if (lengthSquared == 0.0) {
            return Math.sqrt(px * px + py * py + pz * pz);
        }
        double t = (px * dx + py * dy + pz * dz) / lengthSquared;
        t = Math.max(0.0, Math.min(1.0, t));
        double cx = ax + dx * t, cy = ay + dy * t, cz = az + dz * t;
        double ex = p.x() - cx, ey = p.y() - cy, ez = p.z() - cz;
        return Math.sqrt(ex * ex + ey * ey + ez * ez);
    }

    /**
     * Splits every retained segment into equal pieces no longer than {@code maxSpacing}, rounding
     * each interpolated coordinate to the nearest block. Equal pieces keep waypoint spacing even
     * on long straight lanes; all three axes are interpolated so ramps/stairs retain their Y ramp.
     */
    private static List<BlockPos> subdivide(List<BlockPos> points, int maxSpacing) {
        List<BlockPos> out = new ArrayList<>();
        out.add(points.get(0));
        for (int i = 1; i < points.size(); i++) {
            BlockPos a = points.get(i - 1);
            BlockPos b = points.get(i);
            double dx = b.x() - a.x(), dy = b.y() - a.y(), dz = b.z() - a.z();
            double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (length <= maxSpacing) {
                addDistinct(out, b);
                continue;
            }
            int pieces = (int) Math.ceil(length / maxSpacing);
            for (int k = 1; k <= pieces; k++) {
                double t = (double) k / pieces;
                int x = (int) Math.round(a.x() + dx * t);
                int y = (int) Math.round(a.y() + dy * t);
                int z = (int) Math.round(a.z() + dz * t);
                addDistinct(out, new BlockPos(x, y, z));
            }
        }
        return out;
    }

    private static void addDistinct(List<BlockPos> out, BlockPos p) {
        if (out.isEmpty() || !out.get(out.size() - 1).equals(p)) out.add(p);
    }
}
