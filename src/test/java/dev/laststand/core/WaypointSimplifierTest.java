package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class WaypointSimplifierTest {

    private static BlockPos p(int x, int y, int z) {
        return new BlockPos(x, y, z);
    }

    private static List<BlockPos> lineX(int x0, int x1, int y, int z) {
        List<BlockPos> pts = new ArrayList<>();
        for (int x = x0; x <= x1; x++) pts.add(p(x, y, z));
        return pts;
    }

    private static void assertNoConsecutiveDuplicates(List<BlockPos> out) {
        for (int i = 1; i < out.size(); i++) {
            assertNotEquals(out.get(i - 1), out.get(i),
                    "consecutive duplicate at " + (i - 1) + ": " + out.get(i));
        }
    }

    private static void assertWithinInputBox(List<BlockPos> raw, List<BlockPos> out) {
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos q : raw) {
            minX = Math.min(minX, q.x()); minY = Math.min(minY, q.y()); minZ = Math.min(minZ, q.z());
            maxX = Math.max(maxX, q.x()); maxY = Math.max(maxY, q.y()); maxZ = Math.max(maxZ, q.z());
        }
        for (BlockPos q : out) {
            assertTrue(q.x() >= minX && q.x() <= maxX
                            && q.y() >= minY && q.y() <= maxY
                            && q.z() >= minZ && q.z() <= maxZ,
                    "output point " + q + " outside input box "
                            + p(minX, minY, minZ) + ".." + p(maxX, maxY, maxZ));
        }
    }

    @Test
    void emptyAndSingleInputs() {
        assertEquals(List.of(), WaypointSimplifier.simplify(List.of(), 1.0, 6));
        assertEquals(List.of(p(3, 64, 5)), WaypointSimplifier.simplify(List.of(p(3, 64, 5)), 1.0, 6));
        assertEquals(List.of(), WaypointSimplifier.simplify(null, 1.0, 6));
    }

    @Test
    void collapsesStraightRunThenSubdividesToMaxSpacing() {
        List<BlockPos> raw = lineX(0, 20, 64, 0);
        List<BlockPos> out = WaypointSimplifier.simplify(raw, 1.0, 6);

        // Collinear run collapses to endpoints, then 20 blocks split into four equal 5-block pieces.
        assertEquals(List.of(p(0, 64, 0), p(5, 64, 0), p(10, 64, 0), p(15, 64, 0), p(20, 64, 0)), out);
        for (int i = 1; i < out.size(); i++) {
            double gap = distance(out.get(i - 1), out.get(i));
            assertTrue(gap <= 6.0 + 1e-9, "gap " + gap + " exceeds maxSpacing at " + i);
        }
    }

    @Test
    void rightAngleCornerIsRetained() {
        List<BlockPos> raw = new ArrayList<>(lineX(0, 10, 64, 0));
        for (int z = 1; z <= 10; z++) raw.add(p(10, 64, z));

        List<BlockPos> out = WaypointSimplifier.simplify(raw, 1.0, 6);

        assertTrue(out.contains(p(10, 64, 0)), "the 90-degree corner must survive RDP: " + out);
        assertEquals(p(0, 64, 0), out.get(0));
        assertEquals(p(10, 64, 10), out.get(out.size() - 1));
        // Subdivision of the two 10-block legs inserts midpoints without losing the corner.
        assertTrue(out.contains(p(5, 64, 0)));
        assertTrue(out.contains(p(10, 64, 5)));
        assertNoConsecutiveDuplicates(out);
    }

    @Test
    void diagonalStairClimbKeepsIntermediateY() {
        // Block-by-block stair samples are collinear in 3D, so RDP keeps only the endpoints;
        // subdivision must re-interpolate the Y ramp rather than flattening it.
        List<BlockPos> stairs = new ArrayList<>();
        for (int i = 0; i <= 10; i++) stairs.add(p(0, i, i));

        List<BlockPos> out = WaypointSimplifier.simplify(stairs, 1.0, 6);

        assertEquals(List.of(p(0, 0, 0), p(0, 3, 3), p(0, 7, 7), p(0, 10, 10)), out);
        for (int i = 1; i < out.size(); i++) {
            assertTrue(out.get(i).y() > out.get(i - 1).y(), "Y must keep climbing: " + out);
        }
        assertTrue(out.stream().anyMatch(q -> q.y() > 0 && q.y() < 10),
                "intermediate stair Y values must survive spacing: " + out);
    }

    @Test
    void verticalClimbIsSubdividedByY() {
        List<BlockPos> climb = new ArrayList<>();
        for (int y = 0; y <= 12; y++) climb.add(p(0, y, 0));

        List<BlockPos> out = WaypointSimplifier.simplify(climb, 1.0, 6);

        assertEquals(List.of(p(0, 0, 0), p(0, 6, 0), p(0, 12, 0)), out);
    }

    @Test
    void repeatedPointsAreRemovedAndOutputStaysInInputBox() {
        List<BlockPos> raw = new ArrayList<>();
        raw.add(p(0, 64, 0));
        raw.add(p(0, 64, 0));
        for (int x = 1; x <= 8; x++) raw.add(p(x, 64, 0));
        raw.add(p(8, 64, 0));
        raw.add(p(8, 65, 1));
        raw.add(p(8, 66, 2));
        for (int z = 3; z <= 12; z++) raw.add(p(8, 66, z));
        raw.add(p(8, 66, 12));

        List<BlockPos> out = WaypointSimplifier.simplify(raw, 1.0, 6);

        assertNoConsecutiveDuplicates(out);
        assertWithinInputBox(raw, out);
        assertEquals(p(0, 64, 0), out.get(0));
        assertEquals(p(8, 66, 12), out.get(out.size() - 1));
    }

    @Test
    void shortWindingRouteKeepsEveryTurn() {
        List<BlockPos> raw = List.of(
                p(0, 64, 0), p(1, 64, 0), p(2, 64, 0),
                p(2, 65, 1), p(2, 66, 2),
                p(3, 66, 2), p(4, 66, 2));

        List<BlockPos> out = WaypointSimplifier.simplify(raw, 1.0, 6);

        // Every segment is shorter than maxSpacing, so subdivision changes nothing; RDP with
        // epsilon 1 must keep the stair turn since it deviates from the start-end line.
        assertTrue(out.contains(p(2, 66, 2)), out.toString());
        assertNoConsecutiveDuplicates(out);
        assertWithinInputBox(raw, out);
    }

    private static double distance(BlockPos a, BlockPos b) {
        double dx = a.x() - b.x(), dy = a.y() - b.y(), dz = a.z() - b.z();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
}
