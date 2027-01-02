package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.CommandPermission;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.setup.SetupReport;
import dev.laststand.setup.SetupService;

/** /laststand setup — one-command bootstrap of the lobby, worlds and configuration. */
public final class SetupCommands {
    private SetupCommands() {}

    public static CommandNode node(CommandDeps d) {
        return CommandNode.builder("setup")
                .description("Create the lobby, map worlds and configuration needed to play")
                .permission(CommandPermission.ADMIN)
                .arg("reset", ArgumentTypes.literal("--reset"), false)
                .handler(ctx -> {
                    SetupService setup = d.setup();
                    if (setup == null) {
                        ctx.error("Setup is not available");
                        return;
                    }
                    SetupReport report = setup.run(ctx.args().has("reset"));
                    for (String line : report.lines()) ctx.info(line);
                    if (!report.ok()) {
                        ctx.error("Setup did not finish: " + report.error());
                        return;
                    }
                    ctx.success("Setup complete. Ready to start a match with /laststand match start");
                })
                .build();
    }
}
