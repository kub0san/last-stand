package dev.laststand.map.author;

import dev.laststand.core.BlockPos;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Drives the studio selection wand: left/right block clicks set the two cuboid corners.
 * Interactions and block damage with the tagged wand are always cancelled so it can never
 * strip logs or break blocks.
 */
public final class AuthorWandListener implements Listener {

    private final MapStudio studio;

    public AuthorWandListener(MapStudio studio) {
        this.studio = studio;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (!WandItems.isWand(item)) return;
        // The wand is a selection tool in every context: never let its vanilla use fire.
        event.setCancelled(true);

        // Only the main-hand click drives corners; off-hand fires the same event.
        if (event.getHand() != EquipmentSlot.HAND) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();
        AuthorSession session = studio.session(player.getUniqueId());
        if (session == null) {
            player.sendActionBar(Component.text("Open the studio with /laststand maps studio enter <id> first")
                    .color(NamedTextColor.RED));
            return;
        }
        var def = studio.registry().get(session.mapId());
        var expected = def == null ? null : org.bukkit.Bukkit.getWorld(def.worldName());
        if (expected == null || !player.getWorld().equals(expected)) {
            player.sendActionBar(Component.text("Visit '" + session.mapId()
                    + "' first (/laststand maps visit " + session.mapId() + ")")
                    .color(NamedTextColor.RED));
            return;
        }

        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        switch (event.getAction()) {
            case LEFT_CLICK_BLOCK -> {
                studio.setCorner(player, 1, pos);
                feedback(player, 1, pos);
            }
            case RIGHT_CLICK_BLOCK -> {
                studio.setCorner(player, 2, pos);
                feedback(player, 2, pos);
            }
            default -> { }
        }
    }

    private void feedback(Player player, int corner, BlockPos pos) {
        AuthorSession session = studio.session(player.getUniqueId());
        Component message;
        if (session != null && session.selection() != null) {
            var cuboid = session.selection();
            int w = Math.abs(cuboid.max().x() - cuboid.min().x()) + 1;
            int h = Math.abs(cuboid.max().y() - cuboid.min().y()) + 1;
            int d = Math.abs(cuboid.max().z() - cuboid.min().z()) + 1;
            message = Component.text("Corner " + corner + " = " + pos + " | selection " + w + "x" + h + "x" + d
                    + " — run studio bounds or studio region <id>")
                    .color(NamedTextColor.GREEN);
        } else {
            message = Component.text("Corner " + corner + " = " + pos + " — click the other corner")
                    .color(NamedTextColor.YELLOW);
        }
        player.sendActionBar(message);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockDamage(BlockDamageEvent event) {
        if (WandItems.isWand(event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        studio.endForQuit(event.getPlayer());
    }
}
