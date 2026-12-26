package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HelpCommandTest {
    private CommandDispatcher dispatcher;
    private FakeSender admin;
    private FakeSender player;
    private final org.bukkit.command.Command bukkit = new org.bukkit.command.Command("laststand") {
        @Override public boolean execute(org.bukkit.command.CommandSender s, String l, String[] a) { return true; }
    };

    @BeforeEach
    void setUp() {
        CommandManager manager = new CommandManager(new CommandDeps(null, null, null, null, null, null, null, null));
        dispatcher = new CommandDispatcher(manager, null);
        admin = new FakeSender("admin", true);
        player = new FakeSender("player", false);
    }

    private String all(FakeSender s) {
        var ser = PlainTextComponentSerializer.plainText();
        StringBuilder b = new StringBuilder();
        for (var m : s.messages) b.append(ser.serialize((net.kyori.adventure.text.Component) m)).append('\n');
        return b.toString();
    }

    @Test
    void generalHelpListsVisibleCommands() {
        dispatcher.onCommand(admin, bukkit, "laststand", new String[]{"help"});
        String text = all(admin);
        assertTrue(text.contains("join"));
        assertTrue(text.contains("/laststand match"));
        dispatcher.onCommand(player, bukkit, "laststand", new String[]{"help"});
        String playerText = all(player);
        assertTrue(playerText.contains("join"));
        assertFalse(playerText.contains("/laststand match"), playerText);
    }

    @Test
    void topicHelpShowsTopicLines() {
        dispatcher.onCommand(admin, bukkit, "laststand", new String[]{"help", "shop"});
        assertTrue(all(admin).contains("Press F by day near the core"));
    }

    @Test
    void commandHelpShowsUsageAndChildren() {
        dispatcher.onCommand(admin, bukkit, "laststand", new String[]{"help", "match"});
        String text = all(admin);
        assertTrue(text.contains("match"));
        assertTrue(text.contains("start"));
    }

    @Test
    void unknownTopicOrCommandReportsNoHelp() {
        dispatcher.onCommand(admin, bukkit, "laststand", new String[]{"help", "frobnicate"});
        assertTrue(all(admin).contains("No help for frobnicate"));
    }

    @Test
    void adminTopicHiddenFromPlayers() {
        dispatcher.onCommand(player, bukkit, "laststand", new String[]{"help", "admin"});
        assertTrue(all(player).contains("No help for admin"));
    }
}
