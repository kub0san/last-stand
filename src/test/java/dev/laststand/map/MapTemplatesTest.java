package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Template rendering and on-disk creation. These are structural YAML tests on purpose: a full
 * {@link MapDefinition#load} of a template with build materials needs the live server registry
 * ({@code Material.isSolid()}), so full-load correctness is checked by the integration/live pass.
 */
class MapTemplatesTest {

    @TempDir
    File mapsDir;

    private YamlConfiguration yaml(String text) {
        YamlConfiguration cfg = new YamlConfiguration();
        try {
            cfg.loadFromString(text);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return cfg;
    }

    @Test
    void blankRenderSubstitutesEveryPlaceholder() {
        String rendered = MapTemplates.render(MapTemplates.BLANK, "dockyard");
        assertTrue(rendered.contains("id: dockyard"));
        assertTrue(rendered.contains("name: laststand_dockyard"));
        assertTrue(rendered.contains("display-name: dockyard"));
        assertFalse(rendered.contains("__ID__"));
        assertFalse(rendered.contains("__WORLD__"));
        assertFalse(rendered.contains("__DISPLAY__"));
    }

    @Test
    void blankTemplateCoordinatesAreAlignedToStarterFloor() {
        YamlConfiguration cfg = yaml(MapTemplates.render(MapTemplates.BLANK, "dockyard"));

        Map<?, ?> bounds = ((List<Map<?, ?>>) cfg.getList("bounds")).get(0);
        List<Integer> min = (List<Integer>) bounds.get("min");
        List<Integer> max = (List<Integer>) bounds.get("max");
        int minY = min.get(1);
        int maxY = max.get(1);

        List<Map<?, ?>> spawns = cfg.getConfigurationSection("player-spawns").getMapList("locations");
        int minSpawnY = spawns.stream().mapToInt(s -> ((List<Integer>) s.get("at")).get(1)).min().orElseThrow();

        // Mirrors MapStarter.floorY: max(bounds.minY, lowestSpawnY - 1).
        int floorY = Math.max(minY, minSpawnY - 1);
        List<Integer> core = cfg.getIntegerList("objectives.core.at");
        assertEquals(floorY + 2, core.get(1), "core should sit on the two-layer base platform (floor+2)");

        int buildMax = cfg.getInt("build.max-height");
        assertTrue(buildMax <= maxY, "build ceiling must stay inside bounds");

        Map<?, ?> group = cfg.getMapList("spawn-groups").get(0);
        List<Integer> g = ((List<List<Integer>>) group.get("locations")).get(0);
        int radius = ((Number) group.get("radius")).intValue();
        assertTrue(g.get(0) - radius >= min.get(0) && g.get(0) + radius <= max.get(0));
        assertTrue(g.get(2) - radius >= min.get(2) && g.get(2) + radius <= max.get(2));
    }

    @Test
    void createWritesMapYmlAndRefusesDuplicate() throws Exception {
        var path = MapTemplates.create(mapsDir, "dockyard", MapTemplates.BLANK);
        File target = path.toFile();
        assertTrue(target.isFile());
        String content = Files.readString(target.toPath());
        assertTrue(content.contains("id: dockyard"));
        assertThrows(Exception.class, () -> MapTemplates.create(mapsDir, "dockyard", MapTemplates.BLANK));
    }

    @Test
    void warehouseRenderRewritesIdentityAndKeepsStructure() {
        String rendered = MapTemplates.render(MapTemplates.WAREHOUSE, "dockyard");
        YamlConfiguration cfg = yaml(rendered);
        assertEquals("dockyard", cfg.getString("id"));
        assertEquals("dockyard", cfg.getString("display-name"));
        assertEquals("laststand_dockyard", cfg.getString("world.name"));
        assertEquals("warehouse", cfg.getString("structure"));
        assertFalse(cfg.getMapList("spawn-groups").isEmpty());
        assertFalse(cfg.getMapList("paths").isEmpty());
    }

    @Test
    void unknownTemplateIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> MapTemplates.render("nope", "x"));
    }

    @Test
    void createRefusesExistingFolderEvenWithoutMapYml() throws Exception {
        File leftover = new File(mapsDir, "dockyard");
        assertTrue(leftover.mkdirs());
        Files.writeString(new File(leftover, "pristine.zip").toPath(), "leftover");
        assertThrows(Exception.class, () -> MapTemplates.create(mapsDir, "dockyard", MapTemplates.BLANK));
        assertFalse(new File(leftover, "map.yml").isFile());
    }

    @Test
    void cloneDefinitionRewritesIdentityAndKeepsMapData() {
        String source = MapTemplates.render(MapTemplates.WAREHOUSE, "dockyard");
        String cloned = MapTemplates.cloneDefinition(source, "north-yard");
        YamlConfiguration cfg = yaml(cloned);
        assertEquals("north-yard", cfg.getString("id"));
        assertEquals("north-yard", cfg.getString("display-name"));
        assertEquals("laststand_north-yard", cfg.getString("world.name"));
        assertEquals("warehouse", cfg.getString("structure"));
        assertFalse(cfg.getMapList("paths").isEmpty());
    }
}
