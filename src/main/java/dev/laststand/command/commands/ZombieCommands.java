package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.zombie.ZombieType;
import java.util.List;

/** /laststand zombies management commands. */
public final class ZombieCommands {
    private ZombieCommands() {}

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("zombies")
                .description("Manage the zombie horde")
                .permission(CommandPermission.ADMIN)
                .child(spawn(d, "spawn", "Spawn zombies"))
                .child(clear(d))
                .build();
    }

    /** Shared with /laststand debug zombie so partial spawn reporting stays consistent. */
    static CommandNode spawn(CommandDeps d, String name, String description) {
        return CommandNode.builder(name)
                .description(description)
                .arg("type", ArgumentTypes.enumType(ZombieType.class))
                .arg("count", ArgumentTypes.integer(1, 50, List.of("1", "5", "10", "25", "50")), false)
                .handler(ctx -> {
                    ZombieType type = ctx.args().getEnum("type");
                    int count = ctx.args().has("count") ? ctx.args().getInt("count") : 1;
                    int spawned = 0;
                    for (int i = 0; i < count; i++) {
                        if (d.zombies().spawn(type, 1)) spawned++;
                    }
                    if (spawned == 0) ctx.error("No " + type + " spawned (no eligible spawn group or safe surface)");
                    else if (spawned < count) ctx.error("Spawned only " + spawned + "/" + count + " " + type);
                    else ctx.success("Spawned " + spawned + " " + type);
                })
                .build();
    }

    private static CommandNode clear(CommandDeps d) {
        return CommandNode.builder("clear")
                .description("Remove all live zombies")
                .handler(ctx -> {
                    d.zombies().clear();
                    ctx.success("Zombies cleared");
                })
                .build();
    }
}
