package dev.laststand.map.author;

import dev.laststand.core.BlockPos;
import dev.laststand.map.MapDefinition;
import dev.laststand.map.MapPreview;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.World;
import org.bukkit.entity.Player;

/** Draws live studio selection cuboids and the route-recording trail for active sessions. */
final class StudioOverlay {

    private static final Color SELECTION = Color.LIME;
    private static final Color CORNER = Color.AQUA;
    private static final Color TRAIL = Color.FUCHSIA;

    private StudioOverlay() {}

    static void draw(MapStudio studio) {
        for (AuthorSession session : studio.sessions().all()) {
            Player player = Bukkit.getPlayer(session.player());
            if (player == null || !player.isOnline()) continue;
            MapDefinition def = studio.registry().get(session.mapId());
            if (def == null) continue;
            World world = Bukkit.getWorld(def.worldName());
            // Only draw in the map's own world so coordinates never render in the wrong dimension.
            if (world == null || !player.getWorld().equals(world)) continue;

            var selection = session.selection();
            if (selection != null) {
                MapPreview.box(world, selection, SELECTION);
                MapPreview.marker(world, selection.min(), CORNER);
                MapPreview.marker(world, selection.max(), CORNER);
            }
            if (session.recording()) {
                for (BlockPos sample : session.recordingSamples()) {
                    MapPreview.marker(world, sample, TRAIL);
                }
            }
        }
    }
}
