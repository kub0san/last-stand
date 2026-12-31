package dev.laststand.command;

import dev.laststand.command.argument.ArgumentParseException;
import dev.laststand.command.argument.CommandArgs;
import dev.laststand.core.Match;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.plugin.java.JavaPlugin;

/** Executes /laststand and completes it from the command tree. Never returns false. */
public final class CommandDispatcher implements CommandExecutor, TabCompleter {
    private final CommandManager manager;
    private final JavaPlugin plugin;

    public CommandDispatcher(CommandManager manager, JavaPlugin plugin) {
        this.manager = manager;
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String[] tokens = args == null ? new String[0] : args;
        try {
            execute(sender, tokens);
        } catch (CommandException e) {
            sender.sendMessage(e.component());
            if (e instanceof ArgumentParseException ap) sender.sendMessage(ap.usage());
        } catch (RuntimeException | LinkageError e) {
            if (plugin != null) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "Command failed: /laststand " + String.join(" ", tokens)
                        + " from " + sender.getName(), e);
            }
            sender.sendMessage(CommandMessages.error("An error occurred while executing this command"));
        }
        return true;
    }

    private void execute(CommandSender sender, String[] tokens) {
        List<CommandNode> path = new ArrayList<>();
        CommandNode current = manager.root();
        int i = 0;
        while (i < tokens.length) {
            CommandNode next = child(current, tokens[i]);
            if (next == null) break;
            String effective = CommandHelp.effectivePermission(next, parentEffective(path));
            if (!CommandPermission.has(sender, effective)) {
                throw new CommandException("No permission");
            }
            path.add(next);
            current = next;
            i++;
        }
        List<String> rest = new ArrayList<>();
        for (int j = i; j < tokens.length; j++) rest.add(tokens[j]);

        if (path.isEmpty()) {
            if (rest.isEmpty()) {
                bareRoot(sender);
            } else {
                sender.sendMessage(CommandMessages.error("Unknown command: " + rest.get(0)));
                bareRoot(sender);
            }
            return;
        }
        if (current.handler() == null) {
            groupUsage(sender, path, current, rest);
            return;
        }
        CommandNode node = current;
        checkGates(sender, node);
        CommandContext ctx = context(sender, node, path, rest);
        if (node.consumeAll()) {
            node.handler().execute(ctx);
            return;
        }
        CommandArgs parsed = parse(node, rest, ctx);
        CommandContext full = context(sender, node, path, rest, parsed);
        node.handler().execute(full);
    }

    // ---- path helpers ----

    private static CommandNode child(CommandNode node, String token) {
        for (CommandNode c : node.children()) if (c.matches(token)) return c;
        return null;
    }

    private static String parentEffective(List<CommandNode> path) {
        String parent = null;
        for (CommandNode n : path) parent = CommandHelp.effectivePermission(n, parent);
        return parent;
    }

    private void checkGates(CommandSender sender, CommandNode node) {
        if (node.playerOnly() && !(sender instanceof org.bukkit.entity.Player)) {
            throw new CommandException("Players only");
        }
        if (node.lobbyOnly()) {
            Match.Phase phase = manager.deps().game().match().phase();
            if (phase != Match.Phase.LOBBY) throw new CommandException("Stop the match first");
        }
    }

    // ---- output ----

    private void bareRoot(CommandSender sender) {
        for (net.kyori.adventure.text.Component line : CommandHelp.general(sender, manager.root())) {
            sender.sendMessage(line);
        }
    }

    private void groupUsage(CommandSender sender, List<CommandNode> path, CommandNode group, List<String> rest) {
        String pathText = "/laststand " + pathNames(path);
        if (!rest.isEmpty()) {
            sender.sendMessage(CommandMessages.error("Unknown command: " + rest.get(0)));
        }
        String parentEffective = null;
        for (int i = 0; i + 1 < path.size(); i++) {
            parentEffective = CommandHelp.effectivePermission(path.get(i), parentEffective);
        }
        for (net.kyori.adventure.text.Component line : CommandHelp.command(sender, group, pathText, parentEffective)) {
            sender.sendMessage(line);
        }
    }

    private static String pathNames(List<CommandNode> path) {
        List<String> names = new ArrayList<>();
        for (CommandNode n : path) names.add(n.name());
        return String.join(" ", names);
    }

    // ---- context and arguments ----

    CommandContext context(CommandSender sender, CommandNode node, List<CommandNode> path, List<String> rest) {
        return context(sender, node, path, rest, new CommandArgs(new ArrayList<>()));
    }

    private CommandContext context(CommandSender sender, CommandNode node, List<CommandNode> path,
                                   List<String> rest, CommandArgs parsed) {
        CommandDeps d = manager.deps();
        CommandContext ctx = new CommandContext(sender, parsed, d.game(), d.arena(), d.zombies(),
                d.maps(), d.catalog(), d.lifecycle(), d.ammoBox(), d.plugin());
        ctx.usage(CommandMessages.usageLine(usageText(node, path)));
        ctx.raw(List.copyOf(rest));
        return ctx;
    }

    private static String usageText(CommandNode node, List<CommandNode> path) {
        StringBuilder sb = new StringBuilder("/laststand");
        for (CommandNode n : path) sb.append(" ").append(n.name());
        for (CommandNode.Argument a : node.arguments()) {
            sb.append(" ").append(a.required() ? "<" + a.name() + ">" : "[" + a.name() + "]");
        }
        return sb.toString();
    }

    static CommandArgs parse(CommandNode node, List<String> rest, CommandContext ctx) {
        List<String> order = new ArrayList<>();
        CommandArgs parsed = new CommandArgs(order);
        List<CommandNode.Argument> defs = node.arguments();
        int argIndex = 0;
        for (String token : rest) {
            if (argIndex >= defs.size()) {
                throw new ArgumentParseException(
                        CommandMessages.error("Unexpected extra argument: " + token),
                        ctx.usage());
            }
            CommandNode.Argument def = defs.get(argIndex);
            Object value = def.type().parse(ctx, token);
            parsed.put(def.name(), value);
            order.add(def.name());
            argIndex++;
        }
        for (int k = argIndex; k < defs.size(); k++) {
            CommandNode.Argument def = defs.get(k);
            if (def.required()) {
                throw new ArgumentParseException(
                        CommandMessages.error("Missing required argument: <" + def.name() + ">"),
                        ctx.usage());
            }
            // Continue checking: a required argument may follow an optional gap (#186).
        }
        return parsed;
    }

    // ---- tab completion ----

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String[] tokens = args == null ? new String[0] : args;
        try {
            return complete(sender, tokens);
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    private List<String> complete(CommandSender sender, String[] tokens) {
        if (tokens.length == 0) return List.of();
        int cursor = tokens.length - 1;
        String prefix = tokens[cursor];
        String[] before = new String[cursor];
        System.arraycopy(tokens, 0, before, 0, cursor);

        // resolve the command path before the word being completed
        CommandNode current = manager.root();
        List<CommandNode> path = new ArrayList<>();
        int consumed = 0;
        for (String token : before) {
            CommandNode next = child(current, token);
            if (next == null) break;
            String effective = CommandHelp.effectivePermission(next, parentEffective(path));
            if (!CommandPermission.has(sender, effective)) return List.of();
            path.add(next);
            current = next;
            consumed++;
        }
        // tokens before the cursor that belong to arguments (past the command path)
        int argStart = consumed;
        CommandNode node = current == manager.root() ? null : current;

        if (node != null && node.consumeAll()) {
            String query = String.join(" ", java.util.Arrays.copyOfRange(tokens, consumed, tokens.length)).trim();
            return dev.laststand.command.commands.HelpCommand.suggestions(sender, manager.root(), query);
        }
        if (node != null && node.handler() != null) {
            int argPosition = cursor - argStart;
            List<CommandNode.Argument> defs = node.arguments();
            if (argPosition < 0 || argPosition >= defs.size()) return List.of();
            CommandNode.Argument def = defs.get(argPosition);
            CommandContext ctx = context(sender, node, path, new ArrayList<>());
            List<String> suggestions = def.type().suggest(ctx, prefix);
            return CommandArgs.matching(suggestions, prefix);
        }
        // completing a child name
        if (cursor != argStart) return List.of();
        CommandNode parent = node == null ? manager.root() : node;
        List<String> names = new ArrayList<>();
        for (CommandNode c : parent.children()) {
            String effective = CommandHelp.effectivePermission(c, node == null ? null : parentEffective(path));
            if (!CommandPermission.has(sender, effective)) continue;
            names.add(c.name());
            names.addAll(c.aliases());
        }
        return CommandArgs.matching(names, prefix);
    }
}
