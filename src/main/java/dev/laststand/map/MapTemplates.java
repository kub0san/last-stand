package dev.laststand.map;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Creates new map folders from bundled templates. The blank template lives under
 * {@code /map-templates/} (outside {@code /maps/}, so it is never installed as a runnable map);
 * the warehouse and mine templates reuse the shipped {@code /maps/warehouse/map.yml} and
 * {@code /maps/mine/map.yml}.
 *
 * <p>Template rendering is deliberately textual for the placeholder blank template and
 * YAML-based for the real warehouse file (which has no placeholders), so the shipped warehouse
 * resource keeps its authoritative values.
 */
public final class MapTemplates {

    public static final String BLANK = "blank";
    public static final String WAREHOUSE = "warehouse";
    public static final String MINE = "mine";

    private MapTemplates() {}

    /** Creates {@code mapsDir/<id>/map.yml} from the named template and returns the file. */
    public static Path create(File mapsDir, String rawId, String template) throws IOException {
        String id = MapIds.requireValid(rawId);
        String kind = template == null || template.isBlank() ? BLANK : template.trim().toLowerCase(Locale.ROOT);
        File dir = new File(mapsDir, id);
        if (dir.exists()) {
            throw new IOException("Map folder already exists: " + dir);
        }
        if (!dir.mkdirs()) {
            throw new IOException("Could not create map folder: " + dir);
        }
        File target = new File(dir, "map.yml");
        Files.writeString(target.toPath(), render(kind, id), StandardCharsets.UTF_8);
        return target.toPath();
    }

    /** Renders a template's map.yml content for the given validated id. */
    public static String render(String template, String id) {
        String kind = template == null || template.isBlank() ? BLANK : template.trim().toLowerCase(Locale.ROOT);
        return switch (kind) {
            case BLANK -> renderBlank(id);
            case WAREHOUSE -> renderWarehouse(id);
            case MINE -> renderMine(id);
            default -> throw new IllegalArgumentException(
                    "Unknown template '" + template + "' (expected blank, warehouse or mine)");
        };
    }

    /** Copies an existing map.yml under a new id, world name and display name. */
    public static String cloneDefinition(String sourceYaml, String newId) {
        String id = MapIds.requireValid(newId);
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(sourceYaml);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalArgumentException("Could not parse source map.yml: " + e.getMessage(), e);
        }
        cfg.set("id", id);
        cfg.set("display-name", id);
        cfg.set("world.name", "laststand_" + id);
        return cfg.saveToString();
    }

    private static String renderBlank(String id) {
        String raw = readResource("/map-templates/blank.yml");
        return raw.replace("__ID__", id)
                .replace("__WORLD__", "laststand_" + id)
                .replace("__DISPLAY__", id);
    }

    private static String renderWarehouse(String id) {
        String raw = readResource("/maps/warehouse/map.yml");
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(raw);
        } catch (org.bukkit.configuration.InvalidConfigurationException e) {
            throw new IllegalStateException("Bundled warehouse template is invalid: " + e.getMessage(), e);
        }
        cfg.set("id", id);
        cfg.set("display-name", id);
        cfg.set("world.name", "laststand_" + id);
        return cfg.saveToString();
    }

    private static String renderMine(String id) {
        return cloneDefinition(readResource("/maps/mine/map.yml"), id);
    }

    private static String readResource(String path) {
        try (InputStream in = MapTemplates.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Missing bundled map template: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read map template " + path + ": " + e.getMessage(), e);
        }
    }
}
