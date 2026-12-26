package dev.laststand.command;

import net.kyori.adventure.text.Component;

/** An expected command error carrying a user-facing message. */
public class CommandException extends RuntimeException {
    private final Component component;

    public CommandException(Component component) {
        super("command error");
        this.component = component;
    }

    public CommandException(String plain) {
        super(plain);
        this.component = CommandMessages.error(plain);
    }

    public Component component() { return component; }
}
