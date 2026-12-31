package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DispatcherTest {
    private CommandManager manager;
    private CommandDispatcher dispatcher;
    private FakeSender sender;
    private final org.bukkit.command.Command bukkit = new org.bukkit.command.Command("laststand") {
        @Override public boolean execute(org.bukkit.command.CommandSender s, String l, String[] a) { return true; }
    };

    @BeforeEach
    void setUp() {
        manager = new CommandManager(new CommandDeps(null, null, null, null, null, null, null, null));
        dispatcher = new CommandDispatcher(manager, null);
        sender = new FakeSender("tester", true);
    }

    private String all(FakeSender s) {
        var ser = PlainTextComponentSerializer.plainText();
        StringBuilder b = new StringBuilder();
        for (var m : s.messages) b.append(ser.serialize((net.kyori.adventure.text.Component) m)).append('\n');
        return b.toString();
    }

    @Test
    void unknownRootCommandShowsFormattedHelpNotBukkitUsage() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"frobnicate"}));
        String all = all(sender);
        assertTrue(all.contains("Unknown command: frobnicate"));
        assertFalse(all.contains("Usage: /laststand help"));
    }

    @Test
    void unknownNestedCommandShowsGroupUsage() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"match", "frobnicate"}));
        String all = all(sender);
        assertTrue(all.contains("Unknown command: frobnicate"));
        assertTrue(all.contains("start"));
    }

    @Test
    void incompleteGroupPathShowsUsage() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"maps"}));
        String all = all(sender);
        assertTrue(all.contains("list"));
        assertTrue(all.contains("validate"));
    }

    @Test
    void bareLaststandShowsGeneralHelp() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[0]));
        String all = all(sender);
        assertTrue(all.contains("join"));
    }

    @Test
    void missingRequiredArgumentPrintsUsage() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"maps", "info"}));
        String all = all(sender);
        assertTrue(all.contains("Missing required argument"), all);
        assertTrue(all.contains("/laststand maps info <id>"));
    }

    @Test
    void unexpectedExtraArgumentsAreRejected() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"maps", "list", "extra"}));
        String all = all(sender);
        assertTrue(all.contains("Unexpected extra argument"), all);
    }

    @Test
    void invalidEnumValueIsRejected() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"match", "modifier", "dragon"}));
        String all = all(sender);
        assertTrue(all.contains("Unknown Modifier"), all);
    }

    @Test
    void outOfRangeIntegerIsRejectedNotClamped() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"zombies", "spawn", "walker", "999"}));
        String all = all(sender);
        assertTrue(all.contains("out of range"), all);
        assertFalse(all.contains("Spawned"));
    }

    @Test
    void invalidMapIdentifierIsRejected() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"maps", "select", "../evil"}));
        String all = all(sender);
        assertTrue(all.contains("Invalid map id"));
    }

    @Test
    void playerOnlyCommandRejectsConsole() {
        FakeSender console = new FakeSender("console", true);
        assertTrue(dispatcher.onCommand(console, bukkit, "laststand", new String[]{"join"}));
        String all = all(console);
        assertTrue(all.contains("Players only"));
    }

    @Test
    void unauthorizedSenderIsRefused() {
        FakeSender player = new FakeSender("player", false);
        assertTrue(dispatcher.onCommand(player, bukkit, "laststand", new String[]{"match", "start"}));
        String all = all(player);
        assertTrue(all.contains("No permission"));
    }

    @Test
    void unexpectedHandlerFailureReturnsGenericError() {
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"match", "stop"}));
        String all = all(sender);
        assertTrue(all.contains("An error occurred while executing this command"), all);
    }

    @Test
    void requiredArgumentAfterAnOptionalGapIsStillValidated() {
        CommandNode node = CommandNode.builder("probe")
                .arg("optional", dev.laststand.command.argument.ArgumentTypes.choices(java.util.List.of("a", "b")), false)
                .arg("required", dev.laststand.command.argument.ArgumentTypes.integer(1, 10))
                .handler(ctx -> {})
                .build();
        CommandContext ctx = dispatcher.context(sender, node, java.util.List.of(node), java.util.List.of());
        dev.laststand.command.argument.ArgumentParseException ex = assertThrows(
                dev.laststand.command.argument.ArgumentParseException.class,
                () -> CommandDispatcher.parse(node, java.util.List.of(), ctx));
        String error = PlainTextComponentSerializer.plainText().serialize(ex.component());
        assertTrue(error.contains("Missing required argument: <required>"), error);

        var parsed = CommandDispatcher.parse(node, java.util.List.of("a", "7"), ctx);
        assertEquals(7, parsed.getInt("required"));
    }

    @Test
    void dryFlagIsCaseInsensitiveLiteral() {
        // parse-only: executing start would need services; the literal gate rejects others first
        assertTrue(dispatcher.onCommand(sender, bukkit, "laststand", new String[]{"match", "start", "maybe"}));
        String all = all(sender);
        assertTrue(all.contains("Unknown option"));
    }
}
