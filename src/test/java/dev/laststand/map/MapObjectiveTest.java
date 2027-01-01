package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.*;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.io.StringReader;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class MapObjectiveTest {
    private static final Cuboid BOUNDS = new Cuboid(new BlockPos(-50, 0, -50), new BlockPos(50, 128, 50));

    private static List<Objective> parse(String objectivesYaml) {
        String yaml = "schema: 1\nid: testmap\n" + objectivesYaml;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(new StringReader(yaml));
        return MapDefinition.readObjectives(cfg, "testmap", BOUNDS);
    }

    @Test void absentObjectivesListIsEmpty() {
        assertTrue(parse("").isEmpty());
    }

    @Test void parsesIdAtAndReachWithDefault() {
        List<Objective> objectives = parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                  - id: generator
                    at: [4, 100, 4]
                    reach: 2.5
                """);
        assertEquals(2, objectives.size());
        assertEquals("core", objectives.get(0).id());
        assertEquals(new BlockPos(0, 100, 10), objectives.get(0).at());
        assertEquals(1.8, objectives.get(0).reach());
        assertEquals("generator", objectives.get(1).id());
        assertEquals(new BlockPos(4, 100, 4), objectives.get(1).at());
        assertEquals(2.5, objectives.get(1).reach());
    }

    @Test void rejectsMissingIdAtOrEmptyList() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - at: [0, 100, 10]
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: g
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives: []
                """));
    }

    @Test void rejectsDuplicateIdsAndOutsideBounds() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: dup
                    at: [0, 100, 10]
                  - id: dup
                    at: [1, 100, 10]
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: far
                    at: [500, 100, 0]
                """));
    }

    @Test void rejectsNonPositiveReach() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                    reach: 0
                """));
    }

    @Test void defaultRolesFirstCoreRestSecondary() {
        List<Objective> objectives = parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                  - id: gen
                    at: [4, 100, 4]
                """);
        assertEquals(Objective.Role.CORE, objectives.get(0).role());
        assertEquals(Objective.Role.SECONDARY, objectives.get(1).role());
        assertTrue(objectives.get(0).isRequired());
        assertTrue(objectives.get(1).isRequired());
    }

    @Test void parsesExplicitRolesAndHealth() {
        List<Objective> objectives = parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                    role: core
                    health: 1500
                  - id: relay
                    at: [4, 100, 4]
                    role: secondary
                    health: 400
                  - id: showpiece
                    at: [-8, 100, 4]
                    role: optional
                """);
        assertEquals(Objective.Role.CORE, objectives.get(0).role());
        assertEquals(1500, objectives.get(0).health());
        assertEquals(Objective.Role.SECONDARY, objectives.get(1).role());
        assertEquals(400, objectives.get(1).health());
        assertEquals(Objective.Role.OPTIONAL, objectives.get(2).role());
        assertEquals(-1, objectives.get(2).health());
        assertFalse(objectives.get(2).isRequired());
    }

    @Test void rejectsUnknownRoleAndNonPositiveHealth() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                    role: turret
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                    health: 0
                """));
        assertThrows(IllegalArgumentException.class, () -> parse("""
                objectives:
                  - id: core
                    at: [0, 100, 10]
                    health: -2
                """));
    }
}
