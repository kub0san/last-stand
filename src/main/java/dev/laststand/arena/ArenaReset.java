package dev.laststand.arena;

import dev.laststand.core.Cuboid;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;

/** Full arena reset: clears blocks in the play volume and sweeps round-leftover entities. Main thread only. */
public final class ArenaReset {
    private ArenaReset() {}

    /**
     * Clears the full arena cuboid plus a z margin (for preset overhang) to a clean baseline:
     * stone below floor, floor surface, air above. Barriers stay on the arena edge.
     */
    public static void clearBlocks(Arena arena) {
        Cuboid b = arena.rules().arena();
        int floor = arena.core().getBlockY() - 1;
        int minZ = b.min().z() - 6;
        int maxZ = b.max().z() + 6;
        World w = arena.world();
        for (int x = b.min().x() - 1; x <= b.max().x() + 1; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                boolean edge = x < b.min().x() || x > b.max().x() || z < b.min().z() || z > b.max().z();
                for (int y = b.min().y(); y <= b.max().y(); y++) {
                    Material type;
                    if (y < floor) type = Material.STONE;
                    else if (y == floor) type = edge ? Material.BARRIER : Material.SMOOTH_STONE;
                    else type = edge && z >= b.min().z() - 1 && z <= b.max().z() + 1 ? Material.BARRIER : Material.AIR;
                    var block = w.getBlockAt(x, y, z);
                    if (block.getType() != type) block.setType(type, false);
                }
            }
        }
        arena.core().getBlock().setType(Material.EMERALD_BLOCK, false);
    }

    /** Removes round-leftover entities inside the arena bounds (never players). */
    public static int sweepEntities(Arena arena) {
        World world = arena.world();
        Cuboid b = arena.rules().arena();
        BoundingBox box = new BoundingBox(b.min().x(), b.min().y(), b.min().z(),
                b.max().x() + 1.0, b.max().y() + 1.0, b.max().z() + 1.0);
        int removed = 0;
        for (Entity entity : world.getNearbyEntities(box)) {
            if (!shouldSweep(entity)) continue;
            entity.remove();
            removed++;
        }
        return removed;
    }

    private static boolean shouldSweep(Entity entity) {
        if (entity instanceof Player) return false;
        return entity instanceof Item
                || entity instanceof ExperienceOrb
                || entity instanceof Projectile
                || entity instanceof TNTPrimed
                || entity instanceof FallingBlock
                || entity instanceof AreaEffectCloud
                || entity instanceof EvokerFangs;
    }
}
