package dev.laststand.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * Semantic validator tests use the server-free {@link WarehouseFixture} definitions: loading a
 * YAML map with build materials (or running live surface checks) in a plain unit test hits
 * {@code Material.isSolid()}, which needs the live server registry. Those paths are covered by
 * the integration/live verification pass instead.
 */
class MapValidatorTest {

    @Test
    void warehouseFixturePassesDataValidation() {
        MapDefinition def = WarehouseFixture.def();
        List<MapProblem> problems = MapValidator.validateData(def, List.of(def), "some_other_world");
        assertTrue(problems.stream().noneMatch(MapProblem::isError),
                "unexpected errors: " + problems);
    }

    @Test
    void genericFixturePassesDataValidation() {
        MapDefinition def = WarehouseFixture.genericDef();
        List<MapProblem> problems = MapValidator.validateData(def, List.of(def), null);
        assertTrue(problems.stream().noneMatch(MapProblem::isError),
                "unexpected errors: " + problems);
    }

    @Test
    void unloadedWorldIsAWarningNotAnError() {
        MapDefinition def = WarehouseFixture.def();
        List<MapProblem> problems = new MapValidator(null, null).validate(def);
        assertTrue(problems.stream().noneMatch(MapProblem::isError),
                "unexpected errors: " + problems);
        assertEquals(1, problems.size());
        assertEquals(MapProblem.Severity.WARNING, problems.get(0).severity());
        assertTrue(problems.get(0).message().contains("not loaded"));
    }

    @Test
    void primaryWorldNameIsRejected() {
        MapDefinition def = WarehouseFixture.def();
        List<MapProblem> problems = MapValidator.validateData(def, List.of(def), "laststand_warehouse");
        assertTrue(problems.stream().anyMatch(p -> p.isError() && p.message().contains("primary server world")));
    }

    @Test
    void duplicateWorldNameAcrossMapsIsAnError() {
        MapDefinition def = WarehouseFixture.def();
        MapDefinition other = mock(MapDefinition.class);
        when(other.id()).thenReturn("othermap");
        when(other.worldName()).thenReturn("laststand_warehouse");

        List<MapProblem> problems = MapValidator.validateData(def, List.of(def, other), null);
        assertTrue(problems.stream().anyMatch(p -> p.isError()
                && p.message().contains("conflicts with map othermap")), problems::toString);
    }
}
