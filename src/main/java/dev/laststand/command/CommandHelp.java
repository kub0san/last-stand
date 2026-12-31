package dev.laststand.command;

import dev.laststand.command.argument.CommandArgs;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;

/** Generates help output from the registered command tree and the informational topics. */
public final class CommandHelp {
    private CommandHelp() {}

    public static String effectivePermission(CommandNode node, String parentEffective) {
        return node.permission() != null ? node.permission() : parentEffective;
    }

    static boolean visible(CommandSender sender, CommandNode node, String parentEffective) {
        return CommandPermission.has(sender, effectivePermission(node, parentEffective));
    }

    // ---- general help ----

    public static List<Component> general(CommandSender sender, CommandNode root) {
        List<Component> out = new ArrayList<>();
        boolean admin = CommandPermission.has(sender, CommandPermission.ADMIN);
        for (HelpTopics.Topic topic : HelpTopics.visible(admin)) {
            out.add(Component.text()
                    .append(CommandMessages.command(topic.id()))
                    .append(Component.text(" - ", net.kyori.adventure.text.format.NamedTextColor.GRAY))
                    .append(CommandMessages.info(topic.title()))
                    .build());
        }
        if (!HelpTopics.visible(admin).isEmpty()) {
            out.add(CommandMessages.info("Use /laststand help <topic>"));
        }
        for (CommandNode child : root.children()) {
            if (!visible(sender, child, null)) continue;
            out.add(commandSummary(child, "/laststand " + child.name()));
        }
        return out;
    }

    private static Component commandSummary(CommandNode node, String path) {
        Component line = CommandMessages.command(path);
        if (!node.description().isEmpty()) {
            line = line.append(Component.text(" - ", net.kyori.adventure.text.format.NamedTextColor.GRAY))
                    .append(CommandMessages.info(node.description()));
        }
        return line;
    }

    // ---- topic help ----

    public static List<Component> topic(HelpTopics.Topic topic) {
        List<Component> out = new ArrayList<>();
        for (String line : topic.lines()) out.add(CommandMessages.info(line));
        return out;
    }

    // ---- command help ----

    public static List<Component> command(CommandSender sender, CommandNode node, String path,
                                          String parentEffective) {
        List<Component> out = new ArrayList<>();
        out.add(commandSummary(node, path));
        if (!node.arguments().isEmpty()) {
            List<String> parts = new ArrayList<>();
            for (CommandNode.Argument arg : node.arguments()) {
                parts.add((arg.required() ? "<" : "[") + arg.name() + (arg.required() ? ">" : "]"));
            }
            out.add(CommandMessages.info("Arguments: " + String.join(" ", parts)));
        }
        String effective = effectivePermission(node, parentEffective);
        for (CommandNode child : node.children()) {
            if (visible(sender, child, effective)) {
                out.add(commandSummary(child, path + " " + child.name()));
            }
        }
        return out;
    }

    /** Every visible command path under root, space-joined, for help topic completion. */
    public static List<String> commandPaths(CommandSender sender, CommandNode root) {
        List<String> out = new ArrayList<>();
        for (CommandNode child : root.children()) {
            walk(sender, child, null, new ArrayList<>(), out);
        }
        return out;
    }

    private static void walk(CommandSender sender, CommandNode node, String parentEffective,
                             List<String> path, List<String> out) {
        String effective = effectivePermission(node, parentEffective);
        if (!CommandPermission.has(sender, effective)) return;
        List<String> mine = new ArrayList<>(path);
        mine.add(node.name());
        out.add(String.join(" ", mine));
        for (CommandNode child : node.children()) {
            walk(sender, child, effective, mine, out);
        }
    }
}
