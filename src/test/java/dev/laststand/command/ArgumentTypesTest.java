package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.command.argument.ArgumentParseException;
import dev.laststand.command.argument.ArgumentType;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.command.argument.CommandArgs;
import dev.laststand.core.Modifier;
import dev.laststand.zombie.ZombieType;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ArgumentTypesTest {
    private CommandContext ctx;

    @BeforeEach
    void setUp() {
        ctx = new CommandContext(null, new CommandArgs(List.of()), null, null, null, null, null, null, null, null);
        ctx.usage(CommandMessages.usageLine("/laststand match start [dry]"));
    }

    @Test
    void literalParsesCaseInsensitively() {
        assertEquals("dry", ArgumentTypes.literal("dry").parse(ctx, "DRY"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.literal("dry").parse(ctx, "run"));
    }

    @Test
    void integerParsesWithinRange() {
        assertEquals(5, (int) ArgumentTypes.integer(1, 50).parse(ctx, "5"));
        assertEquals(-3, (int) ArgumentTypes.integer(-10, 10).parse(ctx, "-3"));
    }

    @Test
    void integerRejectsOutOfRange() {
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.integer(1, 50).parse(ctx, "0"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.integer(1, 50).parse(ctx, "51"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.integer(1, 50).parse(ctx, "999"));
    }

    @Test
    void integerRejectsNonNumbers() {
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.integer(1, 50).parse(ctx, "x"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.integer(1, 50).parse(ctx, "1.5"));
    }

    @Test
    void enumParsesCaseInsensitively() {
        assertEquals(Modifier.FOG, ArgumentTypes.enumType(Modifier.class).parse(ctx, "fog"));
        assertEquals(Modifier.CLIMBERS, ArgumentTypes.enumType(Modifier.class).parse(ctx, "CLIMBERS"));
        assertEquals(ZombieType.BOSS, ArgumentTypes.enumType(ZombieType.class).parse(ctx, "boss"));
    }

    @Test
    void enumRejectsUnknownValues() {
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.enumType(Modifier.class).parse(ctx, "nope"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.enumType(ZombieType.class).parse(ctx, "dragon"));
    }

    @Test
    void mapIdRejectsInvalidIdentifiers() {
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.mapId().parse(ctx, "../escape"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.mapId().parse(ctx, "bad id!"));
        assertThrows(ArgumentParseException.class, () -> ArgumentTypes.mapId().parse(ctx, ""));
        assertEquals("good-map_1", ArgumentTypes.mapId().parse(ctx, "Good-Map_1"));
        assertEquals("upper", ArgumentTypes.mapId().parse(ctx, "UPPER"));
    }

    @Test
    void suggestionsAreLowercaseEnumNames() {
        ArgumentType<Modifier> modifier = ArgumentTypes.enumType(Modifier.class);
        assertEquals(List.of("none", "fog", "swarm", "climbers"), modifier.suggest(ctx, ""));
        assertEquals(List.of("fog"), CommandArgs.matching(modifier.suggest(ctx, ""), "F"));
    }

    @Test
    void choicesAcceptCaseInsensitiveMembersAndSuggestMatching() {
        ArgumentType<String> weapon = ArgumentTypes.choices(List.of("m9", "m1911", "m203"));
        assertEquals("m1911", weapon.parse(ctx, "M1911"));
        assertThrows(ArgumentParseException.class, () -> weapon.parse(ctx, "rpg"));
        assertEquals(List.of("m203"), weapon.suggest(ctx, "m2"));
        assertEquals(List.of("m1911", "m203", "m9"), weapon.suggest(ctx, "M"));
    }
}
