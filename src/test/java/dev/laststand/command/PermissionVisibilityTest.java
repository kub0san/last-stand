package dev.laststand.command;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PermissionVisibilityTest {
    private CommandManager manager;
    private FakeSender admin;
    private FakeSender player;

    @BeforeEach
    void setUp() {
        manager = new CommandManager(null);
        admin = new FakeSender("admin", true);
        player = new FakeSender("player", false);
    }

    @Test
    void approvedHierarchyIsRegistered() {
        List<String> paths = CommandHelp.commandPaths(admin, manager.root());
        for (String path : List.of("join", "leave", "ready", "advancements",
                "match start", "match stop", "match skip", "match status", "match modifier",
                "zombies spawn", "zombies clear",
                "maps", "maps list", "maps info", "maps select", "maps reload",
                "maps validate", "maps regenerate",
                "arena reset",
                "debug status", "debug ammobox", "debug item", "debug zombie", "debug map",
                "debug night", "debug shop", "debug modifier", "debug reset",
                "help")) {
            assertTrue(paths.contains(path), path);
        }
    }

    @Test
    void playerNeverSeesAdministrativePaths() {
        List<String> paths = CommandHelp.commandPaths(player, manager.root());
        assertTrue(paths.contains("join"));
        assertTrue(paths.contains("help"));
        assertFalse(paths.contains("match start"));
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("match ")));
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("zombies")));
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("maps")));
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("arena")));
        assertFalse(paths.stream().anyMatch(p -> p.startsWith("debug")));
    }

    @Test
    void nestedCommandsInheritParentPermission() {
        CommandNode match = manager.resolve("match").get(0);
        assertEquals(CommandPermission.ADMIN, CommandHelp.effectivePermission(match.children().get(0), CommandPermission.ADMIN));
        CommandNode start = match.children().get(0);
        assertEquals(CommandPermission.ADMIN, CommandHelp.effectivePermission(start, CommandPermission.ADMIN));
    }

    @Test
    void overriddenPermissionsWin() {
        CommandNode custom = CommandNode.builder("custom").permission("other.perm").build();
        assertEquals("other.perm", CommandHelp.effectivePermission(custom, CommandPermission.ADMIN));
    }
}
