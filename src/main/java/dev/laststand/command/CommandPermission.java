package dev.laststand.command;

import org.bukkit.command.CommandSender;

/** Centralized permission definitions and checks for /laststand. */
public final class CommandPermission {
    public static final String ADMIN = "laststand.admin";

    private CommandPermission() {}

    public static boolean has(CommandSender sender, String permission) {
        return permission == null || permission.isBlank() || sender.hasPermission(permission);
    }

    /** @throws CommandException when the sender lacks the permission */
    public static void require(CommandSender sender, String permission) {
        if (!has(sender, permission)) throw new CommandException("No permission");
    }
}
