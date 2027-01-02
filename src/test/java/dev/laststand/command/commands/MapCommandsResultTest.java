package dev.laststand.command.commands;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class MapCommandsResultTest {
    @Test
    void selectClassifiesSuccess() {
        assertTrue(MapCommands.isSelectSuccess("Active map: testmap (world testmap_world)"));
        assertTrue(MapCommands.isSelectSuccess("Map already active: testmap"));
    }

    @Test
    void selectClassifiesFailuresAsErrors() {
        assertFalse(MapCommands.isSelectSuccess("Stop the match first"));
        assertFalse(MapCommands.isSelectSuccess("Unknown map: nope"));
        assertFalse(MapCommands.isSelectSuccess("Could not activate nope: boom"));
        assertFalse(MapCommands.isSelectSuccess("Map switch aborted: evacuate failed"));
        assertFalse(MapCommands.isSelectSuccess("Map switch failed after evacuation: boom"));
    }

    @Test
    void regenerateClassifiesSuccess() {
        assertTrue(MapCommands.isRegenerateSuccess("Regenerated map testmap from pristine source"));
        assertTrue(MapCommands.isRegenerateSuccess("Soft reset complete (no pristine world source found)"));
    }

    @Test
    void regenerateClassifiesFailuresAsErrors() {
        assertFalse(MapCommands.isRegenerateSuccess("Stop the match first"));
        assertFalse(MapCommands.isRegenerateSuccess("Regeneration aborted: configured hub world is not loaded"));
        assertFalse(MapCommands.isRegenerateSuccess("Could not unload world w for regeneration"));
        assertFalse(MapCommands.isRegenerateSuccess("Regeneration failed, rolled back to previous world: boom"));
    }

    @Test
    void alreadyInProgressRepliesClassifyAsErrors() {
        // A retry while an async map operation runs (#132): both commands reply with an error.
        assertFalse(MapCommands.isSelectSuccess("Map switch already in progress; wait for it to finish"));
        assertFalse(MapCommands.isRegenerateSuccess("Map regeneration already in progress; wait for it to finish"));
    }
}
