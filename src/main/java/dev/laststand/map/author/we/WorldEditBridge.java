package dev.laststand.map.author.we;

import dev.laststand.core.BlockPos;
import dev.laststand.core.Cuboid;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import org.bukkit.entity.Player;

/**
 * Reflection-only reader for a player's WorldEdit or FastAsyncWorldEdit cuboid selection.
 *
 * <p>WorldEdit is an <strong>optional</strong> plugin: this class must never be linked unless
 * {@link #available()} is true, and the project deliberately has no WorldEdit compile dependency.
 * Every call degrades to an {@link IllegalArgumentException} with an admin-facing message.
 * Verified API shape: WorldEdit 7.4.x ({@code BukkitAdapter.adapt}, {@code SessionManager.get},
 * {@code LocalSession.getSelection(World)}, {@code CuboidRegion.getPos1/getPos2 -> BlockVector3}).
 */
public final class WorldEditBridge {

    private static final String WE_ROOT = "com.sk89q.worldedit.WorldEdit";
    private static final String BUKKIT_ADAPTER = "com.sk89q.worldedit.bukkit.BukkitAdapter";
    private static final String CUBOID_REGION = "com.sk89q.worldedit.regions.CuboidRegion";
    private static final String WE_WORLD = "com.sk89q.worldedit.world.World";

    private WorldEditBridge() {}

    /** True when the WorldEdit API classes are present (WorldEdit or FAWE). */
    public static boolean available() {
        try {
            Class.forName(WE_ROOT);
            Class.forName(BUKKIT_ADAPTER);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    /**
     * Reads the player's current cuboid selection.
     *
     * @throws IllegalArgumentException for expected authoring states (no selection, incomplete, non-cuboid)
     * @throws Exception                for unexpected reflection/API failures
     */
    public static Cuboid cuboid(Player player) throws Exception {
        Class<?> adapter = Class.forName(BUKKIT_ADAPTER);
        Object actor = adapter.getMethod("adapt", Player.class).invoke(null, player);
        Object adaptedWorld = adapter.getMethod("adapt", org.bukkit.World.class)
                .invoke(null, player.getWorld());

        Class<?> worldEditClass = Class.forName(WE_ROOT);
        Object worldEdit = worldEditClass.getMethod("getInstance").invoke(null);
        Object sessionManager = worldEditClass.getMethod("getSessionManager").invoke(worldEdit);

        Object session = null;
        for (Method method : sessionManager.getClass().getMethods()) {
            if (method.getName().equals("get") && method.getParameterCount() == 1) {
                Object candidate = method.invoke(sessionManager, actor);
                if (candidate != null) {
                    session = candidate;
                    break;
                }
            }
        }
        if (session == null) throw new IllegalArgumentException("No WorldEdit session found for you.");

        Object region;
        try {
            Method getSelection = session.getClass().getMethod("getSelection", Class.forName(WE_WORLD));
            region = getSelection.invoke(session, adaptedWorld);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause != null && "IncompleteRegionException".equals(cause.getClass().getSimpleName())) {
                throw new IllegalArgumentException(
                        "Complete a WorldEdit cuboid selection first (//wand, then left/right click).");
            }
            throw e;
        }
        if (region == null) {
            throw new IllegalArgumentException("No WorldEdit selection; use //wand and select two corners.");
        }

        Class<?> cuboidClass = Class.forName(CUBOID_REGION);
        if (!cuboidClass.isInstance(region)) {
            throw new IllegalArgumentException(
                    "Only WorldEdit cuboid selections can be imported (current selection: "
                            + region.getClass().getSimpleName() + ").");
        }
        Object pos1 = cuboidClass.getMethod("getPos1").invoke(region);
        Object pos2 = cuboidClass.getMethod("getPos2").invoke(region);
        return new Cuboid(toBlockPos(pos1), toBlockPos(pos2));
    }

    private static BlockPos toBlockPos(Object vector) throws Exception {
        Class<?> c = vector.getClass();
        int x = (Integer) c.getMethod("getBlockX").invoke(vector);
        int y = (Integer) c.getMethod("getBlockY").invoke(vector);
        int z = (Integer) c.getMethod("getBlockZ").invoke(vector);
        return new BlockPos(x, y, z);
    }
}
