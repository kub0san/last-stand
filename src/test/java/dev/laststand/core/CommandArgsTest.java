package dev.laststand.core;

import static org.junit.jupiter.api.Assertions.*;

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
    void enumAtFindsConstantIgnoringCase() {
        assertEquals(Modifier.FOG, CommandArgs.enumAt(Modifier.class, new String[]{"FOG"}, 0));
        assertEquals(Modifier.CLIMBERS, CommandArgs.enumAt(Modifier.class, new String[]{"x", "climbers"}, 1));
    }

    @Test
    void enumAtThrowsForUnknownConstant() {
        assertThrows(IllegalArgumentException.class,
                () -> CommandArgs.enumAt(Modifier.class, new String[]{"nope"}, 0));
    }

    @Test
    void intAtParsesSignedNumbers() {
        assertEquals(-30, CommandArgs.intAt(new String[]{"-30"}, 0));
        assertEquals(8, CommandArgs.intAt(new String[]{"8"}, 0));
    }

    @Test
    void intAtThrowsForMissingArgument() {
        assertThrows(ArrayIndexOutOfBoundsException.class, () -> CommandArgs.intAt(new String[]{}, 1));
    }

    @Test
    void intAtThrowsForNonNumber() {
        assertThrows(NumberFormatException.class, () -> CommandArgs.intAt(new String[]{"x"}, 0));
    }

    @Test
    void intsBuildsInclusiveRange() {
        assertEquals(List.of("1", "2", "3", "4", "5", "6", "7", "8"), CommandArgs.ints(1, 8));
    }
}
