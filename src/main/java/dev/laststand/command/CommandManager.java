package dev.laststand.command;

import dev.laststand.command.commands.ArenaCommands;
import dev.laststand.command.commands.DebugCommands;
import dev.laststand.command.commands.HelpCommand;
import dev.laststand.command.commands.MapCommands;
import dev.laststand.command.commands.MatchCommands;
import dev.laststand.command.commands.PlayerCommands;
import dev.laststand.command.commands.SetupCommands;
import dev.laststand.command.commands.ZombieCommands;
import java.util.ArrayList;
import java.util.List;

/**
 * Constructs and registers the /laststand command tree. The root holds the top-level
 * commands; every group (match, zombies, maps, arena, debug) is a subtree.
 */
public final class CommandManager {
    private final CommandDeps deps;
    private final CommandNode root;

    public CommandManager(CommandDeps deps) {
        this.deps = deps;
        CommandNode help = HelpCommand.node(deps, this);
        this.root = CommandNode.builder("laststand")
                .description("/laststand commands")
                .child(PlayerCommands.join(deps))
                .child(PlayerCommands.leave(deps))
                .child(PlayerCommands.ready(deps))
                .child(PlayerCommands.advancements(deps))
                .child(PlayerCommands.perk(deps))
                .child(MatchCommands.group(deps))
                .child(ZombieCommands.group(deps))
                .child(MapCommands.group(deps))
                .child(ArenaCommands.group(deps))
                .child(DebugCommands.group(deps))
                .child(SetupCommands.node(deps))
                .child(help)
                .build();
    }

    /** Command tree available before the runtime starts: only /laststand setup. */
    public static CommandManager setupOnly(CommandDeps deps) {
        CommandNode root = CommandNode.builder("laststand")
                .description("/laststand commands")
                .child(SetupCommands.node(deps))
                .build();
        return new CommandManager(deps, root);
    }

    private CommandManager(CommandDeps deps, CommandNode root) {
        this.deps = deps;
        this.root = root;
    }

    public CommandNode root() { return root; }
    public CommandDeps deps() { return deps; }

    /** Resolves a command path (case-insensitive names and aliases) under root; null when unknown. */
    public List<CommandNode> resolve(String... tokens) {
        return resolve(root, tokens);
    }

    public static List<CommandNode> resolve(CommandNode root, String... tokens) {
        List<CommandNode> path = new ArrayList<>();
        CommandNode current = root;
        for (String token : tokens) {
            if (token == null || token.isBlank()) continue;
            CommandNode next = findChild(current, token);
            if (next == null) return null;
            path.add(next);
            current = next;
        }
        return path;
    }

    private static CommandNode findChild(CommandNode node, String token) {
        for (CommandNode child : node.children()) {
            if (child.matches(token)) return child;
        }
        return null;
    }
}
