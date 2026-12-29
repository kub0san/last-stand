package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.PieceRules.Facing;
import dev.laststand.core.PieceRules.Piece;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PieceRulesTest {
    private static final BlockPos ORIGIN = new BlockPos(0, 0, 0);

    @Test void wallIsTwoWideThreeHigh() {
        List<BlockPos> wall = PieceRules.offsets(Piece.WALL, Facing.SOUTH, ORIGIN);
        assertEquals(6, wall.size());
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0),
                new BlockPos(0, 1, 0), new BlockPos(1, 1, 0),
                new BlockPos(0, 2, 0), new BlockPos(1, 2, 0)), wall);
    }

    @Test void wallTurnsWithFacing() {
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(-1, 0, 0),
                new BlockPos(0, 1, 0), new BlockPos(-1, 1, 0),
                new BlockPos(0, 2, 0), new BlockPos(-1, 2, 0)),
                PieceRules.offsets(Piece.WALL, Facing.NORTH, ORIGIN));
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(0, 0, -1),
                new BlockPos(0, 1, 0), new BlockPos(0, 1, -1),
                new BlockPos(0, 2, 0), new BlockPos(0, 2, -1)),
                PieceRules.offsets(Piece.WALL, Facing.EAST, ORIGIN));
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(0, 0, 1),
                new BlockPos(0, 1, 0), new BlockPos(0, 1, 1),
                new BlockPos(0, 2, 0), new BlockPos(0, 2, 1)),
                PieceRules.offsets(Piece.WALL, Facing.WEST, ORIGIN));
    }

    @Test void rampStepsUpAwayFromThePlayer() {
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0),
                new BlockPos(0, 1, 1), new BlockPos(1, 1, 1)),
                PieceRules.offsets(Piece.RAMP, Facing.SOUTH, ORIGIN));
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(-1, 0, 0),
                new BlockPos(0, 1, -1), new BlockPos(-1, 1, -1)),
                PieceRules.offsets(Piece.RAMP, Facing.NORTH, ORIGIN));
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(0, 0, 1),
                new BlockPos(-1, 1, 0), new BlockPos(-1, 1, 1)),
                PieceRules.offsets(Piece.RAMP, Facing.WEST, ORIGIN));
        assertEquals(List.of(new BlockPos(0, 0, 0), new BlockPos(0, 0, -1),
                new BlockPos(1, 1, 0), new BlockPos(1, 1, -1)),
                PieceRules.offsets(Piece.RAMP, Facing.EAST, ORIGIN));
    }

    @Test void floorIsFlat2x2WhateverTheFacing() {
        List<BlockPos> floor = List.of(new BlockPos(0, 0, 0), new BlockPos(0, 0, 1),
                new BlockPos(1, 0, 0), new BlockPos(1, 0, 1));
        for (Facing facing : Facing.values()) {
            assertEquals(4, PieceRules.offsets(Piece.FLOOR, facing, ORIGIN).size());
            assertTrue(PieceRules.offsets(Piece.FLOOR, facing, ORIGIN).containsAll(floor));
        }
    }

    @Test void cornerIsTheTwoDiagonalBlocksOfThe2x2Square() {
        List<BlockPos> corner = List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 1));
        for (Facing facing : Facing.values()) {
            assertEquals(2, PieceRules.offsets(Piece.CORNER, facing, ORIGIN).size());
            assertEquals(corner, PieceRules.offsets(Piece.CORNER, facing, ORIGIN));
        }
    }

    @Test void offsetsAreRelativeToTheAnchor() {
        List<BlockPos> wall = PieceRules.offsets(Piece.WALL, Facing.SOUTH, new BlockPos(10, 64, -5));
        assertEquals(new BlockPos(10, 64, -5), wall.getFirst());
        assertTrue(wall.contains(new BlockPos(11, 66, -5)));
    }

    @Test void facingFollowsTheYaw() {
        assertEquals(Facing.SOUTH, Facing.of(0));
        assertEquals(Facing.WEST, Facing.of(90));
        assertEquals(Facing.NORTH, Facing.of(180));
        assertEquals(Facing.EAST, Facing.of(270));
        assertEquals(Facing.EAST, Facing.of(-90));
        assertEquals(Facing.SOUTH, Facing.of(360));
    }

    @Test void piecesCycleWallRampFloorCorner() {
        assertEquals(Piece.RAMP, Piece.WALL.next());
        assertEquals(Piece.FLOOR, Piece.RAMP.next());
        assertEquals(Piece.CORNER, Piece.FLOOR.next());
        assertEquals(Piece.WALL, Piece.CORNER.next());
    }

    @Test void materialIsTheMostPlentifulWhitelistedOne() {
        Map<String, Integer> counts = Map.of("OAK_PLANKS", 3, "COBBLESTONE", 8, "DIRT", 64);
        assertEquals("COBBLESTONE", PieceRules.material(counts, List.of("OAK_PLANKS", "COBBLESTONE")));
    }

    @Test void materialTiesGoToTheFirstInOrder() {
        Map<String, Integer> counts = Map.of("OAK_PLANKS", 5, "COBBLESTONE", 5);
        assertEquals("OAK_PLANKS", PieceRules.material(counts, List.of("OAK_PLANKS", "COBBLESTONE")));
        assertEquals("COBBLESTONE", PieceRules.material(counts, List.of("COBBLESTONE", "OAK_PLANKS")));
    }

    @Test void materialIsNullWhenNothingWhitelistedIsHeld() {
        assertNull(PieceRules.material(Map.of(), List.of("OAK_PLANKS")));
        assertNull(PieceRules.material(Map.of("DIRT", 64), List.of("OAK_PLANKS")));
    }
}
