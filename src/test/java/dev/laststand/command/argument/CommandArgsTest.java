package dev.laststand.command.argument;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.Modifier;
import java.util.List;
import org.junit.jupiter.api.Test;

class CommandArgsTest {
    @Test
    void matchingFiltersByPrefixIgnoringCase() {
        assertEquals(List.of("spawn", "status"), CommandArgs.matching(List.of("wall", "spawn", "status"), "S"));
    }

    @Test
    void matchingEmptyPrefixReturnsEveryOptionSorted() {
        assertEquals(List.of("spawn", "status", "wall"),
                CommandArgs.matching(List.of("wall", "spawn", "status"), ""));
    }

    @Test
    void matchingNoMatchReturnsEmptyList() {
        assertEquals(List.of(), CommandArgs.matching(List.of("wall", "spawn"), "x"));
    }

    @Test
    void matchingLowercasesMixedCaseOptions() {
        assertEquals(List.of("oak_planks"), CommandArgs.matching(List.of("OAK_PLANKS"), "oak"));
    }

    @Test
    void namesLowercasesEnumConstants() {
        assertEquals(List.of("none", "fog", "swarm", "climbers"), CommandArgs.names(Modifier.values()));
    }

    @Test
    void intsBuildsInclusiveRange() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8"), CommandArgs.ints(1, 8));
    }
}
