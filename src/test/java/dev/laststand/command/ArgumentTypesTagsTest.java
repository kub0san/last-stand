package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.laststand.command.argument.ArgumentTypes;
import java.util.List;
import org.junit.jupiter.api.Test;

class ArgumentTypesTagsTest {

    @Test
    void parsesCommaTagsAndStripsPrefix() {
        List<String> tags = ArgumentTypes.tags().parse(null, "tags=path,entrance");
        assertEquals(List.of("PATH", "ENTRANCE"), tags);
    }

    @Test
    void uppercasesTrimsAndDeduplicates() {
        List<String> tags = ArgumentTypes.tags().parse(null, " a , b , a ");
        assertEquals(List.of("A", "B"), tags);
    }
}
