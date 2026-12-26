package dev.laststand.command;

import dev.laststand.command.argument.ArgumentType;
import java.util.ArrayList;
import java.util.List;

/**
 * Immutable command metadata: name, aliases, description, permission, player-only gate,
 * arguments, execution handler, tab-completion argument types and children.
 * A null permission inherits the parent's; help, permissions and completion all read
 * this same definition.
 */
public final class CommandNode {
    public record Argument(String name, ArgumentType<?> type, boolean required) {}

    @FunctionalInterface
    public interface Handler {
        void execute(CommandContext context) throws CommandException;
    }

    private final String name;
    private final List<String> aliases;
    private final String description;
    private final String permission;
    private final boolean playerOnly;
    private final boolean lobbyOnly;
    private final boolean consumeAll;
    private final Handler handler;
    private final List<Argument> arguments;
    private final List<CommandNode> children;

    private CommandNode(String name, List<String> aliases, String description, String permission,
                        boolean playerOnly, boolean lobbyOnly, boolean consumeAll, Handler handler,
                        List<Argument> arguments, List<CommandNode> children) {
        this.name = name;
        this.aliases = List.copyOf(aliases);
        this.description = description;
        this.permission = permission;
        this.playerOnly = playerOnly;
        this.lobbyOnly = lobbyOnly;
        this.consumeAll = consumeAll;
        this.handler = handler;
        this.arguments = List.copyOf(arguments);
        this.children = List.copyOf(children);
    }

    public String name() { return name; }
    public List<String> aliases() { return aliases; }
    public String description() { return description; }
    public String permission() { return permission; }
    public boolean playerOnly() { return playerOnly; }
    public boolean lobbyOnly() { return lobbyOnly; }
    public boolean consumeAll() { return consumeAll; }
    public Handler handler() { return handler; }
    public List<Argument> arguments() { return arguments; }
    public List<CommandNode> children() { return children; }

    /** Matches this node's name or an alias, case-insensitively. */
    public boolean matches(String token) {
        if (name.equalsIgnoreCase(token)) return true;
        for (String alias : aliases) if (alias.equalsIgnoreCase(token)) return true;
        return false;
    }

    /** The first required argument index after which every argument is optional, or arguments().size(). */
    public int firstOptional() {
        for (int i = 0; i < arguments.size(); i++) {
            if (!arguments.get(i).required()) return i;
        }
        return arguments.size();
    }

    public static Builder builder(String name) { return new Builder(name); }

    public static final class Builder {
        private final String name;
        private final List<String> aliases = new ArrayList<>();
        private String description = "";
        private String permission;
        private boolean playerOnly;
        private boolean lobbyOnly;
        private boolean consumeAll;
        private Handler handler;
        private final List<Argument> arguments = new ArrayList<>();
        private final List<CommandNode> children = new ArrayList<>();

        private Builder(String name) { this.name = name; }

        public Builder alias(String alias) { aliases.add(alias); return this; }
        public Builder description(String description) { this.description = description; return this; }
        public Builder permission(String permission) { this.permission = permission; return this; }
        public Builder playerOnly(boolean playerOnly) { this.playerOnly = playerOnly; return this; }
        public Builder lobbyOnly(boolean lobbyOnly) { this.lobbyOnly = lobbyOnly; return this; }
        /** All remaining tokens belong to this node's single query argument. */
        public Builder consumeAll(boolean consumeAll) { this.consumeAll = consumeAll; return this; }
        public Builder handler(Handler handler) { this.handler = handler; return this; }
        public Builder arg(String name, ArgumentType<?> type) { return arg(name, type, true); }
        public Builder arg(String name, ArgumentType<?> type, boolean required) {
            arguments.add(new Argument(name, type, required));
            return this;
        }
        public Builder child(CommandNode child) { children.add(child); return this; }
        public Builder children(List<CommandNode> children) { this.children.addAll(children); return this; }

        public CommandNode build() {
            return new CommandNode(name, aliases, description, permission, playerOnly, lobbyOnly,
                    consumeAll, handler, arguments, children);
        }
    }
}
