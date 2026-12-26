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
                .child(spawn(d))
                .child(clear(d))
                .build();
    }

    private static CommandNode spawn(CommandDeps d) {
        return CommandNode.builder("spawn")
                .description("Spawn zombies")
                .arg("type", ArgumentTypes.enumType(ZombieType.class))
                .arg("count", ArgumentTypes.integer(1, 50, List.of("1", "5", "10", "25", "50")), false)
                .handler(ctx -> {
                    ZombieType type = ctx.args().getEnum("type");
                    int count = ctx.args().has("count") ? ctx.args().getInt("count") : 1;
                    for (int i = 0; i < count; i++) d.zombies().spawn(type, 1);
                    ctx.success("Spawned " + count + " " + type);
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
