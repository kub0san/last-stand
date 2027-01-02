package dev.laststand.map.author;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import org.junit.jupiter.api.Test;

class WaypointRecorderTest {

    @Test
    void alwaysTakesFirstSampleAndRejectsNull() {
        assertTrue(WaypointRecorder.shouldSample(null, new BlockPos(0, 64, 0)));
        assertFalse(WaypointRecorder.shouldSample(new BlockPos(0, 64, 0), null));
    }

    @Test
    void ignoresDuplicatePositions() {
        BlockPos p = new BlockPos(3, 64, -2);
        assertFalse(WaypointRecorder.shouldSample(p, p));
    }

    @Test
    void samplesHorizontalMovementAtTwoBlocks() {
        BlockPos last = new BlockPos(0, 64, 0);
        assertFalse(WaypointRecorder.shouldSample(last, new BlockPos(1, 64, 0)));
        assertTrue(WaypointRecorder.shouldSample(last, new BlockPos(2, 64, 0)));
        assertTrue(WaypointRecorder.shouldSample(last, new BlockPos(1, 64, 2)));
    }

    @Test
    void samplesEveryVerticalStepForStairs() {
        BlockPos last = new BlockPos(0, 64, 0);
        assertTrue(WaypointRecorder.shouldSample(last, new BlockPos(0, 65, 0)));
        assertTrue(WaypointRecorder.shouldSample(last, new BlockPos(1, 65, 1)));
    }
}
