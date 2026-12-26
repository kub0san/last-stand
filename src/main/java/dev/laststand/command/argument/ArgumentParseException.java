package dev.laststand.command.argument;

import dev.laststand.command.CommandException;
import net.kyori.adventure.text.Component;

/** A rejected argument: carries the error and the relevant usage line. */
public class ArgumentParseException extends CommandException {
    private final Component usage;

    public ArgumentParseException(Component error, Component usage) {
        super(error);
        this.usage = usage;
    }

    public Component usage() { return usage; }
}
