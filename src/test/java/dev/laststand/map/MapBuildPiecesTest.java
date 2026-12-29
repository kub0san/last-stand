package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.core.PieceRules;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapBuildPiecesTest {
    private static List<PieceRules.Piece> parse(String yaml) {
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readBuildPieces(cfg, "testmap");
    }

    @Test void absentBuildPiecesIsNull() {
        assertNull(parse(""));
    }

    @Test void parsesNamesCaseInsensitivelyAndDropsDuplicates() {
        assertEquals(List.of(PieceRules.Piece.WALL,
                        PieceRules.Piece.RAMP,
                        PieceRules.Piece.FLOOR,
                        PieceRules.Piece.CORNER),
                parse("""
                        build:
                          pieces: [WALL, ramp, FLOOR, corner, wall]
                        """));
    }

    @Test void rejectsUnknownPieceName() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                build:
                  pieces: [WALL, DOOR]
                """));
    }

    @Test void rejectsNonListAndBlankEntries() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                build:
                  pieces: WALL
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                build:
                  pieces: [""]
                """));
    }

    @Test void emptyListIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                build:
                  pieces: []
                """));
    }

    @Test void buildPiecesDefaultsToAllWhenTheMapDeclaresNone() {
        MapDefinition def = new MapDefinition("testmap", "Test", "laststand_testmap",
                new Cuboid(new BlockPos(-5, 95, -55), new BlockPos(5, 115, 15)),
                new BlockPos(0, 100, 10), 1.8,
                new BlockPos(0, 100, 7), 0f,
                List.of(), List.of(),
                Map.of(), 110, null,
                new BlockPos(0, 100, 5), 0f);
        assertEquals(List.of(PieceRules.Piece.values()), def.buildPieces());
    }
}
