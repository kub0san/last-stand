package dev.laststand.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;

/** Centralized Adventure message formatting for /laststand output. */
public final class CommandMessages {
    private CommandMessages() {}

    public static Component success(String text) { return Component.text(text, NamedTextColor.GREEN); }
    public static Component error(String text) { return Component.text(text, NamedTextColor.RED); }
    public static Component usage(String text) { return Component.text(text, NamedTextColor.GOLD); }
    public static Component info(String text) { return Component.text(text, NamedTextColor.GRAY); }
    public static Component value(String text) { return Component.text(text, NamedTextColor.YELLOW); }
    public static Component command(String text) { return Component.text(text, NamedTextColor.AQUA); }

    /** "label=value" with the label gray and the value yellow. */
    public static Component field(String label, String value) {
        return Component.text(label, NamedTextColor.GRAY)
                .append(Component.text("=", NamedTextColor.GRAY))
                .append(Component.text(value, NamedTextColor.YELLOW));
    }

    /** Usage line prefixed with "Usage: " in gold. */
    public static Component usageLine(String commandPath) {
        return Component.text("Usage: ", NamedTextColor.GOLD).append(usage(commandPath));
    }
}
