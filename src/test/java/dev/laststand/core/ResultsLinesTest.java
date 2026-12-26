package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class ResultsLinesTest {
    @Test
    void victoryAndDefeatSummariesIncludeRoundBaseAndContributions() {
        ResultsLines.Summary victory = new ResultsLines.Summary(true, 15, 15, 420, 1000,
                12, 3, List.of(new ResultsLines.PlayerStat("Alex", 7, 2),
                        new ResultsLines.PlayerStat("Sam", 5, 1)));
        List<String> lines = ResultsLines.lines(victory);
        assertEquals("Last Stand - VICTORY", lines.get(0));
        assertTrue(lines.contains("Round 15/15 | Base 420/1000"));
        assertTrue(lines.contains("Kills 12 | Revives 3"));
        assertTrue(lines.contains("Alex: 7 kills, 2 revives"));
        assertTrue(lines.contains("Sam: 5 kills, 1 revives"));

        ResultsLines.Summary defeat = new ResultsLines.Summary(false, 4, 15, 0, 1000,
                0, 0, List.of());
        List<String> defeatLines = ResultsLines.lines(defeat);
        assertEquals("Last Stand - DEFEAT", defeatLines.get(0));
        assertTrue(defeatLines.contains("Round 4/15 | Base 0/1000"));
        assertEquals(3, defeatLines.size());
    }
}
