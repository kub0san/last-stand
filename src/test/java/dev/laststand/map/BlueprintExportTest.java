package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import dev.laststand.setup.LobbyBuilder;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;

/**
 * Builds both shipped structures, runs the full quality report and exports the blueprints as
 * JSON into {@code build/blueprints/} so the offline preview toolkit ({@code tools/buildkit})
 * can render and inspect them. Fails when a quality check reports an issue.
 */
class BlueprintExportTest {

    @Test
    void warehouseBlueprintIsCleanAndExported() throws Exception {
        MapDefinition def = bundledWarehouse();
        Blueprint bp = MapStarter.blueprint(def);

        List<BlockPos> spawns = new ArrayList<>();
        for (SpawnGroup g : def.spawnGroups()) spawns.addAll(g.locations());
        List<BlockPos> targets = List.of(
                new BlockPos(0, 100, -44),   // kill-zone line in front of the stairs
                new BlockPos(0, 102, -50),   // on the base platform
                new BlockPos(0, 102, -57),   // right in front of the core
                new BlockPos(3, 102, -57));  // ammo box spot
        BuildQuality.Report report = BuildQuality.inspect(bp, def.paths(), spawns, targets, 0);
        Path dir = Path.of("build", "blueprints");
        Files.createDirectories(dir);
        writeReport(dir.resolve("warehouse-report.txt"), "warehouse", report, bp);
        writeJson(dir.resolve("warehouse.json"), "warehouse", bp, def);

        assertTrue(report.clean(), "warehouse quality issues:\n" + String.join("\n", report.issues()));
        assertTrue(report.components() == 1, "warehouse should be one connected structure, got " + report.components());
    }

    @Test
    void lobbyBlueprintIsCleanAndExported() throws Exception {
        Blueprint bp = LobbyBuilder.blueprint(0, 64, 0);
        List<BlockPos> from = List.of(new BlockPos(0, 64, 0));
        List<BlockPos> to = List.of(
                new BlockPos(0, 64, 36),   // outside the gate
                new BlockPos(0, 64, -15),  // in front of the command post
                new BlockPos(20, 64, -12), // medical bay
                new BlockPos(20, 64, 29),  // barracks
                new BlockPos(-20, 64, -10)); // supply yard
        BuildQuality.Report report = BuildQuality.inspect(bp, List.of(), from, to, 0);
        Path dir = Path.of("build", "blueprints");
        Files.createDirectories(dir);
        writeReport(dir.resolve("lobby-report.txt"), "lobby", report, bp);
        writeJson(dir.resolve("lobby.json"), "lobby", bp, null);

        assertTrue(report.clean(), "lobby quality issues:\n" + String.join("\n", report.issues()));
        assertTrue(report.components() == 1, "lobby should be one connected structure, got " + report.components());
    }

    private static MapDefinition bundledWarehouse() {
        return WarehouseFixture.def();
    }

    private static void writeReport(Path file, String name, BuildQuality.Report report, Blueprint bp) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("structure: ").append(name).append('\n');
        sb.append("blocks: ").append(report.blocks()).append('\n');
        sb.append("components: ").append(report.components()).append(" (largest ").append(report.largestComponent()).append(")\n");
        sb.append(String.format("symmetry: %.3f%n", report.symmetry()));
        sb.append("issues: ").append(report.issues().size()).append('\n');
        for (String issue : report.issues()) sb.append("  - ").append(issue).append('\n');
        sb.append("\npalette:\n");
        for (Map.Entry<Material, Integer> e : BuildQuality.palette(bp).entrySet()) {
            sb.append(String.format("  %-36s %6d%n", e.getKey().name(), e.getValue()));
        }
        Files.writeString(file, sb.toString());
    }

    private static void writeJson(Path file, String name, Blueprint bp, MapDefinition def) throws Exception {
        StringBuilder sb = new StringBuilder(bp.size() * 48 + 256);
        sb.append("{\"name\":\"").append(name).append("\",\"blocks\":[");
        boolean first = true;
        for (Map.Entry<BlockPos, BlockSpec> e : bp.blocks().entrySet()) {
            BlockPos p = e.getKey();
            BlockSpec s = e.getValue();
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"x\":").append(p.x()).append(",\"y\":").append(p.y()).append(",\"z\":").append(p.z())
                    .append(",\"m\":\"").append(s.material().getKey().getKey()).append('"');
            if (s.hasProps()) sb.append(",\"p\":\"").append(s.props()).append('"');
            sb.append('}');
        }
        sb.append(']');
        if (def != null) {
            sb.append(",\"paths\":[");
            for (int i = 0; i < def.paths().size(); i++) {
                MapPath path = def.paths().get(i);
                if (i > 0) sb.append(',');
                sb.append("{\"id\":\"").append(path.id()).append("\",\"waypoints\":[");
                for (int k = 0; k < path.waypoints().size(); k++) {
                    BlockPos w = path.waypoints().get(k);
                    if (k > 0) sb.append(',');
                    sb.append('[').append(w.x()).append(',').append(w.y()).append(',').append(w.z()).append(']');
                }
                sb.append("]}");
            }
            sb.append("],\"spawns\":[");
            boolean firstSpawn = true;
            for (SpawnGroup g : def.spawnGroups()) {
                for (BlockPos loc : g.locations()) {
                    if (!firstSpawn) sb.append(',');
                    firstSpawn = false;
                    sb.append('[').append(loc.x()).append(',').append(loc.y()).append(',').append(loc.z()).append(']');
                }
            }
            sb.append("],\"core\":[").append(def.core().x()).append(',').append(def.core().y()).append(',')
                    .append(def.core().z()).append(']');
        }
        sb.append('}');
        Files.writeString(file, sb.toString());
    }
}
