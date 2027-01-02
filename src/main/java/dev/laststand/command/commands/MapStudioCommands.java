package dev.laststand.command.commands;

import dev.laststand.command.CommandDeps;
import dev.laststand.command.CommandNode;
import dev.laststand.command.argument.ArgumentTypes;
import dev.laststand.map.MapTemplates;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * In-game map authoring ("Map Studio") command nodes mounted directly under
 * {@code /laststand maps}. The session-based {@code studio} subtree and the lifecycle/file
 * commands (visit, apply, undo, snapshot, export) are added here task by task; every write goes
 * through {@code CommandDeps.studio()}.
 */
public final class MapStudioCommands {

    private MapStudioCommands() {}

    /** Every new node mounted under the maps group. */
    public static List<CommandNode> nodes(CommandDeps d) {
        List<CommandNode> nodes = new ArrayList<>();
        nodes.add(create(d));
        return List.copyOf(nodes);
    }

    // ---- map lifecycle ----

    static CommandNode create(CommandDeps d) {
        return CommandNode.builder("create")
                .description("Create a new map folder and map.yml from a template (files only; then use maps visit <id>)")
                .arg("id", ArgumentTypes.mapId())
                .arg("template", ArgumentTypes.choices(List.of(MapTemplates.BLANK, MapTemplates.WAREHOUSE)), false)
                .handler(ctx -> {
                    String id = ctx.args().getString("id");
                    String template = ctx.args().has("template")
                            ? ctx.args().getString("template") : MapTemplates.BLANK;
                    File target = new File(d.catalog().mapDir(id), "map.yml");
                    if (target.isFile() || d.maps().has(id)) {
                        ctx.error("Map already exists: " + id + " (use /laststand maps clone to copy one)");
                        return;
                    }
                    try {
                        MapTemplates.create(d.catalog().mapsDir(), id, template);
                    } catch (IOException | IllegalArgumentException e) {
                        ctx.error("Could not create map: " + e.getMessage());
                        return;
                    }
                    String reload = d.lifecycle().reloadDefinitions();
                    if (reload.startsWith("Reloaded maps:")) {
                        ctx.success("Created map '" + id + "' from the " + template
                                + " template. Next: /laststand maps visit " + id);
                    } else {
                        ctx.error("Created files for '" + id + "' but the registry reload was refused: " + reload
                                + " (fix the file and run /laststand maps reload)");
                    }
                })
                .build();
    }
}
