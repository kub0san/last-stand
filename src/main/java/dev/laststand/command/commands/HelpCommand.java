package dev.laststand.command.commands;

import dev.laststand.command.CommandContext;
import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandHelp;
import dev.laststand.command.CommandManager;
import dev.laststand.command.CommandMessages;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.HelpTopics;
import dev.laststand.command.argument.CommandArgs;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

/** /laststand help: topics, commands and the general listing. */
public final class HelpCommand {
    private HelpCommand() {}

    public static CommandNode node(CommandDeps d, CommandManager manager) {
        return CommandNode.builder("help")
                .description("List what you can do")
                .consumeAll(true)
                .handler(ctx -> run(ctx, manager.root()))
                .build();
    }

    private static void run(CommandContext ctx, CommandNode root) {
        CommandSender sender = ctx.sender();
        List<String> raw = ctx.raw();
        String query = String.join(" ", raw).trim();
        List<Component> out;
        if (query.isEmpty()) {
            out = CommandHelp.general(sender, root);
        } else {
            out = topicOrCommand(sender, root, query);
        }
        for (Component line : out) ctx.send(line);
    }

    private static List<Component> topicOrCommand(CommandSender sender, CommandNode root, String query) {
        boolean admin = CommandPermission.has(sender, CommandPermission.ADMIN);
        HelpTopics.Topic topic = HelpTopics.byName(query);
        if (topic != null && (admin || !topic.admin())) {
            return CommandHelp.topic(topic);
        }
        List<CommandNode> path = CommandManager.resolve(root, query.split("\\s+"));
        if (path != null && !path.isEmpty()) {
            CommandNode node = path.get(path.size() - 1);
            if (visible(sender, path)) {
                String parentEffective = null;
                for (int i = 0; i + 1 < path.size(); i++) {
                    parentEffective = CommandHelp.effectivePermission(path.get(i), parentEffective);
                }
                return CommandHelp.command(sender, node, "/laststand " + query, parentEffective);
            }
        }
        List<Component> out = new ArrayList<>();
        out.add(CommandMessages.error("No help for " + query));
        return out;
    }

    private static boolean visible(CommandSender sender, List<CommandNode> path) {
        String parent = null;
        for (CommandNode node : path) {
            String effective = CommandHelp.effectivePermission(node, parent);
            if (!CommandPermission.has(sender, effective)) return false;
            parent = effective;
        }
        return true;
    }

    /** Completions for the help query: topic ids then command paths. */
    public static List<String> suggestions(CommandSender sender, CommandNode root, String prefix) {
        boolean admin = CommandPermission.has(sender, CommandPermission.ADMIN);
        List<String> options = new ArrayList<>();
        for (HelpTopics.Topic t : HelpTopics.visible(admin)) options.add(t.id());
        options.addAll(CommandHelp.commandPaths(sender, root));
        return CommandArgs.matching(options, prefix);
    }
}
