package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CommandTreeTest {
    private CommandManager manager;

    @BeforeEach
    void setUp() {
        manager = new CommandManager(null);
    }

    @Test
    void rootRegistersEveryTopLevelCommand() {
        List<String> names = manager.root().children().stream().map(CommandNode::name).toList();
        assertTrue(names.containsAll(List.of("join", "leave", "ready", "advancements", "match",
                "zombies", "maps", "arena", "debug", "setup", "help")));
    }

    @Test
    void setupResolvesWithOptionalResetFlag() {
        CommandNode setup = manager.resolve("setup").get(0);
        assertEquals("setup", setup.name());
        assertEquals(1, setup.arguments().size());
        assertFalse(setup.arguments().get(0).required());
        assertNotNull(manager.resolve("setup"));
    }

    @Test
    void setupOnlyTreeExposesOnlySetup() {
        CommandManager setupOnly = CommandManager.setupOnly(new CommandDeps(null, null, null, null, null, null, null, null));
        List<String> names = setupOnly.root().children().stream().map(CommandNode::name).toList();
        assertEquals(List.of("setup"), names);
        assertNull(setupOnly.resolve("match"));
    }

    @Test
    void nestedResolutionIsCaseInsensitive() {
        List<CommandNode> path = manager.resolve("MATCH", "Start");
        assertNotNull(path);
        assertEquals("start", path.get(path.size() - 1).name());
    }

    @Test
    void nestedResolutionFollowsFullPath() {
        List<CommandNode> path = manager.resolve("maps", "validate");
        assertNotNull(path);
        assertEquals(2, path.size());
        assertEquals("validate", path.get(1).name());
        assertNull(manager.resolve("maps", "validate", "testmap"));
    }

    @Test
    void unknownPathResolvesToNull() {
        assertNull(manager.resolve("match", "nope"));
        assertNull(manager.resolve("frobnicate"));
        assertNull(manager.resolve("maps", "info", "extra"));
    }

    @Test
    void aliasesResolve() {
        // root label aliases live in plugin.yml; node aliases resolve case-insensitively too
        CommandNode node = manager.root().children().get(0);
        assertTrue(node.matches(node.name().toUpperCase(Locale.ROOT)));
    }

    @Test
    void groupNodesCarryChildren() {
        CommandNode match = manager.resolve("match").get(0);
        List<String> children = match.children().stream().map(CommandNode::name).toList();
        assertTrue(children.containsAll(List.of("start", "stop", "skip", "status", "modifier")));
    }

    @Test
    void debugGroupCarriesEveryTestHookAndTestAliasResolves() {
        CommandNode debug = manager.resolve("debug").get(0);
        List<String> children = debug.children().stream().map(CommandNode::name).toList();
        assertTrue(children.containsAll(List.of("status", "ammobox", "item", "zombie", "map",
                "night", "shop", "modifier", "reset")));
        assertNotNull(manager.resolve("test", "night"));
        assertEquals("debug", manager.resolve("test").get(0).name());
    }

    @Test
    void mapsEditGroupCarriesAuthoringAndPreviewSubcommands() {
        CommandNode edit = manager.resolve("maps", "edit").get(1);
        List<String> children = edit.children().stream().map(CommandNode::name).toList();
        assertTrue(children.containsAll(List.of("set-core", "add-spawn", "remove-spawn",
                "add-region", "remove-region", "preview")));
    }
}
