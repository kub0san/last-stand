package dev.laststand.map;

import org.bukkit.Location;
import org.bukkit.World;

/**
 * Boundary for world creation/loading/unloading so the map lifecycle does not depend directly on
 * one world-management implementation. Implementations own their worlds and report capabilities.
 */
public interface MapWorldProvider {

    /** Unique name of this provider (e.g. "paper"). */
    String name();

    /** Ensures the world for this map is loaded and returns it. */
    World ensureWorld(MapDefinition def);

    /**
     * Pre-stages any pristine source installation (directory copy or zip extraction) into the
     * folder {@link #ensureWorld} would install into, so the filesystem work can run off the
     * server thread. A no-op when the world folder already exists or no pristine source is
     * available (a generated void world needs no staging). Throws when staging fails; callers
     * should treat a failure as a failed activation instead of re-running the copy on the
     * main thread.
     */
    void stagePristine(MapDefinition def) throws Exception;

    /** Whether the world for this map is loaded or exists on disk. */
    boolean worldExists(MapDefinition def);

    /** Resolves the spawn location for players in this world. */
    Location resolvePlayerSpawn(MapDefinition def, World world);

    /** Whether the world name is protected (server worlds, never unload). */
    boolean isProtected(String worldName);

    /** Whether a pristine source exists for this map. */
    boolean hasPristine(MapDefinition def);

    /** Restores the map world from its pristine source. */
    void restoreFromPristine(MapDefinition def) throws Exception;

    /**
     * Unloads one owned and loaded map world through this provider. Throws when the world cannot
     * be unloaded, leaving the caller to keep its current runtime intact on regeneration.
     */
    void unloadWorld(World world, boolean save) throws Exception;

    /** Whether the restored world has a safe player spawn. */
    boolean hasSafePlayerSpawn(MapDefinition def, World world);

    /** Commits a successful pristine restore (best-effort backup cleanup). */
    void commitRestore(MapDefinition def);

    /** Rolls back a failed pristine restore. */
    void rollbackRestore(MapDefinition def) throws Exception;

}
