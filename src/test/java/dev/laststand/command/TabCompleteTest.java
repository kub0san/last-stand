package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.map.MapRegistry;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TabCompleteTest {
    private CommandDispatcher dispatcher;
    private FakeSender admin;
    private FakeSender player;
    private final org.bukkit.command.Command bukkit = new org.bukkit.command.Command("laststand") {
        @Override public boolean execute(org.bukkit.command.CommandSender s, String l, String[] a) { return true; }
    };

    @BeforeEach
    void setUp() {
        CommandDeps deps = new CommandDeps(null, null, null, null, null, null, null, null);
        CommandManager manager = new CommandManager(deps);
        dispatcher = new CommandDispatcher(manager, null);
        admin = new FakeSender("admin", true);
        player = new FakeSender("player", false);
    }

    @Test
    void rootCompletionIsPermissionAware() {
        List<String> adminSugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{""});
        assertTrue(adminSugs.contains("match"));
        assertTrue(adminSugs.contains("join"));
        List<String> playerSugs = dispatcher.onTabComplete(player, bukkit, "laststand", new String[]{""});
        assertTrue(playerSugs.contains("join"));
        assertTrue(playerSugs.contains("help"));
        assertFalse(playerSugs.contains("match"));
        assertFalse(playerSugs.contains("zombies"));
    }

    @Test
    void prefixMatchingIsCaseInsensitive() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"JO"});
        assertTrue(sugs.contains("join"));
        sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"ma"});
        assertTrue(sugs.contains("match"));
        assertTrue(sugs.contains("maps"));
    }

    @Test
    void nestedChildrenComplete() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"match", ""});
        assertTrue(sugs.containsAll(List.of("start", "stop", "skip", "status", "modifier")));
        assertTrue(dispatcher.onTabComplete(player, bukkit, "laststand", new String[]{"match", ""}).isEmpty());
    }

    @Test
    void mapAuthoringSubcommandsComplete() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"maps", "edit", ""});
        assertTrue(sugs.containsAll(List.of("set-core", "add-spawn", "remove-spawn",
                "add-region", "remove-region", "preview")));
        assertTrue(dispatcher.onTabComplete(player, bukkit, "laststand", new String[]{"maps", "edit", ""}).isEmpty());
    }

    @Test
    void studioGroupCompletesItsChildren() {
        // Regression: the studio root must stay a handler-less group; a handler+children node
        // takes the argument-completion branch and subcommand names never complete.
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"maps", "studio", ""});
        assertTrue(sugs.containsAll(List.of("enter", "off", "wand", "status", "pos1", "pos2")), sugs::toString);
        List<String> enter = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"maps", "studio", "en"});
        assertTrue(enter.contains("enter"));
    }

    @Test
    void studioPathGroupCompletesItsChildren() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand",
                new String[]{"maps", "studio", "path", ""});
        assertTrue(sugs.containsAll(List.of("record", "stop", "cancel", "add", "delete",
                "add-wp", "del-wp", "check", "preview")), sugs::toString);
    }

    @Test
    void invalidPathCompletesNothing() {
        assertTrue(dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"match", "frobnicate", ""}).isEmpty());
        assertTrue(dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"nope", ""}).isEmpty());
    }

    @Test
    void enumArgumentsSuggestValues() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"match", "modifier", ""});
        assertTrue(sugs.containsAll(List.of("none", "fog", "swarm", "climbers")));
        sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"zombies", "spawn", ""});
        assertTrue(sugs.contains("walker"));
        assertTrue(sugs.contains("boss"));
    }

    @Test
    void integerArgumentsSuggestSamples() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"zombies", "spawn", "walker", ""});
        assertTrue(sugs.contains("5"));
    }

    @Test
    void noSuggestionsAfterArgumentsAreExhausted() {
        assertTrue(dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"join", "extra", ""}).isEmpty());
    }

    @Test
    void helpCompletesTopicsAndCommandPaths() {
        List<String> sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"help", ""});
        assertTrue(sugs.contains("shop"));
        assertTrue(sugs.contains("match start"));
        List<String> playerSugs = dispatcher.onTabComplete(player, bukkit, "laststand", new String[]{"help", ""});
        assertTrue(playerSugs.contains("shop"));
        assertFalse(playerSugs.contains("match start"));
        sugs = dispatcher.onTabComplete(admin, bukkit, "laststand", new String[]{"help", "match", "st"});
        assertTrue(sugs.contains("match start"));
    }
}
