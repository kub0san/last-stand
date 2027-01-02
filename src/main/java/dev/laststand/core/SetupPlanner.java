package dev.laststand.core;

import java.util.ArrayList;
import java.util.List;

/** Decides which setup actions a server needs from its current world/config state. Pure logic. */
public final class SetupPlanner {
    public enum Action {
        CREATE_LOBBY, LOAD_LOBBY, SKIP_LOBBY,
        CREATE_MAP_WORLD, LOAD_MAP_WORLD, SKIP_MAP_WORLD,
        SET_ACTIVE_MAP, KEEP_ACTIVE_MAP
    }

    /**
     * @param lobbyWorldLoaded lobby world is currently loaded
     * @param lobbyWorldOnDisk lobby world folder exists on disk
     * @param mapWorldLoaded   active map world is currently loaded
     * @param mapWorldOnDisk   active map world folder exists on disk
     * @param activeMapValid   active-map points at a loaded map definition
     */
    public record State(boolean lobbyWorldLoaded, boolean lobbyWorldOnDisk,
                        boolean mapWorldLoaded, boolean mapWorldOnDisk, boolean activeMapValid) {}

    public static List<Action> plan(State state) {
        List<Action> actions = new ArrayList<>(3);
        if (state.lobbyWorldLoaded()) actions.add(Action.SKIP_LOBBY);
        else if (state.lobbyWorldOnDisk()) actions.add(Action.LOAD_LOBBY);
        else actions.add(Action.CREATE_LOBBY);
        if (state.mapWorldLoaded()) actions.add(Action.SKIP_MAP_WORLD);
        else if (state.mapWorldOnDisk()) actions.add(Action.LOAD_MAP_WORLD);
        else actions.add(Action.CREATE_MAP_WORLD);
        actions.add(state.activeMapValid() ? Action.KEEP_ACTIVE_MAP : Action.SET_ACTIVE_MAP);
        return List.copyOf(actions);
    }
}
