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

    /** Resolves the spawn location for players in this world. */
    Location resolvePlayerSpawn(MapDefinition def, World world);

    /** Whether this provider owns the named world (safe to unload/restore). */
    boolean ownsWorld(String worldName);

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

    /** Whether this provider supports pristine-world filesystem restoration. */
    boolean supportsPristineRestore();
}
