package dev.laststand;

import java.util.List;
import org.bukkit.command.CommandSender;

/** One /laststand subcommand: gates, usage, handler and tab completion. */
record Subcommand(
        String name,
        String permission,      // null = any sender
        String usage,           // full line, e.g. "/laststand wall <z> <height> [material]"
        String summary,         // one line for /laststand help (#19)
        boolean lobbyOnly,
        boolean mapPresets,
        Handler handler,
        Completer completer) {

    @FunctionalInterface
    interface Handler { void run(CommandSender sender, String[] args); }

    @FunctionalInterface
    interface Completer { List<String> complete(CommandSender sender, String[] args); }

    static final Completer NO_COMPLETION = (sender, args) -> List.of();
}
