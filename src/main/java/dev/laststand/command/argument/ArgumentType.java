package dev.laststand.command.argument;

import dev.laststand.command.CommandContext;
import java.util.List;

/**
 * One command argument: parses a raw token and suggests completions for it.
 * Implementations must be pure with respect to the command tree; context-dependent
 * suggestions (map ids, help topics) read the registry through the context.
 */
public interface ArgumentType<T> {
    /** Parses one raw token. Throws ArgumentParseException on bad input. */
    T parse(CommandContext context, String raw);

    /** Completions for the word being typed, filtered later by prefix. */
    default List<String> suggest(CommandContext context, String prefix) { return List.of(); }
}
