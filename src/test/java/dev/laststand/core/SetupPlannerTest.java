package dev.laststand.core;

import static dev.laststand.core.SetupPlanner.Action.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SetupPlannerTest {
    @Test
    void freshServerCreatesLobbyAndMapWorld() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(false, false, false, false, false));
        assertEquals(List.of(CREATE_LOBBY, CREATE_MAP_WORLD, SET_ACTIVE_MAP), plan);
    }

    @Test
    void worldsOnDiskAreLoadedNotRecreated() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(false, true, false, true, true));
        assertEquals(List.of(LOAD_LOBBY, LOAD_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }

    @Test
    void loadedWorldsAreSkipped() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(true, true, true, true, true));
        assertEquals(List.of(SKIP_LOBBY, SKIP_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }

    @Test
    void partialStateOnlyFillsWhatIsMissing() {
        List<SetupPlanner.Action> plan = SetupPlanner.plan(new SetupPlanner.State(true, true, false, false, true));
        assertEquals(List.of(SKIP_LOBBY, CREATE_MAP_WORLD, KEEP_ACTIVE_MAP), plan);
    }
}
