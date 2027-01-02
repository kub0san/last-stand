package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.core.Match;
import dev.laststand.core.Modifier;

/** /laststand match management commands. */
public final class MatchCommands {
    private MatchCommands() {}

    public static CommandNode group(CommandDeps d) {
        return CommandNode.builder("match")
                .description("Manage the running match")
                .permission(CommandPermission.ADMIN)
                .child(start(d))
                .child(stop(d))
                .child(skip(d))
                .child(status(d))
                .child(modifier(d))
                .build();
    }

    private static CommandNode start(CommandDeps d) {
        return CommandNode.builder("start")
                .description("Start a match; 'dry' is the zero-player console simulation (rejected while players are joined)")
                .arg("dry", ArgumentTypes.literal("dry"), false)
                .handler(ctx -> {
                    boolean dry = ctx.args().has("dry");
                    String result = d.game().start(dry);
                    if ("Match started".equals(result)) ctx.success(result);
                    else ctx.error(result);
                })
                .build();
    }

    private static CommandNode stop(CommandDeps d) {
        return CommandNode.builder("stop")
                .description("Stop the current match")
                .handler(ctx -> {
                    d.game().stop();
                    ctx.success("Match stopped");
                })
                .build();
    }

    private static CommandNode skip(CommandDeps d) {
        return CommandNode.builder("skip")
                .description("Skip the current day")
                .handler(ctx -> {
                    boolean byDay = d.game().match().phase() == Match.Phase.DAY;
                    d.game().match().skipDay();
                    if (byDay) ctx.success("Day skipped");
                    else ctx.info("Nothing to skip");
                })
                .build();
    }

    private static CommandNode status(CommandDeps d) {
        return CommandNode.builder("status")
                .description("Show match and world state")
                .handler(ctx -> DebugCommands.statusLines(ctx, d))
                .build();
    }

    private static CommandNode modifier(CommandDeps d) {
        return CommandNode.builder("modifier")
                .description("Force tonight's night modifier")
                .arg("type", ArgumentTypes.enumType(Modifier.class))
                .handler(ctx -> applyModifier(ctx, d, ctx.args().getEnum("type")))
                .build();
    }

    /** Shared with /laststand debug modifier so forced modifiers behave identically. */
    static void applyModifier(dev.laststand.command.CommandContext ctx, CommandDeps d, Modifier forced) {
        String result = d.game().debug().forceModifier(forced);
        if (result.startsWith("Tonight:")) ctx.success(result);
        else ctx.error(result);
    }
}
